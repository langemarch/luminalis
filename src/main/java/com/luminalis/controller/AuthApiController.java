package com.luminalis.controller;

import com.luminalis.config.JwtUtil;
import com.luminalis.entity.Kullanici;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.DogumBilgisiServis;
import com.luminalis.service.KullaniciDetayServis;
import com.luminalis.service.KullaniciServis;
import com.luminalis.service.YapayZekaServis;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthApiController {

    private final KullaniciServis kullaniciServis;
    private final KullaniciRepository kullaniciRepository;
    private final KullaniciDetayServis detayServis;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final DogumBilgisiServis dogumBilgisiServis;
    private final YapayZekaServis yapayZekaServis;

    public AuthApiController(
            KullaniciServis kullaniciServis,
            KullaniciRepository kullaniciRepository,
            KullaniciDetayServis detayServis,
            PasswordEncoder passwordEncoder,
            JwtUtil jwtUtil,
            DogumBilgisiServis dogumBilgisiServis,
            YapayZekaServis yapayZekaServis
    ) {
        this.kullaniciServis = kullaniciServis;
        this.kullaniciRepository = kullaniciRepository;
        this.detayServis = detayServis;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.dogumBilgisiServis = dogumBilgisiServis;
        this.yapayZekaServis = yapayZekaServis;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "healthy",
                "app", "Luminalis Java Spring Boot API",
                "version", "2.0.0",
                "backend", "java-spring-boot",
                "ai_provider", "gemini",
                "gemini_active", yapayZekaServis.isGeminiActive(),
                "model", yapayZekaServis.getPrimaryModel(),
                "timestamp", Instant.now().toString()
        );
    }

    @PostMapping("/auth/register")
    public ResponseEntity<?> register(@RequestBody Map<String, Object> req) {
        try {
            String email = String.valueOf(req.getOrDefault("email", "")).trim();
            String password = String.valueOf(req.getOrDefault("password", ""));
            String name = String.valueOf(req.getOrDefault("name", req.getOrDefault("adSoyad", ""))).trim();
            Kullanici k = kullaniciServis.kaydet(email, name, password);
            String token = jwtUtil.createAccessToken(k.getEmail(), k.getRol());
            return ResponseEntity.ok(Map.of(
                    "accessToken", token,
                    "token", token,
                    "refreshToken", jwtUtil.createRefreshToken(k.getEmail()),
                    "user", toUserDto(k)
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("detail", ex.getMessage()));
        }
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody Map<String, Object> req) {
        String email = String.valueOf(req.getOrDefault("email", "")).toLowerCase().strip();
        String password = String.valueOf(req.getOrDefault("password", ""));
        try {
            UserDetails u = detayServis.loadUserByUsername(email);
            if (!passwordEncoder.matches(password, u.getPassword())) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Hatalı e-posta veya şifre."));
            }
            Kullanici k = kullaniciServis.findByEmail(email);
            String token = jwtUtil.createAccessToken(k.getEmail(), k.getRol());
            return ResponseEntity.ok(Map.of(
                    "accessToken", token,
                    "token", token,
                    "refreshToken", jwtUtil.createRefreshToken(k.getEmail()),
                    "user", toUserDto(k)
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Hatalı e-posta veya şifre."));
        }
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<?> refresh(@RequestBody Map<String, Object> req) {
        String rt = String.valueOf(req.getOrDefault("refreshToken", ""));
        try {
            String email = jwtUtil.extractRefreshEmail(rt);
            Kullanici k = kullaniciServis.findByEmail(email);
            String newToken = jwtUtil.createAccessToken(k.getEmail(), k.getRol());
            return ResponseEntity.ok(Map.of("token", newToken, "refreshToken", jwtUtil.createRefreshToken(k.getEmail())));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Oturum süresi doldu."));
        }
    }

    @GetMapping("/auth/me")
    public ResponseEntity<?> me(Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Oturum gerekli."));
        }
        Kullanici k = kullaniciServis.findByEmail(principal.getName());
        return ResponseEntity.ok(toUserDto(k));
    }

    @PutMapping("/auth/birth-info")
    public ResponseEntity<?> updateBirthInfo(@RequestBody Map<String, Object> body, Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Oturum gerekli."));
        }
        try {
            Kullanici k = kullaniciServis.updateBirthInfo(principal.getName(), dogumBilgisiServis.dogrulaVeJsonYap(body));
            return ResponseEntity.ok(toUserDto(k));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("detail", e.getMessage()));
        }
    }

    @PutMapping("/auth/profile")
    public ResponseEntity<?> updateProfile(@RequestBody Map<String, Object> body, Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Oturum gerekli."));
        }
        Kullanici k = kullaniciServis.findByEmail(principal.getName());
        if (body.get("name") != null) {
            k.setAdSoyad(KullaniciServis.temizMetin(String.valueOf(body.get("name"))));
        }
        k = kullaniciRepository.save(k);
        return ResponseEntity.ok(toUserDto(k));
    }

    @PostMapping("/auth/premium/early-access")
    public ResponseEntity<?> earlyAccess(Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Oturum gerekli."));
        }
        Kullanici k = kullaniciServis.findByEmail(principal.getName());
        k.setPremium(true);
        k = kullaniciRepository.save(k);
        return ResponseEntity.ok(toUserDto(k));
    }

    @DeleteMapping("/auth/account")
    public ResponseEntity<?> deleteAccount(Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("detail", "Oturum gerekli."));
        }
        kullaniciRepository.findByEmail(principal.getName()).ifPresent(kullaniciServis::hesabiTamamenSil);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    private Map<String, Object> toUserDto(Kullanici k) {
        Map<String, Object> dto = new HashMap<>();
        dto.put("id", String.valueOf(k.getId()));
        dto.put("email", k.getEmail());
        dto.put("name", k.getAdSoyad());
        dto.put("role", k.getRol());
        dto.put("isPremium", Boolean.TRUE.equals(k.getPremium()));
        dto.put("credits", k.getKrediBakiyesi());
        dto.put("theme", "light");
        dto.put("birthInfo", dogumBilgisiServis.oku(k));
        dto.put("createdAt", k.getOlusturmaZamani() != null ? k.getOlusturmaZamani().toString() : "");
        return dto;
    }
}
