package com.luminalis.controller;

import com.luminalis.entity.Kullanici;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.KrediServis;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Web ve mobil istemcilerin kredi bakiyesini sorguladığı ve günlük bonus aldığı REST API.
 */
@RestController
@RequestMapping("/api/credits")
public class KrediApiController {

    private final KullaniciRepository kullaniciRepository;
    private final KrediServis krediServis;

    public KrediApiController(KullaniciRepository kullaniciRepository, KrediServis krediServis) {
        this.kullaniciRepository = kullaniciRepository;
        this.krediServis = krediServis;
    }

    @GetMapping("/status")
    public Map<String, Object> status(Principal principal) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (principal == null) {
            out.put("loggedIn", false);
            out.put("credits", 5);
            out.put("unlimited", false);
            out.put("isPremium", false);
            out.put("dailyBonusAvailable", false);
            return out;
        }
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElse(null);
        if (k == null) {
            out.put("loggedIn", false);
            out.put("credits", 0);
            out.put("unlimited", false);
            return out;
        }
        out.put("loggedIn", true);
        out.put("email", k.getEmail());
        out.put("name", k.getAdSoyad());
        out.put("credits", k.getKrediBakiyesi());
        out.put("isPremium", Boolean.TRUE.equals(k.getPremium()));
        out.put("unlimited", krediServis.sinirsizMi(k));
        out.put("dailyBonusAvailable", krediServis.gunlukBonusAlinabilirMi(k));
        return out;
    }

    @PostMapping("/daily-bonus")
    public ResponseEntity<?> claimDailyBonus(Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("detail", "Günlük kredi için giriş yapmalısın."));
        }
        Kullanici k = kullaniciRepository.findByEmail(principal.getName()).orElse(null);
        if (k == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("detail", "Kullanıcı bulunamadı."));
        }
        if (!krediServis.gunlukBonusAlinabilirMi(k)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "detail", "Bugünkü kredini zaten aldın.",
                    "credits", k.getKrediBakiyesi()
            ));
        }
        k = krediServis.gunlukBonusVer(k);
        return ResponseEntity.ok(Map.of(
                "ok", true,
                "message", "3 kredi hesabına eklendi.",
                "credits", k.getKrediBakiyesi(),
                "dailyBonusAvailable", false
        ));
    }
}
