package com.luminalis.repository;

import com.luminalis.entity.Kullanici;
import com.luminalis.entity.SifreKodu;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

public interface SifreKoduRepository extends JpaRepository<SifreKodu, Long> {
    Optional<SifreKodu> findFirstByKullaniciOrderByIdDesc(Kullanici kullanici);
    long countByKullaniciAndOlusturmaZamaniAfter(Kullanici kullanici, LocalDateTime zaman);
    void deleteByKullanici(Kullanici kullanici);

    /** Deneme hakkını tek adımda düşürür; hak bittiyse 0 döner. Aynı anda gelen istekler sınırı aşamaz. */
    @Modifying
    @Transactional
    @Query("update SifreKodu s set s.deneme = s.deneme + 1 where s.id = :id and s.deneme < :sinir and s.kullanildi = false")
    int denemeHakkiKullan(@Param("id") Long id, @Param("sinir") int sinir);

    /** Kodu bir kereliğine kullanılmış sayar; daha önce kullanıldıysa 0 döner. */
    @Modifying
    @Transactional
    @Query("update SifreKodu s set s.kullanildi = true where s.id = :id and s.kullanildi = false")
    int kullanildiYap(@Param("id") Long id);
}
