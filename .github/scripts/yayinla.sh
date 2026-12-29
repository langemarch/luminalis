#!/usr/bin/env bash
# Sunucuda calisir: yeni JAR'i yayina alir, site acilmazsa eski surume doner.
set -euo pipefail

cd "${KLASOR:-/opt/luminalis}"
JAR=luminalis-backend-1.0.0.jar
YENI=yeni.jar
ESKI=onceki.jar

baslat() { docker compose -f docker-compose.aws.yml --env-file .env up -d --build --no-deps app < /dev/null; }

# En fazla ~4 dakika "healthy" olmasini bekler
saglikli() {
  local durum
  for _ in $(seq 1 "${DENEME:-48}"); do
    durum=$(docker inspect -f '{{.State.Health.Status}}' luminalis-app 2>/dev/null || echo yok)
    [ "$durum" = healthy ] && return 0
    [ "$durum" = unhealthy ] && return 1
    sleep "${BEKLE:-5}"
  done
  return 1
}

# Betik ssh uzerinden akarak gelir; main() sayesinde once tamami okunur, sonra calisir
main() {
  # Yarim kopyalanmis dosya yayina alinmasin
  python3 -c 'import sys,zipfile; sys.exit(zipfile.ZipFile(sys.argv[1]).testzip() is not None)' "$YENI"

  cp -f "$JAR" "$ESKI"
  mv -f "$YENI" "$JAR"

  echo "Yeni surum baslatiliyor..."
  if baslat && saglikli; then
    echo "Yeni surum yayinda."
    docker image prune -f > /dev/null 2>&1 || true   # etiketsiz kalan eski imajlar
    exit 0
  fi

  echo "Yeni surum acilmadi, eski surume donuluyor."
  echo "Hata ayrintisi icin sunucuda: docker logs luminalis-app"
  cp -f "$ESKI" "$JAR"
  if baslat && saglikli; then
    echo "Eski surum yeniden yayinda."
  else
    echo "Eski surum de acilmadi, sunucuya elle bakilmali."
  fi
  exit 1
}

main
