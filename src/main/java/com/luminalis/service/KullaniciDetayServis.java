package com.luminalis.service;

import com.luminalis.entity.Kullanici;
import com.luminalis.repository.KullaniciRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.Locale;

@Service
public class KullaniciDetayServis implements UserDetailsService {

    private final KullaniciRepository kullaniciRepository;

    public KullaniciDetayServis(KullaniciRepository kullaniciRepository) {
        this.kullaniciRepository = kullaniciRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        Kullanici k = kullaniciRepository.findByEmail(email.toLowerCase(Locale.ROOT).strip())
                .orElseThrow(() -> new UsernameNotFoundException("Kullanıcı bulunamadı: " + email));
        String rol = (k.getRol() != null && !k.getRol().isBlank()) ? k.getRol() : "USER";
        return User.withUsername(k.getEmail())
                .password(k.getSifre())
                .roles(rol)
                .build();
    }

    /** Oturum anahtarı, şifre son değiştiğinden beri mi verilmiş? */
    public boolean oturumGecerli(String email, Date verilis) {
        return kullaniciRepository.findByEmail(email.toLowerCase(Locale.ROOT).strip())
                .map(k -> k.getOturumBaslangici() == null || verilis.toInstant().getEpochSecond() >= k.getOturumBaslangici())
                .orElse(false);
    }
}
