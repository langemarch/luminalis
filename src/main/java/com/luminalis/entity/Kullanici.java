package com.luminalis.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "kullanici")
public class Kullanici {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String email;

    @JsonIgnore
    @Column(nullable = false)
    private String sifre;

    private String adSoyad = "";
    private String rol = "USER";

    @Column(columnDefinition = "TEXT")
    private String dogumBilgisiJson = "{}";

    private Boolean premium = false;
    private Integer krediBakiyesi = 10;
    private String sonGunlukKrediTarihi = "";
    private LocalDateTime olusturmaZamani = LocalDateTime.now();

    /** Google ile giriş yapanlarda Google'ın verdiği değişmeyen kullanıcı numarası. */
    @JsonIgnore
    @Column(unique = true)
    private String googleId;

    /** Yalnızca Google ile açılan hesapta false olur; eski kayıtlarda boş (null) ise şifre vardır. */
    private Boolean sifreVar = true;
    private Boolean epostaDogrulandi = false;

    /** Bu saniyeden önce verilmiş oturum anahtarları geçersizdir (şifre değişince güncellenir). */
    private Long oturumBaslangici;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getSifre() { return sifre; }
    public void setSifre(String sifre) { this.sifre = sifre; }
    public String getAdSoyad() { return adSoyad; }
    public void setAdSoyad(String adSoyad) { this.adSoyad = adSoyad; }
    public String getRol() { return rol; }
    public void setRol(String rol) { this.rol = rol; }
    public String getDogumBilgisiJson() { return dogumBilgisiJson; }
    public void setDogumBilgisiJson(String dogumBilgisiJson) { this.dogumBilgisiJson = dogumBilgisiJson; }
    public Boolean getPremium() { return premium; }
    public void setPremium(Boolean premium) { this.premium = premium; }
    public Integer getKrediBakiyesi() { return krediBakiyesi != null ? krediBakiyesi : 10; }
    public void setKrediBakiyesi(Integer krediBakiyesi) { this.krediBakiyesi = krediBakiyesi; }
    public String getSonGunlukKrediTarihi() { return sonGunlukKrediTarihi != null ? sonGunlukKrediTarihi : ""; }
    public void setSonGunlukKrediTarihi(String sonGunlukKrediTarihi) { this.sonGunlukKrediTarihi = sonGunlukKrediTarihi; }
    public String getGoogleId() { return googleId; }
    public void setGoogleId(String googleId) { this.googleId = googleId; }
    public boolean sifresiVar() { return !Boolean.FALSE.equals(sifreVar); }
    public void setSifreVar(Boolean sifreVar) { this.sifreVar = sifreVar; }
    public boolean epostasiDogrulandi() { return Boolean.TRUE.equals(epostaDogrulandi); }
    public void setEpostaDogrulandi(Boolean epostaDogrulandi) { this.epostaDogrulandi = epostaDogrulandi; }
    public Long getOturumBaslangici() { return oturumBaslangici; }
    public void setOturumBaslangici(Long oturumBaslangici) { this.oturumBaslangici = oturumBaslangici; }
    public LocalDateTime getOlusturmaZamani() { return olusturmaZamani; }
    public void setOlusturmaZamani(LocalDateTime olusturmaZamani) { this.olusturmaZamani = olusturmaZamani; }
}
