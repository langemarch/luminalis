#!/usr/bin/env bash
# Eski PostgreSQL kayitlarini MySQL'e tasir. aws-setup.sh tarafindan cagrilir.
#
#  - Calisan veritabani PostgreSQL degilse hicbir sey yapmaz (tekrar calistirmak guvenlidir).
#  - Once yedek alir, sonra tasir, sonra her satiri iki tarafta karsilastirir.
#  - Bir adim basarisiz olursa eski surumu (eski-surum/) kendisi geri acar.
#  - Eski PostgreSQL birimi (pg_data) hicbir durumda silinmez.
set -Eeuo pipefail
umask 077

KOK="${LUMINALIS_DIR:-/opt/luminalis}"
cd "$KOK"

COMPOSE=(sudo docker compose -f docker-compose.aws.yml --env-file .env)
DB=luminalis-db
APP=luminalis-app
YEDEK="$KOK/yedek/$(date +%Y%m%d-%H%M%S)"

imaj="$(sudo docker inspect -f '{{.Config.Image}}' "$DB" 2>/dev/null || true)"
case "$imaj" in
  postgres*) ;;
  *) echo "Tasinacak PostgreSQL veritabani yok, bu adim atlandi."; exit 0 ;;
esac

if [ ! -f eski-surum/docker-compose.aws.yml ] || [ ! -f eski-surum/luminalis-backend-1.0.0.jar ]; then
  echo "HATA: eski-surum/ klasoru eksik, geri donus mumkun olmaz. Hicbir sey degistirilmedi." >&2
  exit 1
fi

DB_PASS="$(sed -n 's/^DB_PASS=//p' .env | head -1 | tr -d '\r')"
pg() { sudo docker exec -i "$DB" psql -X -q -A -t -v ON_ERROR_STOP=1 -U luminalis -d luminalis "$@"; }
my() { sudo docker exec -i -e MYSQL_PWD="$DB_PASS" "$DB" mysql --default-character-set=utf8mb4 -N -B -uluminalis luminalis "$@"; }

# --- Site acikken yapilan kontroller: burada hata olursa hicbir sey degismez ---
ayni="$(pg <<'SQL'
SELECT count(*) FROM (SELECT 1 FROM kullanici GROUP BY lower(email) HAVING count(*) > 1) x;
SQL
)"
if [ "$ayni" != "0" ]; then
  echo "HATA: Yalnizca buyuk/kucuk harfi farkli $ayni e-posta grubu var. MySQL bunlari ayni sayar, once birlestirilmeli." >&2
  exit 1
fi

turler="$(pg <<'SQL'
SELECT string_agg(DISTINCT table_name || '.' || column_name || ' (' || data_type || ')', ', ')
FROM information_schema.columns
WHERE table_schema = 'public' AND data_type NOT IN
 ('boolean','smallint','integer','bigint','numeric','date','timestamp without time zone','timestamp with time zone','character varying','character','text');
SQL
)"
if [ -n "$turler" ]; then
  echo "HATA: Tasinamayan sutun turu: $turler. Hicbir sey degistirilmedi." >&2
  exit 1
fi

echo "Yeni imajlar hazirlaniyor (site acik)..."
"${COMPOSE[@]}" pull db
"${COMPOSE[@]}" build app

# --- Buradan sonra hata olursa eski surum geri acilir ---
geri_al() {
  trap - ERR
  echo "HATA: Tasima tamamlanamadi. Eski surum geri aciliyor..." >&2
  cp -f eski-surum/* "$KOK"/
  "${COMPOSE[@]}" up -d --build
  echo "Eski surum PostgreSQL ile yeniden calisiyor. Kayitlar degismedi. Yedek: $YEDEK" >&2
  exit 1
}
trap geri_al ERR

mkdir -p "$YEDEK"
echo "Site kisa sureligine durduruluyor..."
sudo docker stop luminalis-caddy "$APP" >/dev/null

echo "Yedek aliniyor: $YEDEK"
sudo docker exec "$DB" pg_dump -U luminalis -d luminalis > "$YEDEK/postgres.sql"
grep -q "PostgreSQL database dump complete" "$YEDEK/postgres.sql"

tablolar="$(pg <<'SQL'
SELECT string_agg(table_name, ',' ORDER BY table_name) FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE';
SQL
)"

# Uc dosya uretir: MySQL'e yazilacak kayitlar, PostgreSQL satir ozetleri, MySQL ozet sorgulari.
# Metinler onaltilik (hex) tasinir; Turkce karakter, emoji, tirnak ve satir sonu bozulmaz.
SUTUNLAR="
CREATE TEMP VIEW sutun AS
SELECT c.table_name AS t, c.ordinal_position AS sira, c.column_name AS ad, quote_ident(c.column_name) AS q,
  CASE WHEN c.data_type = 'boolean' THEN 'bool'
       WHEN c.data_type IN ('smallint','integer','bigint','numeric') THEN 'sayi'
       WHEN c.data_type IN ('character varying','character','text') THEN 'metin'
       ELSE 'zaman' END AS tur
FROM information_schema.columns c JOIN information_schema.tables b USING (table_schema, table_name)
WHERE c.table_schema = 'public' AND b.table_type = 'BASE TABLE';
"

{ echo "$SUTUNLAR"; cat <<'SQL'
SELECT 'SELECT ' || quote_literal('INSERT INTO `' || t || '` (' || string_agg('`' || ad || '`', ',' ORDER BY sira) || ') VALUES (')
  || ' || concat_ws('','', ' || string_agg('coalesce(' || CASE tur
       WHEN 'bool'  THEN q || '::int::text'
       WHEN 'sayi'  THEN q || '::text'
       WHEN 'zaman' THEN 'quote_literal(to_char(' || q || ', ''YYYY-MM-DD HH24:MI:SS.US''))'
       ELSE '''CONVERT(X'''''' || encode(convert_to(' || q || ', ''UTF8''), ''hex'') || '''''' USING utf8mb4)'''
     END || ', ''NULL'')', ', ' ORDER BY sira)
  || ') || '');'' FROM ' || quote_ident(t)
FROM sutun GROUP BY t ORDER BY t
\gexec
SQL
} | pg > "$YEDEK/kayitlar.sql"

{ echo "$SUTUNLAR"; cat <<'SQL'
SELECT 'SELECT ' || quote_literal(t || '|') || ' || md5(concat_ws(''|'', ' || string_agg('coalesce(' || CASE tur
       WHEN 'bool'  THEN q || '::int::text'
       WHEN 'sayi'  THEN q || '::text'
       WHEN 'zaman' THEN 'to_char(' || q || ', ''YYYY-MM-DD HH24:MI:SS.US'')'
       ELSE 'upper(encode(convert_to(' || q || ', ''UTF8''), ''hex''))'
     END || ', ''~'')', ', ' ORDER BY sira) || ')) FROM ' || quote_ident(t)
FROM sutun GROUP BY t ORDER BY t
\gexec
SQL
} | pg | LC_ALL=C sort > "$YEDEK/ozet-postgres.txt"

{ echo "$SUTUNLAR"; cat <<'SQL'
SELECT 'SELECT CONCAT(''' || t || '|'', MD5(CONCAT_WS(''|'', ' || string_agg('COALESCE(' || CASE tur
       WHEN 'bool'  THEN 'CAST(`' || ad || '`+0 AS CHAR)'
       WHEN 'sayi'  THEN 'CAST(`' || ad || '` AS CHAR)'
       WHEN 'zaman' THEN 'DATE_FORMAT(`' || ad || '`, ''%Y-%m-%d %H:%i:%s.%f'')'
       ELSE 'HEX(CONVERT(`' || ad || '` USING utf8mb4))'
     END || ', ''~'')', ', ' ORDER BY sira) || '))) FROM `' || t || '`;'
FROM sutun GROUP BY t ORDER BY t;
SQL
} | pg > "$YEDEK/ozet-sorgulari.sql"

echo "MySQL aciliyor, tablolar olusturuluyor..."
"${COMPOSE[@]}" up -d db app
hazir=0
for _ in $(seq 60); do
  if sudo docker exec "$APP" curl -fsS http://localhost:8000/api/health >/dev/null 2>&1; then hazir=1; break; fi
  sleep 5
done
[ "$hazir" = "1" ]
sudo docker stop "$APP" >/dev/null

echo "Kayitlar yaziliyor..."
mysql_tablolari="$(my <<'SQL'
SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE();
SQL
)"
for t in ${tablolar//,/ }; do
  if ! grep -qx "$t" <<<"$mysql_tablolari"; then
    echo "HATA: '$t' tablosunun MySQL tarafinda karsiligi yok." >&2
    false
  fi
done
{
  # Uygulamanin ilk acilista ekledigi hazir kayitlar silinir, yerine asil kayitlar yazilir
  echo "SET SESSION FOREIGN_KEY_CHECKS=0; START TRANSACTION;"
  while read -r t; do echo "DELETE FROM \`$t\`;"; done <<<"$mysql_tablolari"
  cat "$YEDEK/kayitlar.sql"
  echo "COMMIT;"
} | my

echo "Her satir karsilastiriliyor..."
my < "$YEDEK/ozet-sorgulari.sql" | LC_ALL=C sort > "$YEDEK/ozet-mysql.txt"
cmp "$YEDEK/ozet-postgres.txt" "$YEDEK/ozet-mysql.txt"

trap - ERR
echo "TASIMA TAMAM: $(wc -l < "$YEDEK/ozet-mysql.txt") kayit birebir ayni."
cut -d'|' -f1 "$YEDEK/ozet-mysql.txt" | uniq -c
rm -f "$YEDEK/kayitlar.sql" "$YEDEK/ozet-sorgulari.sql"
echo "Yedek: $YEDEK/postgres.sql (kisisel veri icerir)"
