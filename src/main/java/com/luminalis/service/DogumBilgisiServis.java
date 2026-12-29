package com.luminalis.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luminalis.entity.Kullanici;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kullanıcının doğum bilgisini doğrular, okur ve Güneş / Ay / Yükselen burçlarını ekler.
 * Burçlar saklanmaz, her okumada doğum tarihinden hesaplanır; böylece eski kayıtlar da doğru görünür.
 */
@Service
public class DogumBilgisiServis {

    /** Gemini API koşulları uygulamanın yalnızca yetişkinlere açık olmasını ister. */
    private static final int EN_KUCUK_YAS = 18;

    private final EfemerisServis efemerisServis;
    private final ObjectMapper objectMapper;

    public DogumBilgisiServis(EfemerisServis efemerisServis, ObjectMapper objectMapper) {
        this.efemerisServis = efemerisServis;
        this.objectMapper = objectMapper;
    }

    /** İstekten gelen doğum bilgisini doğrular ve veritabanına yazılacak JSON metnini üretir. */
    public String dogrulaVeJsonYap(Map<String, Object> istek) {
        String tarih = metin(istek.get("date"));
        String saat = metin(istek.get("time"));
        String yer = KullaniciServis.temizMetin(metin(istek.get("place")));

        LocalDate gun;
        try {
            gun = LocalDate.parse(tarih);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Geçerli bir doğum tarihi seçin.");
        }
        if (gun.getYear() < 1900 || gun.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Doğum tarihi 1900 ile bugün arasında olmalı.");
        }
        if (gun.isAfter(LocalDate.now().minusYears(EN_KUCUK_YAS))) {
            throw new IllegalArgumentException("Luminalis yalnızca 18 yaş ve üzeri içindir.");
        }
        if (!saat.isEmpty()) {
            try {
                saat = LocalTime.parse(saat).toString().substring(0, 5);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Doğum saatini SS:DD biçiminde girin.");
            }
        }
        if (yer.length() > 120) {
            throw new IllegalArgumentException("Doğum yeri en fazla 120 karakter olabilir.");
        }

        Map<String, Object> kayit = new LinkedHashMap<>();
        kayit.put("date", gun.toString());
        kayit.put("time", saat.isEmpty() ? null : saat);
        kayit.put("place", yer);
        try {
            return objectMapper.writeValueAsString(kayit);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Kayıtlı doğum bilgisini burçlarıyla birlikte döndürür; bilgi yoksa boş harita döner. */
    public Map<String, Object> oku(Kullanici k) {
        Map<String, Object> bilgi = new LinkedHashMap<>();
        String json = k.getDogumBilgisiJson();
        if (json != null && !json.isBlank()) {
            try {
                bilgi.putAll(objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {}));
            } catch (JsonProcessingException e) {
                return bilgi;
            }
        }

        String tarih = metin(bilgi.get("date"));
        if (tarih.isEmpty()) return bilgi;
        try {
            LocalDate.parse(tarih);
        } catch (DateTimeParseException e) {
            return bilgi;
        }

        String saat = metin(bilgi.get("time"));
        Map<String, Object> harita = efemerisServis.calculateNatalChart(
                tarih, saat.isEmpty() ? null : saat, metin(bilgi.get("place")));
        bilgi.put("sunSign", gezegenBurcu(harita, "sun"));
        bilgi.put("moonSign", gezegenBurcu(harita, "moon"));
        if (saat.isEmpty()) {
            bilgi.remove("risingSign"); // Yükselen burç doğum saati olmadan hesaplanamaz
        } else {
            bilgi.put("risingSign", ((Map<?, ?>) harita.get("ascendant")).get("signId"));
        }
        return bilgi;
    }

    private static Object gezegenBurcu(Map<String, Object> harita, String gezegenId) {
        for (Object o : (List<?>) harita.get("planets")) {
            Map<?, ?> gezegen = (Map<?, ?>) o;
            if (gezegenId.equals(gezegen.get("id"))) return gezegen.get("signId");
        }
        throw new IllegalStateException("Haritada gezegen yok: " + gezegenId);
    }

    private static String metin(Object deger) {
        return deger == null ? "" : String.valueOf(deger).trim();
    }
}
