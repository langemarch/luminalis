package com.luminalis.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Yapay zekâ uçlarını (/api/ai/** ve /api/chat) aşırı istekten koruyan
 * basit ve anlaşılır Rate Limit (Hız Sınırlama) filtresi.
 * Her IP için 1 dakikalık pencerede en fazla 20 AI isteğine izin verir.
 * Şifre denemelerine karşı giriş, kayıt ve arkadaş ekleme uçları dakikada 15 istekle sınırlıdır.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int DAKIKA_LIMITI = 20;
    private static final int HESAP_LIMITI = 15;
    private static final Set<String> HESAP_YOLLARI = Set.of(
            "/api/auth/login", "/api/auth/register", "/login", "/kayit", "/api/friends/add",
            "/api/auth/change-password", "/api/auth/forgot-password", "/api/auth/reset-password", "/api/auth/google",
            "/sifremi-unuttum", "/sifre-sifirla");
    private static final long PENCERE_MS = 60_000L;

    private static class Pencere {
        long baslangicMs;
        int sayac;
        Pencere(long baslangicMs, int sayac) {
            this.baslangicMs = baslangicMs;
            this.sayac = sayac;
        }
    }

    private final ConcurrentHashMap<String, Pencere> kayitlar = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        // Temel güvenlik başlıkları
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");

        String path = request.getRequestURI();
        boolean aiYolu = path != null && (path.startsWith("/api/ai/") || path.equals("/api/chat")
                || path.equals("/api/astrology/synastry") || path.equals("/api/astrology/event-impact"));
        boolean hesapYolu = path != null && HESAP_YOLLARI.contains(path);

        if ((!aiYolu && !hesapYolu) || !"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank()) {
            ip = request.getRemoteAddr();
        } else {
            ip = ip.split(",")[0].trim();
        }

        int limit = hesapYolu ? HESAP_LIMITI : DAKIKA_LIMITI;
        String anahtar = (hesapYolu ? "hesap:" : "ai:") + ip;
        long simdi = System.currentTimeMillis();
        if (kayitlar.size() > 10_000) {
            kayitlar.values().removeIf(v -> (simdi - v.baslangicMs) > PENCERE_MS);
        }
        Pencere p = kayitlar.compute(anahtar, (k, mevcut) -> {
            if (mevcut == null || (simdi - mevcut.baslangicMs) > PENCERE_MS) {
                return new Pencere(simdi, 1);
            }
            mevcut.sayac++;
            return mevcut;
        });

        int kalan = Math.max(0, limit - p.sayac);
        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(kalan));

        if (p.sayac > limit) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/json;charset=UTF-8");
            String neden = hesapYolu ? "Çok fazla deneme yaptın." : "Kısa sürede çok fazla istek gönderdin.";
            response.getWriter().write("{\"detail\":\"" + neden + " Lütfen 1 dakika bekleyip tekrar dene.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
