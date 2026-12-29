package com.luminalis.service;

import com.luminalis.entity.AnalizRaporu;
import com.luminalis.entity.Kullanici;
import com.luminalis.repository.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Kullanıcı kayıt, profil güncelleme ve güvenli tam hesap silme servisi.
 */
@Service
public class KullaniciServis {

    private static final Pattern EPOSTA = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s.]{2,}$");

    private final KullaniciRepository kullaniciRepository;
    private final GunlukRepository gunlukRepository;
    private final KayitliOkumaRepository okumaRepository;
    private final SohbetMesajiRepository sohbetRepository;
    private final KozmikArsivRepository arsivRepository;
    private final ArsivUrunuRepository arsivUrunuRepository;
    private final AnalizRaporuRepository raporRepository;
    private final RaporUrunuRepository raporUrunuRepository;
    private final OdemeIslemiRepository odemeIslemiRepository;
    private final ArkadaslikRepository arkadaslikRepository;
    private final AiIcerikRaporuRepository icerikRaporuRepository;
    private final PasswordEncoder passwordEncoder;

    public KullaniciServis(
            KullaniciRepository kullaniciRepository,
            GunlukRepository gunlukRepository,
            KayitliOkumaRepository okumaRepository,
            SohbetMesajiRepository sohbetRepository,
            KozmikArsivRepository arsivRepository,
            ArsivUrunuRepository arsivUrunuRepository,
            AnalizRaporuRepository raporRepository,
            RaporUrunuRepository raporUrunuRepository,
            OdemeIslemiRepository odemeIslemiRepository,
            ArkadaslikRepository arkadaslikRepository,
            AiIcerikRaporuRepository icerikRaporuRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.kullaniciRepository = kullaniciRepository;
        this.gunlukRepository = gunlukRepository;
        this.okumaRepository = okumaRepository;
        this.sohbetRepository = sohbetRepository;
        this.arsivRepository = arsivRepository;
        this.arsivUrunuRepository = arsivUrunuRepository;
        this.raporRepository = raporRepository;
        this.raporUrunuRepository = raporUrunuRepository;
        this.odemeIslemiRepository = odemeIslemiRepository;
        this.arkadaslikRepository = arkadaslikRepository;
        this.icerikRaporuRepository = icerikRaporuRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public static String temizMetin(String raw) {
        if (raw == null) return "";
        return raw.replace("<", "").replace(">", "").strip();
    }

    @Transactional
    public Kullanici kaydet(String email, String adSoyad, String hamSifre) {
        String normEmail = email.toLowerCase(Locale.ROOT).strip();
        if (normEmail.length() > 254 || !EPOSTA.matcher(normEmail).matches()) {
            throw new IllegalArgumentException("Geçerli bir e-posta adresi girin.");
        }
        if (hamSifre == null || hamSifre.length() < 6) {
            throw new IllegalArgumentException("Şifre en az 6 karakter olmalı.");
        }
        if (kullaniciRepository.existsByEmail(normEmail)) {
            throw new IllegalArgumentException("Bu e-posta adresi zaten kayıtlı.");
        }
        String encodedPw = passwordEncoder.encode(hamSifre);
        Kullanici k = new Kullanici();
        k.setEmail(normEmail);
        k.setAdSoyad(temizMetin(adSoyad));
        k.setSifre(encodedPw);
        k.setRol("USER");
        return kullaniciRepository.save(k);
    }

    public Kullanici findByEmail(String email) {
        return kullaniciRepository.findByEmail(email.toLowerCase(Locale.ROOT).strip())
                .orElseThrow(() -> new RuntimeException("Kullanıcı bulunamadı: " + email));
    }

    @Transactional
    public Kullanici updateBirthInfo(String email, String birthInfoJson) {
        Kullanici k = findByEmail(email);
        k.setDogumBilgisiJson(birthInfoJson);
        return kullaniciRepository.save(k);
    }

    /**
     * Google Play Veri Güvenliği / Hesap Silme politikasına uygun olarak
     * kullanıcının tüm ilişkili alt kayıtlarını (günlük, fal geçmişi, sohbet, arşiv, raporlar)
     * tek işlem (transaction) içinde silip ardından hesabı kalıcı olarak kaldırır.
     */
    @Transactional
    public void hesabiTamamenSil(Kullanici k) {
        if (k == null) return;
        gunlukRepository.deleteByKullanici(k);
        okumaRepository.deleteByKullanici(k);
        sohbetRepository.deleteByKullanici(k);

        arsivRepository.findByKullanici(k).ifPresent(arsiv -> {
            arsivUrunuRepository.deleteByArsiv(arsiv);
            arsivRepository.delete(arsiv);
        });

        List<AnalizRaporu> raporlar = raporRepository.findByKullaniciOrderByOlusturmaZamaniDesc(k);
        for (AnalizRaporu r : raporlar) {
            raporUrunuRepository.deleteByRapor(r);
        }
        raporRepository.deleteAll(raporlar);
        odemeIslemiRepository.deleteByKullanici(k);
        arkadaslikRepository.kullanicininTumunuSil(k.getId());
        icerikRaporuRepository.deleteByReporterEmail(k.getEmail());

        kullaniciRepository.delete(k);
    }
}
