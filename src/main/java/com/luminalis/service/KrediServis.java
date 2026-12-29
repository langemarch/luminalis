package com.luminalis.service;

import com.luminalis.entity.Kullanici;
import com.luminalis.repository.KullaniciRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Kredi / Jeton Yönetim Servisi.
 * - Yeni üye 10 ücretsiz kredi ile başlar.
 * - Plus üyeler ve Adminler sınırsız AI kullanım hakkına sahiptir.
 * - Standart üyeler her gün ücretsiz günlük bonus (+3 kredi) alabilir.
 */
@Service
public class KrediServis {

    private final KullaniciRepository kullaniciRepository;

    public KrediServis(KullaniciRepository kullaniciRepository) {
        this.kullaniciRepository = kullaniciRepository;
    }

    public boolean sinirsizMi(Kullanici k) {
        return k != null && (Boolean.TRUE.equals(k.getPremium()) || "ADMIN".equalsIgnoreCase(k.getRol()));
    }

    public boolean gunlukBonusAlinabilirMi(Kullanici k) {
        if (k == null) return false;
        String bugun = LocalDate.now().toString();
        return !bugun.equals(k.getSonGunlukKrediTarihi());
    }

    public Kullanici gunlukBonusVer(Kullanici k) {
        String bugun = LocalDate.now().toString();
        if (!bugun.equals(k.getSonGunlukKrediTarihi())) {
            k.setKrediBakiyesi(k.getKrediBakiyesi() + 3);
            k.setSonGunlukKrediTarihi(bugun);
            return kullaniciRepository.save(k);
        }
        return k;
    }

    /**
     * AI işlemi öncesinde kullanıcıdan kredi düşer.
     * Plus/Admin kullanıcılar için bakiye düşmez, her zaman true döner.
     */
    public boolean krediHarca(Kullanici k, int miktar) {
        if (k == null) return true; // Misafir deneme erişimi Rate Limit ile korunur
        if (sinirsizMi(k)) return true;
        int mevcut = k.getKrediBakiyesi();
        if (mevcut < miktar) {
            return false;
        }
        k.setKrediBakiyesi(mevcut - miktar);
        kullaniciRepository.save(k);
        return true;
    }

    public Kullanici krediEkle(Kullanici k, int miktar) {
        k.setKrediBakiyesi(Math.max(0, k.getKrediBakiyesi() + miktar));
        return kullaniciRepository.save(k);
    }
}
