package com.luminalis.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** "Şifremi unuttum" için e-postayla gönderilen 6 haneli kod. Kodun kendisi değil, BCrypt özeti saklanır. */
@Entity
@Table(name = "sifre_kodu")
public class SifreKodu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kullanici_id", nullable = false)
    private Kullanici kullanici;

    @Column(nullable = false)
    private String kodOzeti;

    @Column(nullable = false)
    private LocalDateTime olusturmaZamani;

    @Column(nullable = false)
    private LocalDateTime sonKullanma;

    @Column(nullable = false)
    private int deneme = 0;

    @Column(nullable = false)
    private boolean kullanildi = false;

    public Long getId() { return id; }
    public Kullanici getKullanici() { return kullanici; }
    public void setKullanici(Kullanici kullanici) { this.kullanici = kullanici; }
    public String getKodOzeti() { return kodOzeti; }
    public void setKodOzeti(String kodOzeti) { this.kodOzeti = kodOzeti; }
    public LocalDateTime getOlusturmaZamani() { return olusturmaZamani; }
    public void setOlusturmaZamani(LocalDateTime olusturmaZamani) { this.olusturmaZamani = olusturmaZamani; }
    public LocalDateTime getSonKullanma() { return sonKullanma; }
    public void setSonKullanma(LocalDateTime sonKullanma) { this.sonKullanma = sonKullanma; }
    public int getDeneme() { return deneme; }
    public boolean isKullanildi() { return kullanildi; }
}
