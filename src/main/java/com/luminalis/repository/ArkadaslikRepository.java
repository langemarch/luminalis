package com.luminalis.repository;

import com.luminalis.entity.Arkadaslik;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ArkadaslikRepository extends JpaRepository<Arkadaslik, Long> {

    /** Kullanıcının gönderdiği veya aldığı, verilen durumdaki kayıtlar. */
    @Query("""
            select a from Arkadaslik a join fetch a.gonderen g join fetch a.alici l
            where a.durum = :durum and (g.id = :kullaniciId or l.id = :kullaniciId)
            order by a.olusturmaZamani desc, a.id desc
            """)
    List<Arkadaslik> kullanicininKayitlari(@Param("kullaniciId") Long kullaniciId, @Param("durum") String durum);

    /** İki kişi arasındaki kayıtlar, isteği kimin gönderdiğinden bağımsız. */
    @Query("""
            select a from Arkadaslik a join fetch a.gonderen g join fetch a.alici l
            where (g.id = :birinci and l.id = :ikinci) or (g.id = :ikinci and l.id = :birinci)
            """)
    List<Arkadaslik> aralarindakiKayitlar(@Param("birinci") Long birinci, @Param("ikinci") Long ikinci);

    Optional<Arkadaslik> findByIdAndAliciIdAndDurum(Long id, Long aliciId, String durum);

    Optional<Arkadaslik> findByIdAndGonderenIdAndDurum(Long id, Long gonderenId, String durum);

    @Modifying
    @Query("delete from Arkadaslik a where a.gonderen.id = :kullaniciId or a.alici.id = :kullaniciId")
    void kullanicininTumunuSil(@Param("kullaniciId") Long kullaniciId);
}
