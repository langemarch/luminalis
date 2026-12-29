package com.luminalis.controller;

import com.luminalis.entity.Kullanici;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.KullaniciServis;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@Controller
public class SitePagesController {

    private final KullaniciRepository kullaniciRepository;
    private final KullaniciServis kullaniciServis;
    private final PasswordEncoder passwordEncoder;

    public SitePagesController(
            KullaniciRepository kullaniciRepository,
            KullaniciServis kullaniciServis,
            PasswordEncoder passwordEncoder
    ) {
        this.kullaniciRepository = kullaniciRepository;
        this.kullaniciServis = kullaniciServis;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/danisman")
    public String aiDanisman(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "danisman";
    }

    @GetMapping("/kesfet")
    public String kesfet(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "kesfet";
    }

    @GetMapping("/kozmik-takvim")
    public String kozmikTakvim(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "kozmik-takvim";
    }

    @GetMapping("/gunes-donusu")
    public String gunesDonusu(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "gunes-donusu";
    }

    @GetMapping("/yasam-donguleri")
    public String yasamDonguleri(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "yasam-donguleri";
    }

    @GetMapping("/enerji-profili")
    public String enerjiProfili(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "enerji-profili";
    }

    @GetMapping("/numeroloji")
    public String numeroloji(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "numeroloji";
    }

    @GetMapping("/ritueller")
    public String ritueller(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "ritueller";
    }

    @GetMapping("/melek-sayilari")
    public String melekSayilari(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "melek-sayilari";
    }

    @GetMapping("/sozluk")
    public String sozluk(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "sozluk";
    }

    @GetMapping("/profil")
    public String profil(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "profil";
    }

    @GetMapping("/gecmis")
    public String gecmis(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "gecmis";
    }

    @GetMapping({"/privacy", "/privacy-policy"})
    public String privacy(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "privacy";
    }

    @GetMapping({"/terms", "/terms-of-service"})
    public String terms(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "terms";
    }

    @GetMapping("/delete-account")
    public String deleteAccountPage(Model model, Principal principal) {
        addUserAttrs(model, principal);
        return "delete-account";
    }

    @PostMapping("/delete-account")
    public String deleteAccountSubmit(
            @RequestParam String email,
            @RequestParam String password,
            Model model,
            Principal principal
    ) {
        addUserAttrs(model, principal);
        String cleanEmail = email.toLowerCase().trim();
        Kullanici k = kullaniciRepository.findByEmail(cleanEmail).orElse(null);
        if (k == null || !passwordEncoder.matches(password, k.getSifre())) {
            model.addAttribute("msgErr", "E-posta adresi veya şifre hatalı.");
            return "delete-account";
        }
        if ("ADMIN".equalsIgnoreCase(k.getRol())) {
            model.addAttribute("msgErr", "Yönetici hesabı bu formdan silinemez.");
            return "delete-account";
        }
        kullaniciServis.hesabiTamamenSil(k);
        model.addAttribute("msgOk", "Hesabınız ve tüm kişisel verileriniz kalıcı olarak silindi.");
        return "delete-account";
    }

    private void addUserAttrs(Model model, Principal principal) {
        if (principal != null) {
            model.addAttribute("kullaniciEmail", principal.getName());
            kullaniciRepository.findByEmail(principal.getName()).ifPresent(u -> {
                model.addAttribute("kullaniciAd", u.getAdSoyad());
                model.addAttribute("kullaniciRol", u.getRol());
            });
        }
    }
}
