package com.luminalis.controller;

import com.luminalis.service.GoogleServis;
import com.luminalis.service.KullaniciDetayServis;
import com.luminalis.service.KullaniciServis;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.Serializable;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Site ve mobil uygulama için "Google ile giriş yap". */
@Controller
public class GoogleGirisKontrol {

    private static final Logger log = LoggerFactory.getLogger(GoogleGirisKontrol.class);
    private static final String BEKLEYEN = "googleGirisi";

    /** donus boşsa giriş siteden başlatılmıştır. */
    private record Bekleyen(String durum, String nonce, String donus, String meydanOkuma) implements Serializable {}

    private final GoogleServis googleServis;
    private final KullaniciServis kullaniciServis;
    private final KullaniciDetayServis detayServis;

    public GoogleGirisKontrol(GoogleServis googleServis, KullaniciServis kullaniciServis, KullaniciDetayServis detayServis) {
        this.googleServis = googleServis;
        this.kullaniciServis = kullaniciServis;
        this.detayServis = detayServis;
    }

    /** 1. adım: kullanıcıyı Google'ın giriş sayfasına gönderir. */
    @GetMapping("/giris/google")
    public String basla(
            @RequestParam(required = false) String donus,
            @RequestParam(required = false) String ozet,
            HttpSession oturum
    ) {
        if (!googleServis.acik()) return "redirect:/login";
        if (donus != null && (!googleServis.donusIzinli(donus) || ozet == null || !ozet.matches("[0-9a-f]{64}"))) {
            return "redirect:/login?google=hata";
        }
        Bekleyen b = new Bekleyen(googleServis.rastgeleAnahtar(), googleServis.rastgeleAnahtar(), donus, ozet);
        oturum.setAttribute(BEKLEYEN, b);
        return "redirect:" + googleServis.googleAdresi(b.durum(), b.nonce());
    }

    /** 2. adım: Google kullanıcıyı buraya geri gönderir. */
    @GetMapping("/giris/google/donus")
    public String don(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            HttpServletRequest istek,
            HttpServletResponse cevap
    ) {
        HttpSession oturum = istek.getSession(false);
        Bekleyen b = oturum == null ? null : (Bekleyen) oturum.getAttribute(BEKLEYEN);
        if (b == null || !b.durum().equals(state)) return "redirect:/login?google=hata";
        oturum.removeAttribute(BEKLEYEN);
        if (code == null) return hata(b, "Google girişi iptal edildi.");

        try {
            GoogleServis.GoogleProfil profil = googleServis.kimlikAl(code, b.nonce());
            KullaniciServis.GoogleGirisi giris =
                    kullaniciServis.googleIleGiris(profil.googleId(), profil.email(), profil.ad());
            String email = giris.kullanici().getEmail();
            if (b.donus() != null) {
                return "redirect:" + b.donus() + "?bilet="
                        + googleServis.biletVer(email, b.meydanOkuma(), giris.eskiSifreKapandi());
            }
            siteOturumuAc(email, istek, cevap);
            return "redirect:/";
        } catch (IllegalArgumentException e) {
            return hata(b, e.getMessage());
        } catch (Exception e) {
            log.warn("Google girişi başarısız: {}", e.getMessage());
            return hata(b, "Google girişi tamamlanamadı. Tekrar dene.");
        }
    }

    private String hata(Bekleyen b, String mesaj) {
        String m = URLEncoder.encode(mesaj, StandardCharsets.UTF_8).replace("+", "%20");
        return "redirect:" + (b.donus() != null ? b.donus() + "?hata=" + m : "/login?google=hata");
    }

    private void siteOturumuAc(String email, HttpServletRequest istek, HttpServletResponse cevap) {
        UserDetails u = detayServis.loadUserByUsername(email);
        istek.changeSessionId();
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, u.getAuthorities()));
        SecurityContextHolder.setContext(c);
        new HttpSessionSecurityContextRepository().saveContext(c, istek, cevap);
    }
}
