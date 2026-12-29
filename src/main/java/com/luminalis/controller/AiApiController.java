package com.luminalis.controller;

import com.luminalis.entity.AiIcerikRaporu;
import com.luminalis.entity.KayitliOkuma;
import com.luminalis.entity.Kullanici;
import com.luminalis.repository.AiIcerikRaporuRepository;
import com.luminalis.repository.KayitliOkumaRepository;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.KrediServis;
import com.luminalis.service.YapayZekaServis;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.*;

/**
 * Yapay Zekâ (Gemini) Fal ve Analiz API Uçları.
 * - Giriş yapmış kullanıcıda kredi kontrolü yapar (Plus/Admin sınırsız).
 * - Başarılı her AI yorumunu otomatik olarak Okuma Geçmişi (KayitliOkuma) tablosuna kaydeder.
 */
@RestController
@RequestMapping("/api/ai")
public class AiApiController {

    private final YapayZekaServis yapayZekaServis;
    private final AiIcerikRaporuRepository reportRepository;
    private final KullaniciRepository kullaniciRepository;
    private final KayitliOkumaRepository okumaRepository;
    private final KrediServis krediServis;

    public AiApiController(
            YapayZekaServis yapayZekaServis,
            AiIcerikRaporuRepository reportRepository,
            KullaniciRepository kullaniciRepository,
            KayitliOkumaRepository okumaRepository,
            KrediServis krediServis
    ) {
        this.yapayZekaServis = yapayZekaServis;
        this.reportRepository = reportRepository;
        this.kullaniciRepository = kullaniciRepository;
        this.okumaRepository = okumaRepository;
        this.krediServis = krediServis;
    }

    private Kullanici findUser(Principal principal) {
        if (principal == null) return null;
        return kullaniciRepository.findByEmail(principal.getName()).orElse(null);
    }

    private String userName(Kullanici k) {
        if (k == null || k.getAdSoyad() == null || k.getAdSoyad().isBlank()) return "Danışan";
        return k.getAdSoyad();
    }

    private void saveHistory(Kullanici k, String type, String title, String content) {
        if (k == null || content == null || content.isBlank()) return;
        try {
            KayitliOkuma r = new KayitliOkuma();
            r.setKullanici(k);
            r.setType(type);
            r.setTitle(title);
            r.setSummary(content);
            okumaRepository.save(r);
        } catch (Exception ignored) {}
    }

    private ResponseEntity<?> aiReply(Principal principal, String type, String title, int cost, String prompt, int maxTokens) {
        Kullanici k = findUser(principal);
        if (k != null && !krediServis.krediHarca(k, cost)) {
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(Map.of(
                    "detail", "Kredin kalmadı. Profilinden günlük 3 kredini alabilirsin.",
                    "credits", k.getKrediBakiyesi()
            ));
        }

        Optional<String> text = yapayZekaServis.generateText(prompt, YapayZekaServis.DEFAULT_SYSTEM_PROMPT, maxTokens);
        if (text.isEmpty()) {
            // Servis yanıt veremezse düşülen krediyi geri iade et
            if (k != null && !krediServis.sinirsizMi(k)) {
                krediServis.krediEkle(k, cost);
            }
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("detail", "Yorum şu an hazırlanamadı. Lütfen birazdan tekrar dene."));
        }

        saveHistory(k, type, title, text.get());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("interpretation", text.get());
        out.put("text", text.get());
        if (k != null) {
            out.put("creditsRemaining", krediServis.sinirsizMi(k) ? -1 : k.getKrediBakiyesi());
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/natal")
    public ResponseEntity<?> natal(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        String sun = String.valueOf(req.getOrDefault("sunSign", "Belirtilmedi"));
        String prompt = "Danışan: " + userName(k)
                + "\nDoğum Tarihi: " + req.getOrDefault("date", "Belirtilmedi")
                + ", Saat: " + req.getOrDefault("time", "Belirtilmedi")
                + ", Yer: " + req.getOrDefault("place", "Belirtilmedi")
                + "\nGüneş Burcu: " + sun
                + ", Ay Burcu: " + req.getOrDefault("moonSign", "Belirtilmedi")
                + ", Yükselen: " + req.getOrDefault("risingSign", "Belirtilmedi")
                + "\n\nBu haritaya göre kişinin karakterini, güçlü yanlarını ve zorlandığı konuları anlat. "
                + "3 kısa paragraf yaz.";
        return aiReply(principal, "natal", "Doğum Haritası Analizi (" + sun + ")", 1, prompt, 1000);
    }

    @PostMapping("/tarot")
    public ResponseEntity<?> tarot(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        String spreadTitle = String.valueOf(req.getOrDefault("spread_title", "Tarot Açılımı"));
        String question = String.valueOf(req.getOrDefault("question", "Genel Yaşam ve Ruhsal Rehberlik"));
        StringBuilder cardsText = new StringBuilder();
        Object rawCards = req.get("cards");
        if (rawCards instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> c) {
                    cardsText.append("Konum: ").append(c.get("position"))
                            .append(" | Kart: ").append(c.get("name"))
                            .append(" (").append(c.get("element")).append(") - ")
                            .append(c.get("upright")).append("\n");
                }
            }
        }
        String prompt = "Danışan: " + userName(k)
                + "\nTarot Açılımı: " + spreadTitle
                + "\nNiyet: " + question
                + "\nÇekilen Kartlar:\n" + cardsText
                + "\nKartları sorulan soruya göre birlikte yorumla. 3 kısa paragraf yaz.";
        return aiReply(principal, "tarot", spreadTitle, 1, prompt, 1000);
    }

    @PostMapping("/dream")
    public ResponseEntity<?> dream(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        String dreamText = String.valueOf(req.getOrDefault("dream", ""));
        String prompt = "Danışan: " + userName(k)
                + "\nBurç: " + req.getOrDefault("sign", "")
                + "\nRüya Metni: " + dreamText
                + "\n\nRüyadaki sembolleri açıkla ve rüyayı günlük hayatla ilişkilendirerek yorumla. 2 kısa paragraf yaz.";
        String shortTitle = dreamText.length() > 38 ? dreamText.substring(0, 38) + "..." : dreamText;
        return aiReply(principal, "dream", "Rüya Tabiri: " + shortTitle, 1, prompt, 1000);
    }

    @PostMapping("/coffee")
    public ResponseEntity<?> coffee(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        String prompt = "Danışan: " + userName(k)
                + "\nSemboller: " + req.getOrDefault("symbols", "Belirtilmemiş")
                + "\nNotlar: " + req.getOrDefault("notes", "Yok")
                + "\n\nBu sembolleri samimi bir fal yorumu olarak 2 kısa paragrafta anlat.";
        return aiReply(principal, "coffee", "Kahve Falı Yorumu", 1, prompt, 950);
    }

    @PostMapping("/coffee/photo")
    public ResponseEntity<?> coffeePhoto(@RequestBody Map<String, Object> req, Principal principal) {
        String cup = req.get("imageBase64") != null ? String.valueOf(req.get("imageBase64")) : null;
        String cupMime = req.get("mimeType") != null ? String.valueOf(req.get("mimeType")) : "image/jpeg";
        String saucer = req.get("saucerImageBase64") != null ? String.valueOf(req.get("saucerImageBase64")) : null;
        String saucerMime = req.get("saucerMimeType") != null ? String.valueOf(req.get("saucerMimeType")) : "image/jpeg";
        String notes = req.get("notes") != null ? String.valueOf(req.get("notes")) : null;

        if (cup == null || cup.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("detail", "Fincan fotoğrafı gerekli."));
        }

        Kullanici k = findUser(principal);
        int cost = 2;
        if (k != null && !krediServis.krediHarca(k, cost)) {
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(Map.of(
                    "detail", "Kahve falı için 2 kredi gerekir. Profilinden günlük 3 kredini alabilirsin.",
                    "credits", k.getKrediBakiyesi()
            ));
        }

        Optional<String> res = yapayZekaServis.analyzeCoffeeVision(cup, cupMime, saucer, saucerMime, notes);
        if (res.isEmpty()) {
            if (k != null && !krediServis.sinirsizMi(k)) krediServis.krediEkle(k, cost);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("detail", "Fotoğraf şu an yorumlanamadı. Lütfen birazdan tekrar dene."));
        }
        if (res.get().trim().startsWith("INVALID_IMAGE")) {
            if (k != null && !krediServis.sinirsizMi(k)) krediServis.krediEkle(k, cost);
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(Map.of("detail", "Fincanın telveli içini net gösteren bir fotoğraf seç."));
        }

        String title = (saucer != null && !saucer.isBlank()) ? "Kahve Falı (fincan ve tabak)" : "Kahve Falı";
        saveHistory(k, "coffee", title, res.get());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("interpretation", res.get());
        out.put("text", res.get());
        if (k != null) {
            out.put("creditsRemaining", krediServis.sinirsizMi(k) ? -1 : k.getKrediBakiyesi());
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/compatibility")
    public ResponseEntity<?> compatibility(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        String pName = String.valueOf(req.getOrDefault("partner_name", "Partner"));
        String prompt = "Birinci Kişi (" + userName(k) + "): " + req.getOrDefault("my_sign", "")
                + "\nİkinci Kişi (" + pName + "): " + req.getOrDefault("partner_sign", "")
                + "\n\nBu iki burcun nerede iyi anlaşacağını ve nerede zorlanabileceğini 2 kısa paragrafta anlat.";
        return aiReply(principal, "compatibility", "İlişki Uyumu (" + pName + ")", 1, prompt, 1000);
    }

    @PostMapping("/solar-return")
    public ResponseEntity<?> solarReturn(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        String sun = String.valueOf(req.getOrDefault("sunSign", "Boğa"));
        String prompt = "Danışan: " + userName(k)
                + "\nGüneş Burcu: " + sun
                + "\nDoğum Tarihi / Yeri: " + req.getOrDefault("birthDate", "Belirtilmedi") + " · " + req.getOrDefault("birthPlace", "Türkiye")
                + "\nÖne Çıkan Aşk Ayı: " + req.getOrDefault("peakLove", "Yakın dönem")
                + "\nÖne Çıkan Kariyer Ayı: " + req.getOrDefault("peakCareer", "Orta dönem")
                + "\nÖne Çıkan Finans Ayı: " + req.getOrDefault("peakFinance", "İlerleyen dönem")
                + "\n\nÖnümüzdeki 12 ayı aşk, iş ve para açısından 3 kısa paragrafta anlat.";
        return aiReply(principal, "solar-return", "Güneş Dönüşü (" + sun + ")", 1, prompt, 1100);
    }

    @PostMapping("/runes")
    public ResponseEntity<?> runes(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        StringBuilder sb = new StringBuilder();
        Object rawRunes = req.get("runes");
        if (rawRunes instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> r) {
                    sb.append(r.get("position")).append(": ").append(r.get("name"))
                            .append(" (").append(r.get("meaning")).append(") - ")
                            .append(r.get("message")).append("\n");
                }
            }
        }
        String spread = String.valueOf(req.getOrDefault("spread", "Tek Taş"));
        String prompt = "Danışan: " + userName(k)
                + "\nRün Açılımı: " + spread
                + "\nNiyet: " + req.getOrDefault("question", "Genel")
                + "\nÇekilen İskandinav Elder Futhark Rünleri:\n" + sb
                + "\nTaşları sorulan soruya göre birlikte yorumla. 2 kısa paragraf yaz.";
        return aiReply(principal, "runes", "Rün Açılımı (" + spread + ")", 1, prompt, 850);
    }

    @PostMapping("/life-cycles")
    public ResponseEntity<?> lifeCycles(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        StringBuilder sb = new StringBuilder();
        Object rawChapters = req.get("chapters");
        if (rawChapters instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> c) {
                    sb.append(c.get("title")).append(" (").append(c.get("planet")).append(", ")
                            .append(c.get("startDate")).append(" - ").append(c.get("endDate"))
                            .append(", İlerleme: %").append(c.get("progress")).append(")\n");
                }
            }
        }
        String prompt = "Danışan: " + userName(k) + " (Burç: " + req.getOrDefault("sunSign", "Boğa") + ")"
                + "\nAktif Yaşam Döngüleri:\n" + sb
                + "\nBu dönemlerin kişinin işine, ilişkilerine ve kararlarına etkisini astroloji terimi kullanmadan 2 kısa paragrafta anlat.";
        return aiReply(principal, "life-cycles", "Yaşam Döngüleri", 1, prompt, 950);
    }

    @PostMapping("/numerology")
    public ResponseEntity<?> numerology(@RequestBody Map<String, Object> req, Principal principal) {
        Kullanici k = findUser(principal);
        String lp = String.valueOf(req.getOrDefault("lifePath", "1"));
        String prompt = "Danışan: " + req.getOrDefault("name", userName(k))
                + "\nDoğum Tarihi: " + req.getOrDefault("birthDate", "Belirtilmedi")
                + "\nYaşam Yolu Sayısı: " + lp
                + " | Kişisel Yıl Sayısı: " + req.getOrDefault("personalYear", "1")
                + " | İfade Sayısı: " + req.getOrDefault("expression", "1")
                + "\n\nBu sayıları kişinin karakteri ve bu yılı açısından 2 kısa paragrafta yorumla.";
        return aiReply(principal, "numerology", "Numeroloji Analizi (Yaşam Yolu " + lp + ")", 1, prompt, 900);
    }

    @PostMapping("/report")
    public Map<String, Object> report(@RequestBody Map<String, Object> req, Principal principal) {
        String email = principal != null ? principal.getName() : "misafir";
        String feature = String.valueOf(req.getOrDefault("feature", "genel"));
        String reason = String.valueOf(req.getOrDefault("reason", ""));
        String icerik = req.get("content_excerpt") != null ? String.valueOf(req.get("content_excerpt")) : "";
        if (icerik.length() > 2000) icerik = icerik.substring(0, 2000);
        AiIcerikRaporu saved = reportRepository.save(new AiIcerikRaporu(email, feature, reason, icerik));
        return Map.of(
                "ok", true,
                "reportId", String.valueOf(saved.getId()),
                "message", "Bildiriminiz alındı. Güvenlik ekibimiz tarafından incelenecektir."
        );
    }
}
