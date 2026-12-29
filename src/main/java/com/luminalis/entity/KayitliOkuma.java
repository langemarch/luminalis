package com.luminalis.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "kayitli_okuma")
public class KayitliOkuma {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "kullanici_id", nullable = false)
    private Kullanici kullanici;

    @Column(nullable = false)
    private String type; // natal, tarot, coffee, dream, synastry

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String summary = "";

    @Column(columnDefinition = "LONGTEXT")
    private String dataJson = "{}";

    private String subtitle = "";

    private Boolean favorite = false;

    private LocalDateTime createdAt = LocalDateTime.now();

    // Başlık sütunları 255 karakterdir; uzun kullanıcı metni kaydı engellemesin
    private static String kisalt(String s) {
        return s != null && s.length() > 255 ? s.substring(0, 252) + "..." : s;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Kullanici getKullanici() { return kullanici; }
    public void setKullanici(Kullanici kullanici) { this.kullanici = kullanici; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = kisalt(title); }
    public String getSubtitle() { return subtitle != null ? subtitle : ""; }
    public void setSubtitle(String subtitle) { this.subtitle = kisalt(subtitle); }
    public boolean isFavorite() { return Boolean.TRUE.equals(favorite); }
    public void setFavorite(boolean favorite) { this.favorite = favorite; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getDataJson() { return dataJson; }
    public void setDataJson(String dataJson) { this.dataJson = dataJson; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
