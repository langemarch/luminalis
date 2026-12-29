package com.luminalis.controller;

import com.luminalis.entity.AiIcerikRaporu;
import com.luminalis.entity.Kullanici;
import com.luminalis.entity.OdemeIslemi;
import com.luminalis.repository.AiIcerikRaporuRepository;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.KullaniciServis;
import com.luminalis.service.OdemeServis;
import com.luminalis.service.YapayZekaServis;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final KullaniciRepository kullaniciRepository;
    private final KullaniciServis kullaniciServis;
    private final AiIcerikRaporuRepository reportRepository;
    private final AstrologyController astrologyController;
    private final YapayZekaServis yapayZekaServis;
    private final OdemeServis odemeServis;

    public AdminController(
            KullaniciRepository kullaniciRepository,
            KullaniciServis kullaniciServis,
            AiIcerikRaporuRepository reportRepository,
            AstrologyController astrologyController,
            YapayZekaServis yapayZekaServis,
            OdemeServis odemeServis
    ) {
        this.kullaniciRepository = kullaniciRepository;
        this.kullaniciServis = kullaniciServis;
        this.reportRepository = reportRepository;
        this.astrologyController = astrologyController;
        this.yapayZekaServis = yapayZekaServis;
        this.odemeServis = odemeServis;
    }

    @GetMapping
    public String dashboard(Model model, @RequestParam(required = false) String msg) {
        List<Kullanici> users = kullaniciRepository.findAll();
        users.sort(Comparator.comparing(Kullanici::getId).reversed());
        List<AiIcerikRaporu> reports = reportRepository.findAll();
        reports.sort(Comparator.comparing(AiIcerikRaporu::getId).reversed());

        long premiumCount = users.stream().filter(u -> Boolean.TRUE.equals(u.getPremium())).count();

        List<OdemeIslemi> payments = odemeServis.tumOdemeler();
        long successfulPayments = payments.stream().filter(p -> "BASARILI".equals(p.getDurum())).count();

        model.addAttribute("users", users);
        model.addAttribute("reports", reports);
        model.addAttribute("payments", payments);
        model.addAttribute("successfulPayments", successfulPayments);
        model.addAttribute("iyzicoActive", odemeServis.iyzicoYapilandirildiMi());
        model.addAttribute("totalUsers", users.size());
        model.addAttribute("premiumUsers", premiumCount);
        model.addAttribute("totalReports", reports.size());
        model.addAttribute("cacheSize", astrologyController.getCacheSize());
        model.addAttribute("geminiActive", yapayZekaServis.isGeminiActive());
        model.addAttribute("geminiModel", yapayZekaServis.getPrimaryModel());
        model.addAttribute("msg", msg);
        return "admin";
    }

    private String redir(String msg) {
        return "redirect:/admin?msg=" + URLEncoder.encode(msg, StandardCharsets.UTF_8);
    }

    @PostMapping("/users/{id}/toggle-premium")
    public String togglePremium(@PathVariable Long id) {
        kullaniciRepository.findById(id).ifPresent(u -> {
            u.setPremium(!Boolean.TRUE.equals(u.getPremium()));
            kullaniciRepository.save(u);
        });
        return redir("Premium durumu güncellendi.");
    }

    @PostMapping("/users/{id}/add-credits")
    public String addCredits(@PathVariable Long id, @RequestParam(defaultValue = "10") int amount) {
        kullaniciRepository.findById(id).ifPresent(u -> {
            u.setKrediBakiyesi(u.getKrediBakiyesi() + amount);
            kullaniciRepository.save(u);
        });
        return redir("Kullanıcıya +" + amount + " kredi eklendi.");
    }

    @PostMapping("/users/{id}/delete")
    public String deleteUser(@PathVariable Long id) {
        kullaniciRepository.findById(id).ifPresent(u -> {
            if (!"ADMIN".equalsIgnoreCase(u.getRol())) {
                kullaniciServis.hesabiTamamenSil(u);
            }
        });
        return redir("Kullanıcı silindi.");
    }

    @PostMapping("/cache/clear")
    public String clearCache() {
        astrologyController.clearHoroscopeCache();
        return redir("Burç önbelleği temizlendi.");
    }
}
