package com.luminalis.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Mobil istemci oturumları için HMAC-SHA256 imzalı JWT üretir ve doğrular.
 */
@Component
public class JwtUtil {

    private static final Logger log = LoggerFactory.getLogger(JwtUtil.class);
    private static final String TUR = "typ";
    private static final String YENILEME = "refresh";

    private final SecretKey key;
    private final long expirationMs;
    private final long refreshExpirationMs;

    public JwtUtil(
            @Value("${luminalis.jwt.secret}") String secret,
            @Value("${luminalis.jwt.expiration-ms}") long expirationMs,
            @Value("${luminalis.jwt.refresh-expiration-ms}") long refreshExpirationMs
    ) {
        if (secret == null || secret.isBlank()) {
            log.warn("JWT_SECRET tanımlı değil: geçici anahtar üretildi, sunucu yeniden başlayınca oturumlar kapanır.");
            this.key = Jwts.SIG.HS256.key().build();
        } else {
            this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }
        this.expirationMs = expirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public String createAccessToken(String email, String role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        return Jwts.builder()
                .subject(email)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    /** Yalnızca /api/auth/refresh ucunda kullanılabilen, uzun ömürlü yenileme anahtarı. */
    public String createRefreshToken(String email) {
        Date now = new Date();
        return Jwts.builder()
                .subject(email)
                .claim(TUR, YENILEME)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + refreshExpirationMs))
                .signWith(key)
                .compact();
    }

    /** Erişim anahtarındaki e-postayı döndürür; yenileme anahtarı kabul edilmez. */
    public String extractEmail(String token) {
        Claims claims = parse(token);
        if (YENILEME.equals(claims.get(TUR))) throw new JwtException("Yenileme anahtarı erişim için kullanılamaz.");
        return claims.getSubject();
    }

    public String extractRefreshEmail(String token) {
        Claims claims = parse(token);
        if (!YENILEME.equals(claims.get(TUR))) throw new JwtException("Geçersiz yenileme anahtarı.");
        return claims.getSubject();
    }

    /** Anahtarın verildiği an. */
    public Date extractIssuedAt(String token) {
        return parse(token).getIssuedAt();
    }

    private Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
