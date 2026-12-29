package com.luminalis.repository;

import com.luminalis.entity.Kullanici;
import com.luminalis.entity.SohbetMesaji;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SohbetMesajiRepository extends JpaRepository<SohbetMesaji, Long> {
    List<SohbetMesaji> findByKullaniciOrderByCreatedAtAscIdAsc(Kullanici kullanici);
    List<SohbetMesaji> findByKullaniciAndSessionIdOrderByCreatedAtAscIdAsc(Kullanici kullanici, String sessionId);
    void deleteByKullanici(Kullanici kullanici);
}
