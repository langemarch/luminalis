package com.luminalis.repository;

import com.luminalis.entity.Kullanici;
import com.luminalis.entity.OdemeIslemi;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OdemeIslemiRepository extends JpaRepository<OdemeIslemi, Long> {
    Optional<OdemeIslemi> findByIyzicoToken(String iyzicoToken);
    List<OdemeIslemi> findByKullaniciOrderByOlusturmaZamaniDesc(Kullanici kullanici);
    void deleteByKullanici(Kullanici kullanici);
}
