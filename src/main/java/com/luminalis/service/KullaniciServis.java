package com.luminalis.service;

import com.luminalis.entity.AnalizRaporu;
import com.luminalis.entity.Kullanici;
import com.luminalis.repository.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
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
    private final SifreKoduRepository sifreKoduRepository;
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
            SifreKoduRepository sifreKoduRepository,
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
        this.sifreKoduRepository = sifreKoduRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public static String temizMetin(String raw) {
        if (raw == null) return "";
        return raw.replace("<", "").replace(">", "").strip();
    }

    public static void sifreKontrol(String hamSifre) {
        if (hamSifre == null || hamSifre.length() < 6) {
            throw new IllegalArgumentException("Şifre en az 6 karakter olmalı.");
        }
        if (hamSifre.getBytes(StandardCharsets.UTF_8).length > 72) { // BCrypt sınırı
            throw new IllegalArgumentException("Şifre çok uzun.");
        }
    }

    /** Yeni şifreyi yazar ve daha önce açılmış mobil oturumları geçersiz kılar. */
    public Kullanici sifreYaz(Kullanici k, String yeniSifre) {
        sifreKontrol(yeniSifre);
        k.setSifre(passwordEncoder.encode(yeniSifre));
        k.setSifreVar(true);
        k.setOturumBaslangici(Instant.now().getEpochSecond());
        return kullaniciRepository.save(k);
    }

    /**
     * Google'ın doğruladığı kişiyi bulur, yoksa hesap açar.
     * Aynı e-postayla şifreli bir hesap varsa ona bağlanır. O e-posta daha önce hiç doğrulanmadıysa
     * hesabı başkası açmış olabilir; bu yüzden eski şifre ve eski oturumlar kapatılır.
     */
    @Transactional
    public GoogleGirisi googleIleGiris(String googleId, String email, String adSoyad) {
        Kullanici k = kullaniciRepository.findByGoogleId(googleId).orElse(null);
        if (k != null) return new GoogleGirisi(k, false);

        String normEmail = email.toLowerCase(Locale.ROOT).strip();
        k = kullaniciRepository.findByEmail(normEmail).orElse(null);
        boolean eskiSifreKapandi = false;
        if (k == null) {
            k = new Kullanici();
            k.setEmail(normEmail);
            k.setAdSoyad(temizMetin(adSoyad));
            k.setRol("USER");
            k.setSifreVar(false);
            k.setSifre(passwordEncoder.encode(UUID.randomUUID().toString()));
        } else if ("ADMIN".equalsIgnoreCase(k.getRol())) {
            throw new IllegalArgumentException("Yönetici hesabına şifreyle girilir.");
        } else if (k.getGoogleId() != null) {
            throw new IllegalArgumentException("Bu e-posta başka bir Google hesabına bağlı.");
        } else if (!k.epostasiDogrulandi()) {
            k.setSifre(passwordEncoder.encode(UUID.randomUUID().toString()));
            k.setSifreVar(false);
            k.setOturumBaslangici(Instant.now().getEpochSecond());
            eskiSifreKapandi = true;
        }
        k.setGoogleId(googleId);
        k.setEpostaDogrulandi(true);
        return new GoogleGirisi(kullaniciRepository.save(k), eskiSifreKapandi);
    }

    public record GoogleGirisi(Kullanici kullanici, boolean eskiSifreKapandi) {}

    @Transactional
    public Kullanici kaydet(String email, String adSoyad, String hamSifre) {
        String normEmail = email.toLowerCase(Locale.ROOT).strip();
        if (normEmail.length() > 254 || !EPOSTA.matcher(normEmail).matches()) {
            throw new IllegalArgumentException("Geçerli bir e-posta adresi girin.");
        }
        sifreKontrol(hamSifre);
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
        sifreKoduRepository.deleteByKullanici(k);
        icerikRaporuRepository.deleteByReporterEmail(k.getEmail());

        kullaniciRepository.delete(k);
    }
}
