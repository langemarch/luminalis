package com.luminalis.service;

import com.luminalis.entity.Kullanici;
import com.luminalis.entity.SifreKodu;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.repository.SifreKoduRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;

/** Şifre değiştirme ve "Şifremi unuttum" işlemleri. */
@Service
public class SifreServis {

    private static final Logger log = LoggerFactory.getLogger(SifreServis.class);
    private static final int KOD_DAKIKA = 15;
    private static final int DENEME_SINIRI = 5;
    private static final int GUNLUK_KOD_SINIRI = 5;
    private static final String KOD_HATALI = "Kod hatalı veya süresi dolmuş.";

    private final KullaniciRepository kullaniciRepository;
    private final SifreKoduRepository kodRepository;
    private final KullaniciServis kullaniciServis;
    private final EpostaServis epostaServis;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom rastgele = new SecureRandom();

    public SifreServis(
            KullaniciRepository kullaniciRepository,
            SifreKoduRepository kodRepository,
            KullaniciServis kullaniciServis,
            EpostaServis epostaServis,
            PasswordEncoder passwordEncoder
    ) {
        this.kullaniciRepository = kullaniciRepository;
        this.kodRepository = kodRepository;
        this.kullaniciServis = kullaniciServis;
        this.epostaServis = epostaServis;
        this.passwordEncoder = passwordEncoder;
    }

    public boolean sifirlamaAcik() {
        return epostaServis.acik();
    }

    /** Giriş yapmış kullanıcının şifresini değiştirir. Eski şifre doğru olmalı. */
    public Kullanici degistir(String email, String eskiSifre, String yeniSifre) {
        Kullanici k = kullaniciServis.findByEmail(email);
        if (!k.sifresiVar()) {
            throw new IllegalArgumentException("Bu hesaba Google ile giriliyor, henüz şifresi yok.");
        }
        if (!passwordEncoder.matches(eskiSifre, k.getSifre())) {
            throw new IllegalArgumentException("Şu anki şifren hatalı.");
        }
        if (eskiSifre.equals(yeniSifre)) {
            throw new IllegalArgumentException("Yeni şifre eskisiyle aynı olamaz.");
        }
        return kullaniciServis.sifreYaz(k, yeniSifre);
    }

    /**
     * Kodu üretip e-postayla gönderir. Arka planda çalışır ve hiçbir şey döndürmez;
     * böylece bir adresin kayıtlı olup olmadığı dışarıdan anlaşılmaz.
     */
    public void kodGonder(String email) {
        String adres = email.toLowerCase(Locale.ROOT).strip();
        Thread.startVirtualThread(() -> {
            try {
                kullaniciRepository.findByEmail(adres).ifPresent(this::kodUretVeGonder);
            } catch (Exception e) {
                log.error("Şifre kodu gönderilemedi: {}", e.getMessage());
            }
        });
    }

    private void kodUretVeGonder(Kullanici k) {
        LocalDateTime simdi = LocalDateTime.now();
        boolean cokYeni = kodRepository.countByKullaniciAndOlusturmaZamaniAfter(k, simdi.minusMinutes(1)) > 0;
        boolean cokFazla = kodRepository.countByKullaniciAndOlusturmaZamaniAfter(k, simdi.minusDays(1)) >= GUNLUK_KOD_SINIRI;
        if (cokYeni || cokFazla) return;

        String kod = String.format("%06d", rastgele.nextInt(1_000_000));
        SifreKodu kayit = new SifreKodu();
        kayit.setKullanici(k);
        kayit.setKodOzeti(passwordEncoder.encode(kod));
        kayit.setOlusturmaZamani(simdi);
        kayit.setSonKullanma(simdi.plusMinutes(KOD_DAKIKA));
        kodRepository.save(kayit);

        epostaServis.gonder(k.getEmail(), "Luminalis şifre kodun", """
                Merhaba,

                Luminalis şifreni yenilemek için kodun: %s

                Kod %d dakika geçerli. Bunu sen istemediysen bu e-postayı dikkate alma, şifren değişmez.
                Kodu kimseyle paylaşma.

                Luminalis
                """.formatted(kod, KOD_DAKIKA));
    }

    /** E-postayla gelen kodu kontrol edip yeni şifreyi yazar. */
    public void sifirla(String email, String kod, String yeniSifre) {
        KullaniciServis.sifreKontrol(yeniSifre);
        Kullanici k = kullaniciRepository.findByEmail(email.toLowerCase(Locale.ROOT).strip()).orElse(null);
        SifreKodu kayit = k == null ? null : kodRepository.findFirstByKullaniciOrderByIdDesc(k).orElse(null);
        if (kayit == null || kayit.isKullanildi() || kayit.getSonKullanma().isBefore(LocalDateTime.now())
                || kodRepository.denemeHakkiKullan(kayit.getId(), DENEME_SINIRI) == 0
                || !passwordEncoder.matches(kod.strip(), kayit.getKodOzeti())
                || kodRepository.kullanildiYap(kayit.getId()) == 0) {
            throw new IllegalArgumentException(KOD_HATALI);
        }
        k.setEpostaDogrulandi(true); // kod bu adrese gitti, adres gerçekten kullanıcının
        kullaniciServis.sifreYaz(k, yeniSifre);
    }
}
