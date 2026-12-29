package com.luminalis.controller;

import com.luminalis.entity.Arkadaslik;
import com.luminalis.entity.Kullanici;
import com.luminalis.repository.ArkadaslikRepository;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.DogumBilgisiServis;
import com.luminalis.service.EfemerisServis;
import com.luminalis.service.YapayZekaServis;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.*;

/**
 * Kozmik Çevre: e-posta ile arkadaşlık isteği, yanıtlama ve iki kişi arasında uyum analizi.
 * Burç bilgileri yalnızca istek kabul edildikten sonra karşı tarafa gösterilir.
 */
@RestController
@RequestMapping("/api/friends")
public class ArkadasController {

    private final ArkadaslikRepository arkadaslikRepository;
    private final KullaniciRepository kullaniciRepository;
    private final DogumBilgisiServis dogumBilgisiServis;
    private final EfemerisServis efemerisServis;
    private final YapayZekaServis yapayZekaServis;

    public ArkadasController(
            ArkadaslikRepository arkadaslikRepository,
            KullaniciRepository kullaniciRepository,
            DogumBilgisiServis dogumBilgisiServis,
            EfemerisServis efemerisServis,
            YapayZekaServis yapayZekaServis
    ) {
        this.arkadaslikRepository = arkadaslikRepository;
        this.kullaniciRepository = kullaniciRepository;
        this.dogumBilgisiServis = dogumBilgisiServis;
        this.efemerisServis = efemerisServis;
        this.yapayZekaServis = yapayZekaServis;
    }

    @GetMapping
    public List<Map<String, Object>> liste(Principal principal) {
        Kullanici ben = ben(principal);
        List<Map<String, Object>> sonuc = new ArrayList<>();
        for (Arkadaslik a : arkadaslikRepository.kullanicininKayitlari(ben.getId(), Arkadaslik.KABUL)) {
            Kullanici arkadas = a.digeri(ben);
            Map<String, Object> dogum = dogumBilgisiServis.oku(arkadas);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(arkadas.getId()));
            m.put("name", ad(arkadas));
            m.put("sunSign", dogum.get("sunSign"));
            m.put("moonSign", dogum.get("moonSign"));
            m.put("risingSign", dogum.get("risingSign"));
            m.put("addedAt", a.getOlusturmaZamani().toString());
            sonuc.add(m);
        }
        return sonuc;
    }

    @GetMapping("/requests")
    public Map<String, Object> istekler(Principal principal) {
        Kullanici ben = ben(principal);
        List<Map<String, Object>> gelen = new ArrayList<>();
        List<Map<String, Object>> giden = new ArrayList<>();
        for (Arkadaslik a : arkadaslikRepository.kullanicininKayitlari(ben.getId(), Arkadaslik.BEKLIYOR)) {
            boolean banaGeldi = a.getAlici().getId().equals(ben.getId());
            (banaGeldi ? gelen : giden).add(istekDto(a, a.digeri(ben)));
        }
        return Map.of("incoming", gelen, "outgoing", giden);
    }

    @PostMapping("/add")
    public ResponseEntity<?> ekle(@RequestBody Map<String, Object> istek, Principal principal) {
        Kullanici ben = ben(principal);
        String eposta = String.valueOf(istek.getOrDefault("query", "")).toLowerCase(Locale.ROOT).strip();
        if (!eposta.contains("@")) {
            return hata(HttpStatus.BAD_REQUEST, "Arkadaşının tam e-posta adresini gir.");
        }
        Kullanici hedef = kullaniciRepository.findByEmail(eposta).orElse(null);
        if (hedef == null) {
            return hata(HttpStatus.NOT_FOUND, "Bu e-posta adresinde bir kullanıcı bulunamadı.");
        }
        if (hedef.getId().equals(ben.getId())) {
            return hata(HttpStatus.BAD_REQUEST, "Kendine istek gönderemezsin.");
        }
        for (Arkadaslik a : arkadaslikRepository.aralarindakiKayitlar(ben.getId(), hedef.getId())) {
            boolean benGonderdim = a.getGonderen().getId().equals(ben.getId());
            if (Arkadaslik.KABUL.equals(a.getDurum())) {
                return hata(HttpStatus.CONFLICT, "Bu kişi zaten arkadaşın.");
            }
            if (Arkadaslik.BEKLIYOR.equals(a.getDurum())) {
                return hata(HttpStatus.CONFLICT, benGonderdim
                        ? "Arkadaşlık isteğin zaten bekliyor."
                        : "Bu kişiden gelen isteği önce yanıtla.");
            }
            if (benGonderdim) { // RED: reddedilen kişi tekrar tekrar istek gönderemesin
                return hata(HttpStatus.FORBIDDEN, "Bu kişiye yeniden istek gönderilemez.");
            }
        }
        Arkadaslik yeni = arkadaslikRepository.save(new Arkadaslik(ben, hedef));
        return ResponseEntity.ok(istekDto(yeni, hedef));
    }

    @PostMapping("/requests/{id}/respond")
    public ResponseEntity<?> yanitla(@PathVariable Long id, @RequestParam String decision, Principal principal) {
        Kullanici ben = ben(principal);
        if (!"accept".equals(decision) && !"decline".equals(decision)) {
            return hata(HttpStatus.BAD_REQUEST, "Geçersiz yanıt.");
        }
        Arkadaslik a = arkadaslikRepository.findByIdAndAliciIdAndDurum(id, ben.getId(), Arkadaslik.BEKLIYOR).orElse(null);
        if (a == null) return hata(HttpStatus.NOT_FOUND, "Bekleyen istek bulunamadı.");
        boolean kabul = "accept".equals(decision);
        a.setDurum(kabul ? Arkadaslik.KABUL : Arkadaslik.RED);
        arkadaslikRepository.save(a);
        return ResponseEntity.ok(Map.of("status", kabul ? "accepted" : "declined"));
    }

    @DeleteMapping("/requests/{id}")
    public ResponseEntity<?> istegiGeriAl(@PathVariable Long id, Principal principal) {
        Kullanici ben = ben(principal);
        Arkadaslik a = arkadaslikRepository.findByIdAndGonderenIdAndDurum(id, ben.getId(), Arkadaslik.BEKLIYOR).orElse(null);
        if (a == null) return hata(HttpStatus.NOT_FOUND, "Bekleyen istek bulunamadı.");
        arkadaslikRepository.delete(a);
        return ResponseEntity.ok(Map.of("status", "cancelled"));
    }

    @DeleteMapping("/{arkadasId}")
    public ResponseEntity<?> cikar(@PathVariable Long arkadasId, Principal principal) {
        Arkadaslik a = kabulEdilmis(ben(principal), arkadasId);
        if (a == null) return hata(HttpStatus.NOT_FOUND, "Arkadaş bulunamadı.");
        arkadaslikRepository.delete(a);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/compatibility/{arkadasId}")
    public ResponseEntity<?> uyum(@PathVariable Long arkadasId, Principal principal) {
        Kullanici ben = ben(principal);
        Arkadaslik a = kabulEdilmis(ben, arkadasId);
        if (a == null) return hata(HttpStatus.FORBIDDEN, "Bu kişi arkadaş listende yok.");
        Kullanici arkadas = a.digeri(ben);

        Map<String, Object> benim = dogumBilgisiServis.oku(ben);
        Map<String, Object> onun = dogumBilgisiServis.oku(arkadas);
        if (benim.get("sunSign") == null) {
            return hata(HttpStatus.BAD_REQUEST, "Uyum için önce kendi doğum bilgini girmelisin.");
        }
        if (onun.get("sunSign") == null) {
            return hata(HttpStatus.BAD_REQUEST, ad(arkadas) + " henüz doğum bilgisini girmemiş.");
        }

        Map<String, Object> sinastri = efemerisServis.calculateSynastry(gezegenler(benim), gezegenler(onun));
        Map<?, ?> puanlar = (Map<?, ?>) sinastri.get("scores");
        String prompt = "Kişi 1 (" + ad(ben) + "): " + EfemerisServis.signForId(String.valueOf(benim.get("sunSign"))).name()
                + "\nKişi 2 (" + ad(arkadas) + "): " + EfemerisServis.signForId(String.valueOf(onun.get("sunSign"))).name()
                + "\nHesaplanan uyum puanı: %" + puanlar.get("overall")
                + "\n\nBu iki arkadaş arasındaki uyumu ve birbirlerini nasıl destekleyebileceklerini anlatan sıcak bir yorum yaz. "
                + "Emoji, başlık veya madde işareti kullanma; 2 akıcı Türkçe paragraf yaz.";

        Map<String, Object> cevap = new LinkedHashMap<>();
        cevap.put("friend", Map.of("id", String.valueOf(arkadas.getId()), "name", ad(arkadas)));
        cevap.put("approximate", benim.get("time") == null || onun.get("time") == null);
        cevap.put("synastry", Map.of("scores", puanlar, "crossAspects", sinastri.get("aspects")));
        cevap.put("aiInterpretation",
                yapayZekaServis.generateText(prompt, YapayZekaServis.DEFAULT_SYSTEM_PROMPT, 700).orElse(null));
        return ResponseEntity.ok(cevap);
    }

    private Kullanici ben(Principal principal) {
        return kullaniciRepository.findByEmail(principal.getName()).orElseThrow();
    }

    private Arkadaslik kabulEdilmis(Kullanici ben, Long arkadasId) {
        return arkadaslikRepository.aralarindakiKayitlar(ben.getId(), arkadasId).stream()
                .filter(a -> Arkadaslik.KABUL.equals(a.getDurum()))
                .findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> gezegenler(Map<String, Object> dogum) {
        Object saat = dogum.get("time");
        return (List<Map<String, Object>>) efemerisServis.calculateNatalChart(
                String.valueOf(dogum.get("date")),
                saat != null ? String.valueOf(saat) : null,
                String.valueOf(dogum.getOrDefault("place", ""))).get("planets");
    }

    private static Map<String, Object> istekDto(Arkadaslik a, Kullanici karsi) {
        return Map.of(
                "id", String.valueOf(a.getId()),
                "userId", String.valueOf(karsi.getId()),
                "name", ad(karsi),
                "status", "pending",
                "createdAt", a.getOlusturmaZamani().toString());
    }

    private static String ad(Kullanici k) {
        return k.getAdSoyad() == null || k.getAdSoyad().isBlank() ? "Danışan" : k.getAdSoyad();
    }

    private static ResponseEntity<?> hata(HttpStatus durum, String mesaj) {
        return ResponseEntity.status(durum).body(Map.of("detail", mesaj));
    }
}
