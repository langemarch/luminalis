package com.luminalis.service;

import com.iyzipay.Options;
import com.iyzipay.model.Address;
import com.iyzipay.model.BasketItem;
import com.iyzipay.model.BasketItemType;
import com.iyzipay.model.Buyer;
import com.iyzipay.model.CheckoutForm;
import com.iyzipay.model.CheckoutFormInitialize;
import com.iyzipay.model.Currency;
import com.iyzipay.model.Locale;
import com.iyzipay.model.PaymentGroup;
import com.iyzipay.model.Status;
import com.iyzipay.request.CreateCheckoutFormInitializeRequest;
import com.iyzipay.request.RetrieveCheckoutFormRequest;
import com.luminalis.entity.ArsivUrunu;
import com.luminalis.entity.Kullanici;
import com.luminalis.entity.OdemeIslemi;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.repository.OdemeIslemiRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Resmi iyzipay-java SDK (Checkout Form) ile Sandbox / Canlı Ödeme Servisi.
 * Hafta 12 mimarisi: Options + Buyer + Address + BasketItem + CreateCheckoutFormInitializeRequest
 * -> CheckoutFormInitialize.create() -> callback -> RetrieveCheckoutFormRequest -> CheckoutForm.retrieve().
 */
@Service
public class OdemeServis {

    public record PaketBilgi(
            String kod,
            String ad,
            String aciklama,
            String rozet,
            BigDecimal fiyat,
            int kredi,
            boolean premium
    ) {}

    public record SepetKalemiOzet(
            String ad,
            int adet,
            BigDecimal birimFiyat,
            BigDecimal araToplam
    ) {}

    public record OdemeBaslatmaSonucu(
            boolean basarili,
            boolean anahtarEksik,
            String iyzicoFormHtml,
            String paymentPageUrl,
            String token,
            String hataMesaji,
            OdemeIslemi islem,
            List<SepetKalemiOzet> kalemler,
            BigDecimal genelToplam
    ) {}

    private static final BigDecimal MODUL_BIRIM_FIYAT = new BigDecimal("29.90");
    private static final DateTimeFormatter IYZI_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Map<String, PaketBilgi> PAKETLER = new LinkedHashMap<>();

    static {
        PAKETLER.put("KREDI_15", new PaketBilgi(
                "KREDI_15", "15 Kredi",
                "15 yorum ya da 7 kahve falı için yeter.",
                "KREDİ", new BigDecimal("49.90"), 15, false
        ));
        PAKETLER.put("KREDI_50", new PaketBilgi(
                "KREDI_50", "50 Kredi",
                "50 yorum ya da 25 kahve falı için yeter.",
                "KREDİ", new BigDecimal("129.90"), 50, false
        ));
        PAKETLER.put("PLUS_AYLIK", new PaketBilgi(
                "PLUS_AYLIK", "Luminalis Plus Aylık",
                "Tüm yorumlar ve kahve falı sınırsız.",
                "AYLIK", new BigDecimal("79.99"), 0, true
        ));
        PAKETLER.put("PLUS_YILLIK", new PaketBilgi(
                "PLUS_YILLIK", "Luminalis Plus Yıllık",
                "Tüm yorumlar ve kahve falı sınırsız. Aylık pakete göre %48 daha uygun.",
                "YILLIK", new BigDecimal("499.99"), 0, true
        ));
    }

    private final OdemeIslemiRepository odemeIslemiRepository;
    private final KullaniciRepository kullaniciRepository;
    private final KrediServis krediServis;
    private final KozmikArsivServis kozmikArsivServis;
    private final AnalizRaporuServis analizRaporuServis;

    @Value("${iyzico.api-key:}")
    private String apiKey;

    @Value("${iyzico.secret-key:}")
    private String secretKey;

    @Value("${iyzico.base-url:https://sandbox-api.iyzipay.com}")
    private String baseUrl;

    @Value("${iyzico.callback-base-url:}")
    private String configuredCallbackBaseUrl;

    public OdemeServis(
            OdemeIslemiRepository odemeIslemiRepository,
            KullaniciRepository kullaniciRepository,
            KrediServis krediServis,
            KozmikArsivServis kozmikArsivServis,
            AnalizRaporuServis analizRaporuServis
    ) {
        this.odemeIslemiRepository = odemeIslemiRepository;
        this.kullaniciRepository = kullaniciRepository;
        this.krediServis = krediServis;
        this.kozmikArsivServis = kozmikArsivServis;
        this.analizRaporuServis = analizRaporuServis;
    }

    public List<PaketBilgi> tumPaketler() {
        return new ArrayList<>(PAKETLER.values());
    }

    public PaketBilgi paketBul(String kod) {
        if (kod == null) return null;
        return PAKETLER.get(kod.trim().toUpperCase());
    }

    public boolean iyzicoYapilandirildiMi() {
        return apiKey != null && !apiKey.isBlank()
                && secretKey != null && !secretKey.isBlank();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    private Options createOptions() {
        Options options = new Options();
        options.setApiKey(apiKey.trim());
        options.setSecretKey(secretKey.trim());
        options.setBaseUrl(baseUrl.trim());
        return options;
    }

    private String resolveCallbackUrl(String requestOrigin) {
        String base = (configuredCallbackBaseUrl != null && !configuredCallbackBaseUrl.isBlank())
                ? configuredCallbackBaseUrl.trim()
                : requestOrigin;
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/odeme/callback";
    }

    private Buyer buildBuyer(Kullanici k, String clientIp) {
        Buyer buyer = new Buyer();
        buyer.setId("USR-" + k.getId());

        String fullName = (k.getAdSoyad() != null && !k.getAdSoyad().isBlank())
                ? k.getAdSoyad().trim()
                : "Luminalis Uyesi";
        String[] parts = fullName.split("\\s+", 2);
        buyer.setName(parts[0]);
        buyer.setSurname(parts.length > 1 && !parts[1].isBlank() ? parts[1] : "Luminalis");

        buyer.setGsmNumber("+905350000000");
        buyer.setEmail(k.getEmail());
        buyer.setIdentityNumber("11111111111"); // Sandbox test TCKN
        LocalDateTime regDate = k.getOlusturmaZamani() != null ? k.getOlusturmaZamani() : LocalDateTime.now().minusDays(1);
        buyer.setRegistrationDate(regDate.format(IYZI_DATE));
        buyer.setLastLoginDate(LocalDateTime.now().format(IYZI_DATE));
        buyer.setRegistrationAddress("Luminalis Dijital Hizmetler, Kadıköy");
        buyer.setIp((clientIp != null && !clientIp.isBlank()) ? clientIp : "127.0.0.1");
        buyer.setCity("Istanbul");
        buyer.setCountry("Turkey");
        buyer.setZipCode("34710");
        return buyer;
    }

    private Address buildAddress(Kullanici k) {
        Address address = new Address();
        address.setContactName((k.getAdSoyad() != null && !k.getAdSoyad().isBlank()) ? k.getAdSoyad() : k.getEmail());
        address.setCity("Istanbul");
        address.setCountry("Turkey");
        address.setAddress("Luminalis Dijital Astroloji Portalı, Kadıköy / İstanbul");
        address.setZipCode("34710");
        return address;
    }

    /**
     * Seçilen paket veya kullanıcının Kozmik Arşiv sepeti için iyzico Checkout Form oturumu başlatır.
     */
    @Transactional
    public OdemeBaslatmaSonucu odemeBaslat(String email, String paketKodu, int adet, String requestOrigin, String clientIp) {
        Kullanici kullanici = kullaniciRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Ödeme için önce giriş yapmalısınız."));

        int guvenliAdet = Math.max(1, Math.min(adet, 10));
        List<SepetKalemiOzet> kalemOzetleri = new ArrayList<>();
        List<BasketItem> basketItems = new ArrayList<>();
        BigDecimal genelToplam = BigDecimal.ZERO;

        String kayitPaketKodu;
        String kayitPaketAdi;
        BigDecimal kayitBirimFiyat;
        int kayitAdet;
        int eklenecekKredi = 0;
        boolean premiumAktif = false;

        if ("ARSIV_SEPET".equalsIgnoreCase(paketKodu)) {
            List<ArsivUrunu> urunler = kozmikArsivServis.arsivUrunleriniGetir(email);
            if (urunler.isEmpty()) {
                return new OdemeBaslatmaSonucu(false, false, null, null, null,
                        "Sepetin boş.", null, List.of(), BigDecimal.ZERO);
            }
            for (ArsivUrunu u : urunler) {
                int uAdet = (u.getAdet() != null && u.getAdet() > 0) ? u.getAdet() : 1;
                int krediCarpani = (u.getModul().getKrediMaliyeti() != null && u.getModul().getKrediMaliyeti() > 0)
                        ? u.getModul().getKrediMaliyeti() : 1;
                BigDecimal birim = MODUL_BIRIM_FIYAT.multiply(BigDecimal.valueOf(krediCarpani)).setScale(2, RoundingMode.HALF_UP);
                BigDecimal araToplam = birim.multiply(BigDecimal.valueOf(uAdet)).setScale(2, RoundingMode.HALF_UP);
                genelToplam = genelToplam.add(araToplam);

                kalemOzetleri.add(new SepetKalemiOzet(u.getModul().getBaslik(), uAdet, birim, araToplam));

                BasketItem bi = new BasketItem();
                bi.setId("MOD-" + u.getModul().getId());
                bi.setName(u.getModul().getBaslik());
                bi.setCategory1(u.getModul().getKategori() != null ? u.getModul().getKategori().getAd() : "Astroloji");
                bi.setCategory2("Astroloji");
                bi.setItemType(BasketItemType.VIRTUAL.name());
                bi.setPrice(araToplam);
                basketItems.add(bi);

                eklenecekKredi += uAdet * 5;
            }
            kayitPaketKodu = "ARSIV_SEPET";
            kayitPaketAdi = "Sepet (" + urunler.size() + " ürün)";
            kayitBirimFiyat = genelToplam;
            kayitAdet = urunler.size();
        } else {
            PaketBilgi paket = paketBul(paketKodu);
            if (paket == null) {
                paket = PAKETLER.get("KREDI_50");
            }
            if (paket.premium()) {
                guvenliAdet = 1; // Plus aboneliği tek adet alınır
            }
            BigDecimal araToplam = paket.fiyat().multiply(BigDecimal.valueOf(guvenliAdet)).setScale(2, RoundingMode.HALF_UP);
            genelToplam = araToplam;

            kalemOzetleri.add(new SepetKalemiOzet(paket.ad(), guvenliAdet, paket.fiyat(), araToplam));

            BasketItem bi = new BasketItem();
            bi.setId(paket.kod());
            bi.setName(paket.ad());
            bi.setCategory1("Luminalis Dijital");
            bi.setCategory2(paket.premium() ? "Plus Üyelik" : "Kredi");
            bi.setItemType(BasketItemType.VIRTUAL.name());
            bi.setPrice(araToplam);
            basketItems.add(bi);

            kayitPaketKodu = paket.kod();
            kayitPaketAdi = paket.ad();
            kayitBirimFiyat = paket.fiyat();
            kayitAdet = guvenliAdet;
            eklenecekKredi = paket.kredi() * guvenliAdet;
            premiumAktif = paket.premium();
        }

        if (!iyzicoYapilandirildiMi()) {
            return new OdemeBaslatmaSonucu(
                    false, true, null, null, null,
                    "Ödeme şu an alınamıyor. Lütfen daha sonra tekrar dene.",
                    null, kalemOzetleri, genelToplam
            );
        }

        String conversationId = "LUM-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        String basketId = "BSK-" + kullanici.getId() + "-" + System.currentTimeMillis();

        CreateCheckoutFormInitializeRequest request = new CreateCheckoutFormInitializeRequest();
        request.setLocale(Locale.TR.getValue());
        request.setConversationId(conversationId);
        request.setPrice(genelToplam);
        request.setPaidPrice(genelToplam);
        request.setCurrency(Currency.TRY.name());
        request.setBasketId(basketId);
        request.setPaymentGroup(PaymentGroup.PRODUCT.name());
        request.setCallbackUrl(resolveCallbackUrl(requestOrigin));
        request.setEnabledInstallments(List.of(1, 2, 3, 6));

        request.setBuyer(buildBuyer(kullanici, clientIp));
        Address addr = buildAddress(kullanici);
        request.setShippingAddress(addr);
        request.setBillingAddress(addr);
        request.setBasketItems(basketItems);

        CheckoutFormInitialize response = CheckoutFormInitialize.create(request, createOptions());

        if (response == null || !Status.SUCCESS.getValue().equalsIgnoreCase(response.getStatus())) {
            String err = response != null && response.getErrorMessage() != null
                    ? response.getErrorMessage()
                    : "iyzico ödeme formu başlatılamadı.";
            return new OdemeBaslatmaSonucu(false, false, null, null, null, err, null, kalemOzetleri, genelToplam);
        }

        OdemeIslemi islem = new OdemeIslemi();
        islem.setKullanici(kullanici);
        islem.setPaketKodu(kayitPaketKodu);
        islem.setPaketAdi(kayitPaketAdi);
        islem.setAdet(kayitAdet);
        islem.setBirimFiyat(kayitBirimFiyat);
        islem.setToplamTutar(genelToplam);
        islem.setEklenenKredi(eklenecekKredi);
        islem.setPremiumAktif(premiumAktif);
        islem.setIyzicoConversationId(conversationId);
        islem.setIyzicoToken(response.getToken());
        islem.setDurum("BEKLIYOR");
        islem = odemeIslemiRepository.save(islem);

        return new OdemeBaslatmaSonucu(
                true, false,
                response.getCheckoutFormContent(),
                response.getPaymentPageUrl(),
                response.getToken(),
                null,
                islem,
                kalemOzetleri,
                genelToplam
        );
    }

    /**
     * iyzico callback sonrası dönen token ile ödeme sonucunu iyzico sunucusundan doğrular.
     * Idempotent çalışır: aynı token tekrar gelirse krediyi ikinci kez eklemez.
     */
    @Transactional
    public OdemeIslemi odemeDogrula(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("iyzico doğrulama token bilgisi eksik.");
        }

        OdemeIslemi islem = odemeIslemiRepository.findByIyzicoToken(token.trim())
                .orElseThrow(() -> new IllegalArgumentException("Bu token ile eşleşen ödeme kaydı bulunamadı."));

        // İdempotent koruma: zaten başarıyla tamamlandıysa tekrar kredi/plus ekleme
        if ("BASARILI".equals(islem.getDurum())) {
            return islem;
        }

        if (!iyzicoYapilandirildiMi()) {
            islem.setDurum("BASARISIZ");
            islem.setHataMesaji("iyzico API anahtarları tanımlı değil.");
            return odemeIslemiRepository.save(islem);
        }

        RetrieveCheckoutFormRequest retrieveReq = new RetrieveCheckoutFormRequest();
        retrieveReq.setLocale(Locale.TR.getValue());
        retrieveReq.setConversationId(islem.getIyzicoConversationId());
        retrieveReq.setToken(token.trim());

        CheckoutForm checkoutForm = CheckoutForm.retrieve(retrieveReq, createOptions());

        if (checkoutForm != null
                && Status.SUCCESS.getValue().equalsIgnoreCase(checkoutForm.getStatus())
                && "SUCCESS".equalsIgnoreCase(checkoutForm.getPaymentStatus())) {

            islem.setDurum("BASARILI");
            islem.setIyzicoPaymentId(checkoutForm.getPaymentId());
            islem.setTamamlanmaZamani(LocalDateTime.now());
            islem.setHataMesaji(null);

            Kullanici k = islem.getKullanici();
            if (Boolean.TRUE.equals(islem.getPremiumAktif())) {
                k.setPremium(true);
                kullaniciRepository.save(k);
            }
            if (islem.getEklenenKredi() != null && islem.getEklenenKredi() > 0) {
                krediServis.krediEkle(k, islem.getEklenenKredi());
            }
            if ("ARSIV_SEPET".equalsIgnoreCase(islem.getPaketKodu())) {
                try {
                    analizRaporuServis.raporOlustur(k.getEmail());
                } catch (RuntimeException ignored) {
                    // Arşiv zaten boşaltılmışsa ödeme onayını bozma
                }
            }
            return odemeIslemiRepository.save(islem);
        }

        String err = (checkoutForm != null && checkoutForm.getErrorMessage() != null)
                ? checkoutForm.getErrorMessage()
                : "Ödeme iyzico tarafından onaylanmadı.";
        islem.setDurum("BASARISIZ");
        islem.setHataMesaji(err);
        islem.setTamamlanmaZamani(LocalDateTime.now());
        return odemeIslemiRepository.save(islem);
    }

    public List<OdemeIslemi> kullaniciOdemeleri(String email) {
        return kullaniciRepository.findByEmail(email)
                .map(odemeIslemiRepository::findByKullaniciOrderByOlusturmaZamaniDesc)
                .orElse(List.of());
    }

    public List<OdemeIslemi> tumOdemeler() {
        List<OdemeIslemi> list = odemeIslemiRepository.findAll();
        list.sort((a, b) -> Long.compare(b.getId(), a.getId()));
        return list;
    }
}
