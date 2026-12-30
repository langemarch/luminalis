package com.luminalis.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Google ile giriş (OAuth 2.0). Kullanıcı şifresini yalnızca Google'ın sayfasına yazar;
 * bize tek kullanımlık bir kod gelir, sunucu o kodla Google'dan kimlik bilgisini alır.
 */
@Service
public class GoogleServis {

    private static final Pattern EXPO_GO_ADRESI = Pattern.compile(
            "exps?://(localhost|127\\.0\\.0\\.1|10(\\.\\d{1,3}){3}|192\\.168(\\.\\d{1,3}){2}|172\\.(1[6-9]|2\\d|3[01])(\\.\\d{1,3}){2}"
                    + "|[a-z0-9-]+\\.on\\.expo\\.app)(:\\d{1,5})?(/[A-Za-z0-9/_-]*)?");
    private static final Pattern UYGULAMA_ADRESI = Pattern.compile("luminalis://[A-Za-z0-9/_-]*");
    private static final long BILET_SANIYE = 120;

    public record GoogleProfil(String googleId, String email, String ad) {}
    private record Bilet(String email, String meydanOkuma, boolean eskiSifreKapandi, Instant sonKullanma) {}
    public record BiletSonucu(String email, boolean eskiSifreKapandi) {}

    private final String istemciId;
    private final String istemciSifresi;
    private final String girisAdresi;
    private final String kodAdresi;
    private final String donusAdresi;
    private final boolean expoGoAcik;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final SecureRandom rastgele = new SecureRandom();
    private final ConcurrentHashMap<String, Bilet> biletler = new ConcurrentHashMap<>();

    public GoogleServis(
            @Value("${luminalis.google.client-id}") String istemciId,
            @Value("${luminalis.google.client-secret}") String istemciSifresi,
            @Value("${luminalis.google.auth-url}") String girisAdresi,
            @Value("${luminalis.google.token-url}") String kodAdresi,
            @Value("${luminalis.site-url}") String siteAdresi,
            @Value("${luminalis.google.expo-go}") boolean expoGoAcik,
            ObjectMapper json
    ) {
        this.istemciId = istemciId.strip();
        this.istemciSifresi = istemciSifresi.strip();
        this.girisAdresi = girisAdresi;
        this.kodAdresi = kodAdresi;
        this.donusAdresi = siteAdresi.replaceAll("/+$", "") + "/giris/google/donus";
        this.expoGoAcik = expoGoAcik;
        this.json = json;
    }

    public boolean acik() {
        return !istemciId.isBlank() && !istemciSifresi.isBlank();
    }

    public String rastgeleAnahtar() {
        byte[] b = new byte[32];
        rastgele.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Mobilde girişten sonra yalnızca kendi uygulamamıza dönülebilir. */
    public boolean donusIzinli(String adres) {
        return adres != null && (UYGULAMA_ADRESI.matcher(adres).matches()
                || (expoGoAcik && EXPO_GO_ADRESI.matcher(adres).matches()));
    }

    public String googleAdresi(String durum, String nonce) {
        return UriComponentsBuilder.fromHttpUrl(girisAdresi)
                .queryParam("client_id", "{id}").queryParam("redirect_uri", "{donus}")
                .queryParam("response_type", "code").queryParam("scope", "{kapsam}")
                .queryParam("state", "{durum}").queryParam("nonce", "{nonce}")
                .queryParam("prompt", "select_account")
                .encode()
                .buildAndExpand(istemciId, donusAdresi, "openid email profile", durum, nonce)
                .toUriString();
    }

    /** Google'dan gelen kodu kimlik bilgisine çevirir. Cevap doğrudan Google'dan HTTPS ile alınır. */
    public GoogleProfil kimlikAl(String kod, String nonce) throws Exception {
        String govde = Map.of(
                "code", kod, "client_id", istemciId, "client_secret", istemciSifresi,
                "redirect_uri", donusAdresi, "grant_type", "authorization_code"
        ).entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        HttpResponse<String> cevap = http.send(HttpRequest.newBuilder(URI.create(kodAdresi))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(govde)).build(), HttpResponse.BodyHandlers.ofString());
        if (cevap.statusCode() != 200) {
            throw new IllegalStateException("Google kodu kabul etmedi (" + cevap.statusCode() + ")");
        }
        String[] parca = json.readTree(cevap.body()).path("id_token").asText().split("\\.");
        if (parca.length != 3) throw new IllegalStateException("Google kimlik bilgisi göndermedi");
        JsonNode k = json.readTree(Base64.getUrlDecoder().decode(parca[1]));

        String veren = k.path("iss").asText();
        boolean gecerli = (veren.equals("https://accounts.google.com") || veren.equals("accounts.google.com"))
                && istemciId.equals(k.path("aud").asText())
                && nonce.equals(k.path("nonce").asText())
                && k.path("exp").asLong() > Instant.now().getEpochSecond()
                && !k.path("sub").asText().isBlank();
        if (!gecerli) throw new IllegalStateException("Google kimlik bilgisi doğrulanamadı");
        if (!k.path("email_verified").asBoolean() || k.path("email").asText().isBlank()) {
            throw new IllegalArgumentException("Google hesabının e-postası doğrulanmamış.");
        }
        return new GoogleProfil(k.path("sub").asText(), k.path("email").asText(), k.path("name").asText(""));
    }

    /** Mobil uygulamaya adres çubuğundan oturum anahtarı değil, 2 dakikalık tek kullanımlık bilet gider. */
    public String biletVer(String email, String meydanOkuma, boolean eskiSifreKapandi) {
        Instant simdi = Instant.now();
        biletler.values().removeIf(b -> b.sonKullanma().isBefore(simdi));
        String bilet = rastgeleAnahtar();
        biletler.put(bilet, new Bilet(email, meydanOkuma, eskiSifreKapandi, simdi.plusSeconds(BILET_SANIYE)));
        return bilet;
    }

    /** Bileti yalnızca girişi başlatan telefon kullanabilir: gizli sözcüğün özeti baştakiyle aynı olmalı. */
    public BiletSonucu biletKullan(String bilet, String gizliSozcuk) {
        Bilet b = biletler.remove(bilet);
        if (b == null || b.sonKullanma().isBefore(Instant.now()) || !MessageDigest.isEqual(
                ozet(gizliSozcuk).getBytes(StandardCharsets.US_ASCII), b.meydanOkuma().getBytes(StandardCharsets.US_ASCII))) {
            throw new IllegalArgumentException("Google girişi tamamlanamadı. Tekrar dene.");
        }
        return new BiletSonucu(b.email(), b.eskiSifreKapandi());
    }

    private static String ozet(String metin) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(metin.getBytes(StandardCharsets.UTF_8));
            StringBuilder s = new StringBuilder();
            for (byte x : h) s.append(String.format("%02x", x));
            return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
