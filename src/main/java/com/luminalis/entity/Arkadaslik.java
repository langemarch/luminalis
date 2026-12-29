package com.luminalis.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * İki kullanıcı arasındaki arkadaşlık isteği ve durumu.
 * İstek BEKLIYOR olarak açılır, alıcı yanıtlayınca KABUL veya RED olur.
 */
@Entity
@Table(name = "arkadaslik", uniqueConstraints = @UniqueConstraint(columnNames = {"gonderen_id", "alici_id"}))
public class Arkadaslik {

    public static final String BEKLIYOR = "BEKLIYOR";
    public static final String KABUL = "KABUL";
    public static final String RED = "RED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gonderen_id", nullable = false)
    private Kullanici gonderen;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alici_id", nullable = false)
    private Kullanici alici;

    @Column(nullable = false, length = 20)
    private String durum = BEKLIYOR;

    @Column(nullable = false)
    private LocalDateTime olusturmaZamani = LocalDateTime.now();

    protected Arkadaslik() {}

    public Arkadaslik(Kullanici gonderen, Kullanici alici) {
        this.gonderen = gonderen;
        this.alici = alici;
    }

    /** Arkadaşlıkta verilen kullanıcının karşısındaki kişi. */
    public Kullanici digeri(Kullanici ben) {
        return gonderen.getId().equals(ben.getId()) ? alici : gonderen;
    }

    public Long getId() { return id; }
    public Kullanici getGonderen() { return gonderen; }
    public Kullanici getAlici() { return alici; }
    public String getDurum() { return durum; }
    public void setDurum(String durum) { this.durum = durum; }
    public LocalDateTime getOlusturmaZamani() { return olusturmaZamani; }
}
