package com.luminalis.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * iyzico Checkout Form ödeme işlemlerini saklayan JPA varlığı.
 * Her ödeme başlatıldığında BEKLIYOR durumunda oluşturulur; iyzico callback doğrulaması
 * sonrası BASARILI veya BASARISIZ olarak güncellenir.
 */
@Entity
@Table(name = "odeme_islemi")
public class OdemeIslemi {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "kullanici_id", nullable = false)
    private Kullanici kullanici;

    @Column(nullable = false)
    private String paketKodu; // KREDI_15, KREDI_50, KREDI_120, PLUS_AYLIK, PLUS_YILLIK, ARSIV_SEPET

    @Column(nullable = false)
    private String paketAdi;

    private Integer adet = 1;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal birimFiyat = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal toplamTutar = BigDecimal.ZERO;

    private Integer eklenenKredi = 0;

    private Boolean premiumAktif = false;

    @Column(unique = true)
    private String iyzicoConversationId;

    @Column(unique = true, length = 512)
    private String iyzicoToken;

    private String iyzicoPaymentId;

    @Column(nullable = false)
    private String durum = "BEKLIYOR"; // BEKLIYOR, BASARILI, BASARISIZ

    @Column(length = 500)
    private String hataMesaji;

    private LocalDateTime olusturmaZamani = LocalDateTime.now();

    private LocalDateTime tamamlanmaZamani;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Kullanici getKullanici() { return kullanici; }
    public void setKullanici(Kullanici kullanici) { this.kullanici = kullanici; }

    public String getPaketKodu() { return paketKodu; }
    public void setPaketKodu(String paketKodu) { this.paketKodu = paketKodu; }

    public String getPaketAdi() { return paketAdi; }
    public void setPaketAdi(String paketAdi) { this.paketAdi = paketAdi; }

    public Integer getAdet() { return adet; }
    public void setAdet(Integer adet) { this.adet = adet; }

    public BigDecimal getBirimFiyat() { return birimFiyat; }
    public void setBirimFiyat(BigDecimal birimFiyat) { this.birimFiyat = birimFiyat; }

    public BigDecimal getToplamTutar() { return toplamTutar; }
    public void setToplamTutar(BigDecimal toplamTutar) { this.toplamTutar = toplamTutar; }

    public Integer getEklenenKredi() { return eklenenKredi; }
    public void setEklenenKredi(Integer eklenenKredi) { this.eklenenKredi = eklenenKredi; }

    public Boolean getPremiumAktif() { return premiumAktif; }
    public void setPremiumAktif(Boolean premiumAktif) { this.premiumAktif = premiumAktif; }

    public String getIyzicoConversationId() { return iyzicoConversationId; }
    public void setIyzicoConversationId(String iyzicoConversationId) { this.iyzicoConversationId = iyzicoConversationId; }

    public String getIyzicoToken() { return iyzicoToken; }
    public void setIyzicoToken(String iyzicoToken) { this.iyzicoToken = iyzicoToken; }

    public String getIyzicoPaymentId() { return iyzicoPaymentId; }
    public void setIyzicoPaymentId(String iyzicoPaymentId) { this.iyzicoPaymentId = iyzicoPaymentId; }

    public String getDurum() { return durum; }
    public void setDurum(String durum) { this.durum = durum; }

    public String getHataMesaji() { return hataMesaji; }
    public void setHataMesaji(String hataMesaji) { this.hataMesaji = hataMesaji; }

    public LocalDateTime getOlusturmaZamani() { return olusturmaZamani; }
    public void setOlusturmaZamani(LocalDateTime olusturmaZamani) { this.olusturmaZamani = olusturmaZamani; }

    public LocalDateTime getTamamlanmaZamani() { return tamamlanmaZamani; }
    public void setTamamlanmaZamani(LocalDateTime tamamlanmaZamani) { this.tamamlanmaZamani = tamamlanmaZamani; }
}
