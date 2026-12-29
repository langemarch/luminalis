package com.luminalis.controller;

import com.luminalis.entity.ArsivUrunu;
import com.luminalis.entity.Kullanici;
import com.luminalis.entity.OdemeIslemi;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.KozmikArsivServis;
import com.luminalis.service.OdemeServis;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * iyzico Checkout Form Web MVC + REST API Kontrolcüsü (Hafta 12).
 * - GET  /odeme              : Kredi & Plus paket mağazası + ödeme geçmişi
 * - POST /odeme/baslat       : Sipariş özeti + gömülü iyzico Checkout Form (odeme.html)
 * - POST/GET /odeme/callback : iyzico doğrulama dönüşü + bakiye/Plus güncelleme (odeme-sonuc.html)
 * - POST /api/odeme/baslat   : React Native mobil uygulaması için iyzico paymentPageUrl üretimi
 */
@Controller
public class OdemeKontrol {

    private final OdemeServis odemeServis;
    private final KullaniciRepository kullaniciRepository;
    private final KozmikArsivServis kozmikArsivServis;

    public OdemeKontrol(
            OdemeServis odemeServis,
            KullaniciRepository kullaniciRepository,
            KozmikArsivServis kozmikArsivServis
    ) {
        this.odemeServis = odemeServis;
        this.kullaniciRepository = kullaniciRepository;
        this.kozmikArsivServis = kozmikArsivServis;
    }

    private void addUserAttrs(Model model, Principal principal) {
        if (principal != null) {
            model.addAttribute("kullaniciEmail", principal.getName());
            kullaniciRepository.findByEmail(principal.getName()).ifPresent(k -> {
                model.addAttribute("kullaniciRol", k.getRol());
                model.addAttribute("kullanici", k);
            });
        }
    }

    private String resolveOrigin(HttpServletRequest req) {
        String proto = req.getHeader("X-Forwarded-Proto");
        if (proto == null || proto.isBlank()) proto = req.getScheme();
        String host = req.getHeader("X-Forwarded-Host");
        if (host == null || host.isBlank()) host = req.getHeader("Host");
        if (host == null || host.isBlank()) {
            host = req.getServerName() + ((req.getServerPort() == 80 || req.getServerPort() == 443) ? "" : ":" + req.getServerPort());
        }
        return proto + "://" + host;
    }

    private String resolveClientIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }

    @GetMapping("/odeme")
    public String odemeMagaza(Model model, Principal principal) {
        addUserAttrs(model, principal);
        model.addAttribute("paketler", odemeServis.tumPaketler());
        model.addAttribute("iyzicoHazir", odemeServis.iyzicoYapilandirildiMi());
        model.addAttribute("iyzicoBaseUrl", odemeServis.getBaseUrl());

        if (principal != null) {
            model.addAttribute("gecmisOdemeler", odemeServis.kullaniciOdemeleri(principal.getName()));
            List<ArsivUrunu> arsiv = kozmikArsivServis.arsivUrunleriniGetir(principal.getName());
            model.addAttribute("arsivUrunleri", arsiv);
        } else {
            model.addAttribute("gecmisOdemeler", List.of());
            model.addAttribute("arsivUrunleri", List.of());
        }
        return "odeme-magaza";
    }

    @RequestMapping(value = "/odeme/baslat", method = {RequestMethod.GET, RequestMethod.POST})
    public String odemeFormuAc(
            @RequestParam(defaultValue = "KREDI_50") String paketKodu,
            @RequestParam(defaultValue = "1") int adet,
            HttpServletRequest request,
            Model model,
            Principal principal
    ) {
        if (principal == null) {
            return "redirect:/login";
        }
        addUserAttrs(model, principal);

        OdemeServis.OdemeBaslatmaSonucu sonuc = odemeServis.odemeBaslat(
                principal.getName(),
                paketKodu,
                adet,
                resolveOrigin(request),
                resolveClientIp(request)
        );

        model.addAttribute("paketKodu", paketKodu);
        model.addAttribute("kalemler", sonuc.kalemler());
        model.addAttribute("genelToplam", sonuc.genelToplam());
        model.addAttribute("iyzicoForm", sonuc.iyzicoFormHtml());
        model.addAttribute("iyzicoUrl", sonuc.paymentPageUrl());
        model.addAttribute("anahtarEksik", sonuc.anahtarEksik());
        model.addAttribute("hata", sonuc.hataMesaji());
        model.addAttribute("islem", sonuc.islem());
        model.addAttribute("iyzicoBaseUrl", odemeServis.getBaseUrl());
        return "odeme";
    }

    /**
     * iyzico ödeme tamamlandıktan sonra kullanıcıyı buraya POST (token=...) ile geri yönlendirir.
     * Kullanıcı oturum çerezi SameSite kısıtı nedeniyle gelmese bile işlem veritabanındaki
     * tekil iyzicoToken kaydı üzerinden güvenli şekilde doğrulanır.
     */
    @RequestMapping(value = "/odeme/callback", method = {RequestMethod.POST, RequestMethod.GET})
    public String odemeCallback(
            @RequestParam(value = "token", required = false) String token,
            Model model,
            Principal principal
    ) {
        addUserAttrs(model, principal);
        try {
            OdemeIslemi islem = odemeServis.odemeDogrula(token);
            model.addAttribute("islem", islem);
            model.addAttribute("basarili", "BASARILI".equals(islem.getDurum()));
            model.addAttribute("kullanici", islem.getKullanici());
            if (principal == null && islem.getKullanici() != null) {
                model.addAttribute("kullaniciEmail", islem.getKullanici().getEmail());
                model.addAttribute("kullaniciRol", islem.getKullanici().getRol());
            }
        } catch (Exception ex) {
            model.addAttribute("basarili", false);
            model.addAttribute("hata", ex.getMessage());
        }
        return "odeme-sonuc";
    }

    // ==================== REST API (REACT NATIVE MOBİL + SWAGGER) ====================

    @GetMapping("/api/odeme/paketler")
    @ResponseBody
    public Map<String, Object> paketlerApi() {
        return Map.of(
                "iyzicoActive", odemeServis.iyzicoYapilandirildiMi(),
                "sandbox", odemeServis.getBaseUrl().contains("sandbox"),
                "packages", odemeServis.tumPaketler()
        );
    }

    @PostMapping("/api/odeme/baslat")
    @ResponseBody
    public ResponseEntity<?> odemeBaslatApi(
            @RequestBody(required = false) Map<String, Object> body,
            HttpServletRequest request,
            Principal principal
    ) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("detail", "Ödeme başlatmak için giriş yapmalısınız."));
        }
        String paketKodu = body != null && body.get("paketKodu") != null
                ? String.valueOf(body.get("paketKodu"))
                : "PLUS_AYLIK";
        int adet = 1;
        if (body != null && body.get("adet") != null) {
            try { adet = Integer.parseInt(String.valueOf(body.get("adet"))); } catch (NumberFormatException ignored) {}
        }

        OdemeServis.OdemeBaslatmaSonucu sonuc = odemeServis.odemeBaslat(
                principal.getName(), paketKodu, adet, resolveOrigin(request), resolveClientIp(request)
        );
        if (!sonuc.basarili()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "ok", false,
                    "missingKeys", sonuc.anahtarEksik(),
                    "detail", sonuc.hataMesaji() != null ? sonuc.hataMesaji() : "Ödeme başlatılamadı."
            ));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("token", sonuc.token());
        out.put("paymentPageUrl", sonuc.paymentPageUrl());
        out.put("amount", sonuc.genelToplam());
        out.put("currency", "TRY");
        out.put("orderId", sonuc.islem().getId());
        return ResponseEntity.ok(out);
    }

    @GetMapping("/api/odeme/gecmis")
    @ResponseBody
    public ResponseEntity<?> odemeGecmisiApi(Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("detail", "Giriş gerekli."));
        }
        List<Map<String, Object>> items = odemeServis.kullaniciOdemeleri(principal.getName()).stream().map(o -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("paketKodu", o.getPaketKodu());
            m.put("paketAdi", o.getPaketAdi());
            m.put("tutar", o.getToplamTutar());
            m.put("durum", o.getDurum());
            m.put("paymentId", o.getIyzicoPaymentId());
            m.put("createdAt", o.getOlusturmaZamani());
            return m;
        }).toList();
        return ResponseEntity.ok(Map.of("payments", items));
    }
}
