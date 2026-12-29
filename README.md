# Luminalis — Web Portalı

Premium Türkçe astroloji ve kişisel farkındalık web uygulaması. Katmanlı kurumsal mimari ile geliştirilmiştir.

## Teknoloji Yığını

- **Backend:** Spring Boot 3.3.5 (Java 21, Tomcat :8000)
- **ORM:** Spring Data JPA / Hibernate
- **Veritabanı:** MySQL 8
- **Güvenlik:** Spring Security + JWT (jjwt 0.12.6) + BCrypt
- **Şablon:** Thymeleaf (sunucu tarafı HTML)

## Gereksinimler

- JDK 21 (ör. Eclipse Adoptium)
- Maven 3.9+
- MySQL 8 (yerelde 3306 portunda çalışır durumda)

> `luminalis` veritabanı ve tablolar ilk açılışta otomatik oluşturulur.
> MySQL kullanıcı adı ve şifresini `DB_USER` ve `DB_PASS` ortam değişkenleriyle verin.

## Çalıştırma

```powershell
$env:DB_USER = "root"
$env:DB_PASS = "MYSQL_SIFRENIZ"
$env:ADMIN_PASSWORD = "YONETICI_SIFRESI"
mvn clean package -DskipTests
java -jar target/luminalis-backend-1.0.0.jar
```

Site: http://localhost:8000/

Sağlık kontrolü: http://localhost:8000/api/health

## Yapılandırma (application.properties)

| Anahtar | Varsayılan | Açıklama |
|---|---|---|
| `PORT` | 8000 | Sunucu portu |
| `DB_URL` | `jdbc:mysql://localhost:3306/luminalis?createDatabaseIfNotExist=true&characterEncoding=UTF-8` | Veritabanı bağlantısı |
| `DB_USER` | `root` | Veritabanı kullanıcısı |
| `DB_PASS` | (boş) | Veritabanı şifresi |
| `JWT_SECRET` | (boş: her açılışta rastgele) | JWT imza anahtarı, `prod` profilinde zorunlu |
| `ADMIN_PASSWORD` | (boş: hesap oluşturulmaz) | `/admin` yöneticisinin şifresi |
| `DEMO_PASSWORD` | (boş: hesap oluşturulmaz) | Google Play inceleme hesabının şifresi |

## Katmanlı Mimari

```
templates/ (Thymeleaf HTML)  →  controller/ (@Controller)  →  service/ (@Transactional)
    →  repository/ (JpaRepository)  →  entity/ (@Entity)  →  MySQL
```

## Ana Sayfalar

- `/` — Ana sayfa (astro modülleri kataloğu)
- `/burclar` — Burç yorumları
- `/dogum-haritasi` — Doğum haritası
- `/fal` — Tarot & kahve falı
- `/uyum` — İlişki uyumu (sinastri)
- `/gunluk` — Kişisel notlar (giriş zorunlu)
- `/login`, `/kayit` — Giriş / kayıt
- `/swagger-ui.html` — REST API dokümantasyonu
