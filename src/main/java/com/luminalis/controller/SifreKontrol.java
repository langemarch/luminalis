package com.luminalis.controller;

import com.luminalis.service.SifreServis;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Sitedeki "Şifremi unuttum" sayfaları. */
@Controller
public class SifreKontrol {

    private final SifreServis sifreServis;

    public SifreKontrol(SifreServis sifreServis) {
        this.sifreServis = sifreServis;
    }

    @GetMapping("/sifremi-unuttum")
    public String form() {
        return sifreServis.sifirlamaAcik() ? "sifremi-unuttum" : "redirect:/login";
    }

    @PostMapping("/sifremi-unuttum")
    public String kodIste(@RequestParam String email, Model model) {
        if (!sifreServis.sifirlamaAcik()) return "redirect:/login";
        sifreServis.kodGonder(email);
        model.addAttribute("email", email.strip());
        return "sifre-sifirla";
    }

    @GetMapping("/sifre-sifirla")
    public String kodFormu() {
        return "redirect:/sifremi-unuttum";
    }

    @PostMapping("/sifre-sifirla")
    public String sifirla(@RequestParam String email, @RequestParam String kod, @RequestParam String sifre, Model model) {
        try {
            sifreServis.sifirla(email, kod, sifre);
            return "redirect:/login?sifre=ok";
        } catch (IllegalArgumentException e) {
            model.addAttribute("email", email);
            model.addAttribute("hata", e.getMessage());
            return "sifre-sifirla";
        }
    }
}
