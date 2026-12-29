package com.luminalis.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luminalis.entity.GunlukKaydi;
import com.luminalis.entity.KayitliOkuma;
import com.luminalis.entity.Kullanici;
import com.luminalis.entity.SohbetMesaji;
import com.luminalis.repository.GunlukRepository;
import com.luminalis.repository.KayitliOkumaRepository;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.repository.SohbetMesajiRepository;
import com.luminalis.service.DogumBilgisiServis;
import com.luminalis.service.EfemerisServis;
import com.luminalis.service.YapayZekaServis;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api")
public class PortalFeaturesController {

    private final KullaniciRepository kullaniciRepository;
    private final KayitliOkumaRepository okumaRepository;
    private final GunlukRepository gunlukRepository;
    private final SohbetMesajiRepository sohbetRepository;
    private final YapayZekaServis yapayZekaServis;
    private final EfemerisServis efemerisServis;
    private final DogumBilgisiServis dogumBilgisiServis;
    private final ObjectMapper objectMapper;

    public PortalFeaturesController(
            KullaniciRepository kullaniciRepository,
            KayitliOkumaRepository okumaRepository,
            GunlukRepository gunlukRepository,
            SohbetMesajiRepository sohbetRepository,
            YapayZekaServis yapayZekaServis,
            EfemerisServis efemerisServis,
            DogumBilgisiServis dogumBilgisiServis,
            ObjectMapper objectMapper
    ) {
        this.kullaniciRepository = kullaniciRepository;
        this.okumaRepository = okumaRepository;
        this.gunlukRepository = gunlukRepository;
        this.sohbetRepository = sohbetRepository;
        this.yapayZekaServis = yapayZekaServis;
        this.efemerisServis = efemerisServis;
        this.dogumBilgisiServis = dogumBilgisiServis;
        this.objectMapper = objectMapper;
    }

    // ==================== READINGS ====================
    @GetMapping("/readings")
    public ResponseEntity<?> listReadings(Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        List<Map<String, Object>> out = new ArrayList<>();
        for (KayitliOkuma r : okumaRepository.findByKullaniciOrderByCreatedAtDesc(k)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.getId()));
            m.put("type", r.getType());
            m.put("title", r.getTitle());
            m.put("subtitle", r.getSubtitle());
            m.put("content", r.getSummary());
            m.put("favorite", r.isFavorite());
            m.put("createdAt", r.getCreatedAt().toString());
            out.add(m);
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/readings")
    public ResponseEntity<?> createReading(@RequestBody Map<String, Object> req, Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        KayitliOkuma r = new KayitliOkuma();
        r.setKullanici(k);
        r.setType(String.valueOf(req.getOrDefault("type", "natal")));
        r.setTitle(String.valueOf(req.getOrDefault("title", "Yorum")));
        r.setSubtitle(req.get("subtitle") != null ? String.valueOf(req.get("subtitle")) : "");
        r.setSummary(sinirla(req.get("content")));
        try {
            r.setDataJson(objectMapper.writeValueAsString(req.getOrDefault("data", Map.of())));
        } catch (Exception ignored) {}
        r = okumaRepository.save(r);
        return ResponseEntity.ok(Map.of("id", String.valueOf(r.getId()), "ok", true));
    }

    @DeleteMapping("/readings/{id}")
    public ResponseEntity<?> deleteReading(@PathVariable Long id, Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        KayitliOkuma r = okumaRepository.findByIdAndKullanici(id, k).orElse(null);
        if (r == null) return bulunamadi();
        okumaRepository.delete(r);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @PutMapping("/readings/{id}/favorite")
    public ResponseEntity<?> toggleFavorite(@PathVariable Long id, Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        KayitliOkuma r = okumaRepository.findByIdAndKullanici(id, k).orElse(null);
        if (r == null) return bulunamadi();
        r.setFavorite(!r.isFavorite());
        okumaRepository.save(r);
        return ResponseEntity.ok(Map.of("id", String.valueOf(r.getId()), "favorite", r.isFavorite()));
    }

    // ==================== JOURNAL ====================
    @GetMapping("/journal")
    public ResponseEntity<?> listJournal(Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        List<Map<String, Object>> out = new ArrayList<>();
        for (GunlukKaydi g : gunlukRepository.findByKullaniciOrderByCreatedAtDesc(k)) {
            out.add(Map.of(
                    "id", String.valueOf(g.getId()),
                    "date", g.getTitle(),
                    "text", g.getContent(),
                    "createdAt", g.getCreatedAt().toString(),
                    "updatedAt", g.getCreatedAt().toString()
            ));
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/journal")
    public ResponseEntity<?> createJournal(@RequestBody Map<String, Object> req, Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        GunlukKaydi g = new GunlukKaydi();
        g.setKullanici(k);
        g.setTitle(String.valueOf(req.getOrDefault("date", LocalDate.now().toString())));
        g.setContent(sinirla(req.get("text")));
        g = gunlukRepository.save(g);
        return ResponseEntity.ok(Map.of("id", String.valueOf(g.getId()), "date", g.getTitle(), "text", g.getContent()));
    }

    @PutMapping("/journal/{id}")
    public ResponseEntity<?> updateJournal(@PathVariable Long id, @RequestBody Map<String, Object> req, Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        GunlukKaydi g = gunlukRepository.findByIdAndKullanici(id, k).orElse(null);
        if (g == null) return bulunamadi();
        if (req.get("date") != null) g.setTitle(String.valueOf(req.get("date")));
        if (req.get("text") != null) g.setContent(sinirla(req.get("text")));
        g = gunlukRepository.save(g);
        return ResponseEntity.ok(Map.of("id", String.valueOf(g.getId()), "date", g.getTitle(), "text", g.getContent()));
    }

    @DeleteMapping("/journal/{id}")
    public ResponseEntity<?> deleteJournal(@PathVariable Long id, Principal principal) {
        if (principal == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        GunlukKaydi g = gunlukRepository.findByIdAndKullanici(id, k).orElse(null);
        if (g == null) return bulunamadi();
        gunlukRepository.delete(g);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    private static void burcEkle(StringBuilder ctx, String etiket, Object burcId) {
        if (burcId != null) {
            ctx.append(etiket).append(" Burcu: ").append(EfemerisServis.signForId(String.valueOf(burcId)).name()).append("\n");
        }
    }

    private static ResponseEntity<?> bulunamadi() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("detail", "Kayıt bulunamadı."));
    }

    /** MySQL TEXT sütunu 64 KB ile sınırlıdır; daha uzun metin kaydı bozmasın. */
    private static String sinirla(Object metin) {
        String s = metin != null ? String.valueOf(metin) : "";
        return s.length() > 15_000 ? s.substring(0, 15_000) : s;
    }

    // ==================== DANIŞMAN SOHBETİ ====================
    @GetMapping("/chat")
    public ResponseEntity<?> listChatSessions(Principal principal) {
        if (principal == null) return ResponseEntity.ok(Map.of("sessions", List.of()));
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElse(null);
        if (k == null) return ResponseEntity.ok(Map.of("sessions", List.of()));

        Map<String, List<SohbetMesaji>> bySession = new LinkedHashMap<>();
        for (SohbetMesaji m : sohbetRepository.findByKullaniciOrderByCreatedAtAscIdAsc(k)) {
            bySession.computeIfAbsent(m.getSessionId(), x -> new ArrayList<>()).add(m);
        }
        List<Map<String, Object>> sessions = new ArrayList<>();
        for (Map.Entry<String, List<SohbetMesaji>> e : bySession.entrySet()) {
            List<SohbetMesaji> msgs = e.getValue();
            String title = msgs.stream().filter(m -> "user".equals(m.getRole())).findFirst()
                    .map(m -> m.getMessage().substring(0, Math.min(50, m.getMessage().length())))
                    .orElse("Yeni Sohbet");
            SohbetMesaji last = msgs.get(msgs.size() - 1);
            sessions.add(Map.of(
                    "sessionId", e.getKey(),
                    "title", title,
                    "lastMessage", last.getMessage().substring(0, Math.min(80, last.getMessage().length())),
                    "messageCount", msgs.size(),
                    "updatedAt", last.getCreatedAt().toString()
            ));
        }
        Collections.reverse(sessions);
        return ResponseEntity.ok(Map.of("sessions", sessions));
    }

    @GetMapping("/chat/{sessionId}")
    public ResponseEntity<?> chatHistory(@PathVariable String sessionId, Principal principal) {
        if (principal == null) return ResponseEntity.ok(Map.of("messages", List.of()));
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
        List<Map<String, Object>> out = new ArrayList<>();
        for (SohbetMesaji m : sohbetRepository.findByKullaniciAndSessionIdOrderByCreatedAtAscIdAsc(k, sessionId)) {
            out.add(Map.of("role", m.getRole(), "text", m.getMessage(), "ts", m.getCreatedAt().toString()));
        }
        return ResponseEntity.ok(Map.of("messages", out));
    }

    @PostMapping("/chat")
    public ResponseEntity<?> chat(@RequestBody Map<String, Object> req, Principal principal) {
        String sessionId = String.valueOf(req.getOrDefault("session_id", "default"));
        String message = String.valueOf(req.getOrDefault("message", "")).trim();
        String persona = String.valueOf(req.getOrDefault("persona", "astrologer")).toLowerCase().trim();
        if (message.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("detail", "Mesaj boş olamaz."));
        }
        if (message.length() > 4000) {
            return ResponseEntity.badRequest().body(Map.of("detail", "Mesaj en fazla 4000 karakter olabilir."));
        }

        Kullanici k = (principal != null)
                ? kullaniciRepository.findByEmail(principal.getName()).orElse(null)
                : null;

        String personaDirective = switch (persona) {
            case "abla" -> "ÜSLUP (FALCI ABLA): Mahalledeki fal bakan abla gibi samimi konuş. Kısa ve içten yaz, abartma.";
            case "pattern" -> "ÜSLUP (SADE REHBER): Astroloji terimi kullanma. Kişinin ne hissettiğini anlamaya çalış, gerekirse tek bir soru sor. Terapist gibi davranma; ciddi bir sıkıntı anlatılırsa bir uzmana veya yakınına danışmasını öner.";
            default -> "ÜSLUP (ASTROLOG): Sakin ve net konuş. Gezegenlerin durumunu kısaca söyle, günlük hayatta ne yapılabileceğini anlat.";
        };

        StringBuilder ctx = new StringBuilder();
        if (k != null) {
            // Ad ve doğum tarihi yerine yalnızca hesaplanan burçlar gönderilir.
            Map<String, Object> dogum = dogumBilgisiServis.oku(k);
            burcEkle(ctx, "Güneş", dogum.get("sunSign"));
            burcEkle(ctx, "Ay", dogum.get("moonSign"));
            burcEkle(ctx, "Yükselen", dogum.get("risingSign"));
        }
        List<Map<String, Object>> sky = efemerisServis.getPlanetaryPositions(Instant.now());
        ctx.append("Anlık Gökyüzü: ")
                .append(sky.get(0).get("name")).append(" ").append(sky.get(0).get("formatted")).append(", ")
                .append(sky.get(1).get("name")).append(" ").append(sky.get(1).get("formatted")).append(", ")
                .append(sky.get(2).get("name")).append(" ").append(sky.get(2).get("formatted"));

        String systemPrompt = YapayZekaServis.DEFAULT_SYSTEM_PROMPT + "\n\n" + personaDirective + "\n\nBAĞLAM:\n" + ctx;

        // Son 8 mesajı bağlam olarak ekle
        StringBuilder history = new StringBuilder();
        if (k != null) {
            List<SohbetMesaji> prev = sohbetRepository.findByKullaniciAndSessionIdOrderByCreatedAtAscIdAsc(k, sessionId);
            int start = Math.max(0, prev.size() - 8);
            for (int i = start; i < prev.size(); i++) {
                SohbetMesaji pm = prev.get(i);
                history.append(pm.getRole()).append(": ").append(pm.getMessage()).append("\n");
            }
        }
        String fullPrompt = history.isEmpty()
                ? message
                : "Sohbet Geçmişi:\n" + history + "\nKullanıcı: " + message + "\nRehber:";

        Optional<String> aiReply = yapayZekaServis.generateText(fullPrompt, systemPrompt, 950);
        if (aiReply.isEmpty()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("detail", "Danışman şu an yanıt veremiyor. Lütfen birazdan tekrar dene."));
        }
        String reply = aiReply.get();

        if (k != null) {
            SohbetMesaji userMsg = new SohbetMesaji();
            userMsg.setKullanici(k);
            userMsg.setSessionId(sessionId);
            userMsg.setRole("user");
            userMsg.setMessage(message);
            sohbetRepository.save(userMsg);

            SohbetMesaji botMsg = new SohbetMesaji();
            botMsg.setKullanici(k);
            botMsg.setSessionId(sessionId);
            botMsg.setRole("assistant");
            botMsg.setMessage(reply);
            sohbetRepository.save(botMsg);
        }

        return ResponseEntity.ok(Map.of("reply", reply));
    }
}
