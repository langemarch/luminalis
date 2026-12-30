package com.luminalis.repository;

import com.luminalis.entity.Kullanici;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface KullaniciRepository extends JpaRepository<Kullanici, Long> {
    Optional<Kullanici> findByEmail(String email);
    Optional<Kullanici> findByGoogleId(String googleId);
    boolean existsByEmail(String email);
}
