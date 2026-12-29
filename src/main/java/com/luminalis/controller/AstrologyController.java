package com.luminalis.controller;

import com.luminalis.entity.Kullanici;
import com.luminalis.repository.KullaniciRepository;
import com.luminalis.service.AstrolojiMotorServis;
import com.luminalis.service.DogumBilgisiServis;
import com.luminalis.service.EfemerisServis;
import com.luminalis.service.YapayZekaServis;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/astrology")
public class AstrologyController {

    private static final Map<Integer, String[]> HOUSE_THEMES_TR = Map.ofEntries(
            Map.entry(1, new String[]{"1. Ev · Benlik ve Dış Görünüm", "kişisel hedeflerin, duruşun ve yeni başlangıçların"}),
            Map.entry(2, new String[]{"2. Ev · Maddi Değerler ve Özdeğer", "gelir akışın, birikimlerin ve kendine verdiğin değer"}),
            Map.entry(3, new String[]{"3. Ev · İletişim ve Yakın Çevre", "sözleşmeler, yakın dostluklar, eğitim ve kısa yolculuklar"}),
            Map.entry(4, new String[]{"4. Ev · Yuva ve Kökler", "aile dinamikleri, ev düzeni ve içsel güven alanın"}),
            Map.entry(5, new String[]{"5. Ev · Aşk, Yaratıcılık ve Neşe", "romantizm, hobiler, sahne enerjin ve yaratıcı projelerin"}),
            Map.entry(6, new String[]{"6. Ev · Günlük Rutin ve Sağlık", "çalışma düzenin, alışkanlıkların ve bedensel dengen"}),
            Map.entry(7, new String[]{"7. Ev · İlişkiler ve Ortaklıklar", "ikili ilişkilerin, açık anlaşmaların ve iş birliklerin"}),
            Map.entry(8, new String[]{"8. Ev · Dönüşüm ve Ortak Kaynaklar", "derin duygusal bağlar, finansal paylaşımlar ve yenilenme"}),
            Map.entry(9, new String[]{"9. Ev · Vizyon, Seyahat ve Bilgelik", "uzak ufuklar, yüksek öğrenim ve hayat felsefen"}),
            Map.entry(10, new String[]{"10. Ev · Kariyer ve Toplumsal Statü", "mesleki görünürlüğün, itibarın ve büyük hedeflerin"}),
            Map.entry(11, new String[]{"11. Ev · Sosyal Çevre ve Hayaller", "arkadaş grupların, topluluk projelerin ve gelecek ideallerin"}),
            Map.entry(12, new String[]{"12. Ev · Bilinçaltı ve Ruhsal Arınma", "dinlenme, rüyalar, kapanışlar ve içsel şifa"})
    );

    private final EfemerisServis efemerisServis;
    private final YapayZekaServis yapayZekaServis;
    private final AstrolojiMotorServis motorServis;
    private final KullaniciRepository kullaniciRepository;
    private final DogumBilgisiServis dogumBilgisiServis;

    // Burç yorumu önbelleği (burç:dönem:tarih). Aynı yorum gün içinde tekrar üretilmez, /admin sayfasından temizlenir.
    private final Map<String, Map<String, Object>> horoscopeCache = new ConcurrentHashMap<>();

    public AstrologyController(
            EfemerisServis efemerisServis,
            YapayZekaServis yapayZekaServis,
            AstrolojiMotorServis motorServis,
            KullaniciRepository kullaniciRepository,
            DogumBilgisiServis dogumBilgisiServis
    ) {
        this.efemerisServis = efemerisServis;
        this.yapayZekaServis = yapayZekaServis;
        this.motorServis = motorServis;
        this.kullaniciRepository = kullaniciRepository;
        this.dogumBilgisiServis = dogumBilgisiServis;
    }

    public int getCacheSize() {
        return horoscopeCache.size();
    }

    public void clearHoroscopeCache() {
        horoscopeCache.clear();
    }

    @GetMapping("/cities")
    public Map<String, Object> cities() {
        return Map.of("cities", motorServis.tumSehirAdlari());
    }

    @GetMapping("/daily-transit")
    public Map<String, Object> dailyTransit(Principal principal) {
        Instant now = Instant.now();
        List<Map<String, Object>> planets = efemerisServis.getPlanetaryPositions(now);
        Map<String, Object> moonPhase = efemerisServis.getMoonPhase(now);

        Map<String, Object> birth = readUserBirth(principal);
        String sunId = String.valueOf(birth.getOrDefault("sunSign", "taurus"));
        EfemerisServis.SignMeta sign = EfemerisServis.signForId(sunId);
        double targetLon = sign.startDeg() + 15.0;
        if (birth.get("date") != null && !String.valueOf(birth.get("date")).isBlank()) {
            List<Map<String, Object>> natal = efemerisServis.getPlanetaryPositions(
                    efemerisServis.parseBirthInstant(String.valueOf(birth.get("date")),
                            birth.get("time") != null ? String.valueOf(birth.get("time")) : "12:00")
            );
            targetLon = efemerisServis.lonOf(natal, "sun");
        }

        double sunLon = efemerisServis.lonOf(planets, "sun");
        double moonLon = efemerisServis.lonOf(planets, "moon");
        double venusLon = efemerisServis.lonOf(planets, "venus");
        double marsLon = efemerisServis.lonOf(planets, "mars");
        int overallScore = (efemerisServis.aspectResonancePct(sunLon, targetLon)
                + efemerisServis.aspectResonancePct(moonLon, targetLon)
                + efemerisServis.aspectResonancePct(venusLon, targetLon)
                + efemerisServis.aspectResonancePct(marsLon, targetLon)) / 4;

        String summary = String.format(
                "Bugün Güneş %s, Ay %s konumunda. Ay evresi: %s (%%%s). %s burcu için sakin bir gün.",
                planets.get(0).get("formatted"),
                planets.get(1).get("formatted"),
                moonPhase.get("name"),
                moonPhase.get("illumination"),
                sign.name()
        );

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("date", LocalDate.now().toString());
        data.put("overallScore", overallScore);
        data.put("moonPhase", moonPhase);
        data.put("currentPlanets", planets);
        data.put("summary", summary);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("data", data);
        resp.put("aiInterpretation", summary);
        resp.put("date", LocalDate.now().toString());
        resp.put("moonPhase", moonPhase);
        return resp;
    }

    @GetMapping("/planetary-positions")
    public Map<String, Object> planetaryPositions() {
        Instant now = Instant.now();
        return Map.of(
                "planets", efemerisServis.getPlanetaryPositions(now),
                "moonPhase", efemerisServis.getMoonPhase(now),
                "timestamp", now.toString()
        );
    }

    @GetMapping("/calendar")
    public Map<String, Object> calendar(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        LocalDate now = LocalDate.now();
        int y = (year != null && year >= 2000 && year <= 2100) ? year : now.getYear();
        int m = (month != null && month >= 1 && month <= 12) ? month : now.getMonthValue();
        return Map.of("events", efemerisServis.getMonthlyCalendar(y, m));
    }

    @GetMapping("/horoscope")
    public Map<String, Object> horoscope(
            @RequestParam(defaultValue = "taurus") String sign,
            @RequestParam(defaultValue = "daily") String period,
            @RequestParam(required = false) String date
    ) {
        EfemerisServis.SignMeta signMeta = EfemerisServis.signForId(sign);
        String periodClean = List.of("daily", "weekly", "monthly").contains(period.toLowerCase())
                ? period.toLowerCase() : "daily";
        String dateStr = (date != null && date.length() >= 10) ? date.substring(0, 10) : LocalDate.now().toString();
        String cacheKey = signMeta.id() + ":" + periodClean + ":" + dateStr;

        if (horoscopeCache.containsKey(cacheKey)) {
            return horoscopeCache.get(cacheKey);
        }

        Instant ref = Instant.now();
        try {
            ref = LocalDate.parse(dateStr).atTime(12, 0).toInstant(ZoneOffset.UTC);
        } catch (Exception ignored) {}

        List<Map<String, Object>> planets = efemerisServis.getPlanetaryPositions(ref);
        double sunLon = efemerisServis.lonOf(planets, "sun");
        double moonLon = efemerisServis.lonOf(planets, "moon");
        double mercLon = efemerisServis.lonOf(planets, "mercury");
        double venusLon = efemerisServis.lonOf(planets, "venus");
        double marsLon = efemerisServis.lonOf(planets, "mars");

        double shift = "daily".equals(periodClean) ? 0.0 : ("weekly".equals(periodClean) ? 9.5 : 21.0);
        double signCenter = signMeta.startDeg() + 15.0;

        int lovePct = efemerisServis.aspectResonancePct(venusLon + shift, signCenter);
        int careerPct = efemerisServis.aspectResonancePct(marsLon + shift, signCenter);
        int moneyPct = efemerisServis.aspectResonancePct(mercLon + shift, signCenter);
        int energyPct = efemerisServis.aspectResonancePct(sunLon + shift, signCenter);
        int socialPct = efemerisServis.aspectResonancePct(moonLon + shift, signCenter);
        int overallScore = (int) Math.round((lovePct + careerPct + moneyPct + energyPct + socialPct) / 5.0);

        String moonEl = String.valueOf(planets.get(1).get("element"));
        String mood = switch (moonEl) {
            case "Ateş" -> "Hareketli ve cesur";
            case "Toprak" -> "Sakin ve pratik";
            case "Hava" -> "Sosyal ve konuşkan";
            default -> "Duygusal ve sezgili";
        };

        List<Map<String, Object>> categories = List.of(
                Map.of("key", "love", "label", "Aşk", "icon", "heart", "score", Math.round((lovePct / 20.0) * 100.0) / 100.0,
                        "text", "Venüs " + planets.get(3).get("formatted") + " konumunda."),
                Map.of("key", "career", "label", "Kariyer", "icon", "briefcase", "score", Math.round((careerPct / 20.0) * 100.0) / 100.0,
                        "text", "Mars " + planets.get(4).get("formatted") + " konumunda."),
                Map.of("key", "money", "label", "Para", "icon", "trending-up", "score", Math.round((moneyPct / 20.0) * 100.0) / 100.0,
                        "text", "Merkür " + planets.get(2).get("formatted") + " konumunda."),
                Map.of("key", "energy", "label", "Enerji", "icon", "zap", "score", Math.round((energyPct / 20.0) * 100.0) / 100.0,
                        "text", "Güneş " + planets.get(0).get("formatted") + " konumunda."),
                Map.of("key", "social", "label", "Sosyal", "icon", "users", "score", Math.round((socialPct / 20.0) * 100.0) / 100.0,
                        "text", "Ay " + planets.get(1).get("formatted") + " konumunda.")
        );

        // Puanı en yüksek ve en düşük alan yoruma da yansısın, her burç aynı cümleyi almasın
        Map<String, Integer> alanlar = new LinkedHashMap<>();
        alanlar.put("aşk", lovePct);
        alanlar.put("kariyer", careerPct);
        alanlar.put("para", moneyPct);
        alanlar.put("enerji", energyPct);
        alanlar.put("sosyal hayat", socialPct);
        String iyiAlan = Collections.max(alanlar.entrySet(), Map.Entry.comparingByValue()).getKey();
        String zayifAlan = Collections.min(alanlar.entrySet(), Map.Entry.comparingByValue()).getKey();

        String donemAdi = switch (periodClean) {
            case "weekly" -> "bu hafta";
            case "monthly" -> "bu ay";
            default -> "bugün";
        };
        String aiPrompt = "Güneş Burcu: " + signMeta.name() + "\nDönem: " + donemAdi + "\nTarih: " + dateStr
                + "\nGökyüzü Durumu: Güneş " + planets.get(0).get("formatted") + ", Ay " + planets.get(1).get("formatted")
                + "\nİyi giden alan: " + iyiAlan + "\nDikkat isteyen alan: " + zayifAlan
                + "\n\n" + signMeta.name() + " burcu için bu döneme ait yorumu iki paragraf olarak yaz. "
                + "İlk paragraf genel yorum olsun, en fazla 4 kısa cümle. İkinci paragraf tek bir pratik tavsiye olsun, en fazla 2 cümle. "
                + "İyi giden alanla başla, sonra dikkat isteyen alana geç. Puan yazma. "
                + "\"Kafan kalabalık\" gibi her burca uyan genel cümlelerle başlama. "
                + "Gezegen adı geçirme, doğrudan konuya gir.";

        String generalText = "Güneş " + planets.get(0).get("formatted") + ", Ay " + planets.get(1).get("formatted")
                + " konumunda. " + signMeta.name() + " burcu için " + donemAdi + ": " + mood.toLowerCase(Locale.forLanguageTag("tr")) + ".";
        String adviceText = "Tek bir işe odaklan, gerisini sonraya bırak.";
        boolean aiGenerated = false;

        Optional<String> aiOut = yapayZekaServis.generateText(aiPrompt, YapayZekaServis.DEFAULT_SYSTEM_PROMPT, 600);
        if (aiOut.isPresent() && aiOut.get().length() > 40) {
            aiGenerated = true;
            String[] parts = aiOut.get().split("\\n\\s*\\n");
            generalText = parts[0].trim();
            if (parts.length > 1) adviceText = parts[1].trim();
        }

        int signIdx = EfemerisServis.ZODIAC.indexOf(signMeta);
        String[] colors = {"Bej", "Lacivert", "Zümrüt", "Krem", "Kum", "Antrasit"};
        int luckyNumber = ((int) Math.floor(sunLon + signIdx * 7 + moonLon)) % 9 + 1;
        String luckyColor = colors[Math.floorMod((int) Math.floor(venusLon + signIdx * 5), colors.length)];

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("signId", signMeta.id());
        out.put("date", dateStr);
        out.put("period", periodClean);
        out.put("rangeLabel", dateStr);
        out.put("overallScore", overallScore);
        out.put("focus", mood);
        out.put("general", generalText);
        out.put("advice", adviceText);
        out.put("categories", categories);
        out.put("mood", mood);
        out.put("luckyNumber", Math.abs(luckyNumber));
        out.put("luckyColor", luckyColor);
        out.put("astronomicalContext", Map.of(
                "sun", planets.get(0).get("formatted"),
                "moon", planets.get(1).get("formatted")
        ));
        out.put("aiGenerated", aiGenerated);

        if (aiGenerated) {
            horoscopeCache.put(cacheKey, out);
        }
        return out;
    }

    @PostMapping("/natal-chart")
    public Map<String, Object> natalChart(@RequestBody Map<String, Object> req, Principal principal) {
        Map<String, Object> birth = readUserBirth(principal);
        String date = req.get("date") != null ? String.valueOf(req.get("date"))
                : String.valueOf(birth.getOrDefault("date", "1996-05-05"));
        String time = req.get("time") != null ? String.valueOf(req.get("time"))
                : String.valueOf(birth.getOrDefault("time", "12:00"));
        String place = req.get("place") != null ? String.valueOf(req.get("place"))
                : String.valueOf(birth.getOrDefault("place", "İstanbul"));
        return efemerisServis.calculateNatalChart(date, time, place);
    }

    @PostMapping("/synastry")
    public Map<String, Object> synastry(@RequestBody Map<String, Object> req, Principal principal) {
        Map<String, Object> birth = readUserBirth(principal);
        String myName = req.get("my_name") != null ? String.valueOf(req.get("my_name")) : "Ben";
        String partnerName = req.get("partner_name") != null ? String.valueOf(req.get("partner_name")) : "Partner";
        String myDate = req.get("my_date") != null ? String.valueOf(req.get("my_date"))
                : String.valueOf(birth.getOrDefault("date", "1996-05-05"));
        String myTime = req.get("my_time") != null ? String.valueOf(req.get("my_time"))
                : String.valueOf(birth.getOrDefault("time", "12:00"));
        String myPlace = req.get("my_place") != null ? String.valueOf(req.get("my_place"))
                : String.valueOf(birth.getOrDefault("place", "İstanbul"));

        String partnerDate = req.get("partner_date") != null ? String.valueOf(req.get("partner_date")) : "1997-11-08";
        String partnerTime = req.get("partner_time") != null ? String.valueOf(req.get("partner_time")) : "12:00";
        String partnerPlace = req.get("partner_place") != null ? String.valueOf(req.get("partner_place")) : "İstanbul";

        Map<String, Object> chartA = efemerisServis.calculateNatalChart(myDate, myTime, myPlace);
        Map<String, Object> chartB = efemerisServis.calculateNatalChart(partnerDate, partnerTime, partnerPlace);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> pA = (List<Map<String, Object>>) chartA.get("planets");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> pB = (List<Map<String, Object>>) chartB.get("planets");

        Map<String, Object> syn = efemerisServis.calculateSynastry(pA, pB);
        @SuppressWarnings("unchecked")
        Map<String, Object> scores = (Map<String, Object>) syn.get("scores");

        String prompt = "BİRİNCİ KİŞİ (" + myName + "): Güneş " + pA.get(0).get("signName")
                + "\nİKİNCİ KİŞİ (" + partnerName + "): Güneş " + pB.get(0).get("signName")
                + "\nSKORLAR: Aşk %" + scores.get("love") + ", Tutku %" + scores.get("passion")
                + ", İletişim %" + scores.get("communication") + ", Genel %" + scores.get("overall")
                + "\n\nBu iki kişinin nerede iyi anlaşacağını ve nerede zorlanabileceğini 2 kısa paragrafta anlat.";

        String aiText = yapayZekaServis.generateText(prompt, YapayZekaServis.DEFAULT_SYSTEM_PROMPT, 1000)
                .orElse(myName + " ve " + partnerName + " için puanlar yukarıda. Yazılı yorum şu an hazırlanamadı.");

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("userChart", chartA);
        resp.put("partnerChart", chartB);
        resp.put("synastry", syn);
        resp.put("aiInterpretation", aiText);
        resp.put("aiText", aiText);
        return resp;
    }

    @PostMapping("/event-impact")
    public Map<String, Object> eventImpact(@RequestBody Map<String, Object> req, Principal principal) {
        Map<String, Object> birth = readUserBirth(principal);
        String title = String.valueOf(req.getOrDefault("title", "Göksel Olay"));
        String dateStr = req.get("date") != null ? String.valueOf(req.get("date")) : LocalDate.now().toString();
        String desc = req.get("description") != null ? String.valueOf(req.get("description")) : "";
        String bDate = req.get("birthDate") != null ? String.valueOf(req.get("birthDate"))
                : (birth.get("date") != null ? String.valueOf(birth.get("date")) : null);
        String bTime = req.get("birthTime") != null ? String.valueOf(req.get("birthTime"))
                : (birth.get("time") != null ? String.valueOf(birth.get("time")) : "12:00");
        String bPlace = req.get("birthPlace") != null ? String.valueOf(req.get("birthPlace"))
                : (birth.get("place") != null ? String.valueOf(birth.get("place")) : "İstanbul");
        String signRaw = req.get("sign") != null ? String.valueOf(req.get("sign"))
                : String.valueOf(birth.getOrDefault("sunSign", "taurus"));

        Instant eventInst = Instant.now();
        try {
            if (dateStr.length() >= 10) {
                eventInst = LocalDate.parse(dateStr.substring(0, 10)).atTime(12, 0).toInstant(ZoneOffset.UTC);
            }
        } catch (Exception ignored) {}

        List<Map<String, Object>> sky = efemerisServis.getPlanetaryPositions(eventInst);
        String low = title.toLowerCase(Locale.forLanguageTag("tr"));
        String focusId = (low.contains("dolunay") || low.contains("yeniay") || low.contains("yeni ay") || low.contains("ay") || low.contains("tutulma"))
                ? "moon" : (low.contains("merkür") ? "mercury" : (low.contains("venüs") ? "venus" : (low.contains("mars") ? "mars" : "sun")));
        Map<String, Object> focusPlanet = sky.stream().filter(p -> focusId.equals(p.get("id"))).findFirst().orElse(sky.get(0));
        double eventLon = ((Number) focusPlanet.get("longitude")).doubleValue();

        EfemerisServis.SignMeta signMeta = EfemerisServis.signForId(signRaw);
        double baseLon = signMeta.startDeg();
        String userSunLabel = signMeta.name();
        if (bDate != null && !bDate.isBlank()) {
            Map<String, Object> natal = efemerisServis.calculateNatalChart(bDate, bTime, bPlace);
            @SuppressWarnings("unchecked")
            Map<String, Object> asc = (Map<String, Object>) natal.get("ascendant");
            baseLon = ((Number) asc.get("longitude")).doubleValue();
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> np = (List<Map<String, Object>>) natal.get("planets");
            userSunLabel = String.valueOf(np.get(0).get("signName"));
        }

        int houseNum = ((int) Math.floor(EfemerisServis.normDeg(eventLon - baseLon) / 30.0)) + 1;
        houseNum = Math.max(1, Math.min(12, houseNum));
        String[] theme = HOUSE_THEMES_TR.get(houseNum);

        String prompt = "Kullanıcı Burcu: " + userSunLabel
                + "\nGöksel Olay: " + title + " (" + dateStr + ")"
                + "\nAçıklama: " + desc
                + "\nOdak Gezegeni: " + focusPlanet.get("name") + " " + focusPlanet.get("formatted")
                + "\nHaritada Tetiklenen Ev: " + theme[0] + " (" + theme[1] + ")"
                + "\n\nBu olayın kişinin günlük hayatını nasıl etkileyebileceğini "
                + "2 kısa paragrafta anlat.";

        Optional<String> ai = yapayZekaServis.generateText(prompt, YapayZekaServis.DEFAULT_SYSTEM_PROMPT, 650);
        String fallback = title + ", " + focusPlanet.get("name") + " " + focusPlanet.get("formatted")
                + " konumunda ve haritanda " + theme[0] + " alanına denk geliyor. Bu günlerde " + theme[1]
                + " öne çıkabilir. Acele karar verme.";

        return Map.of(
                "house", houseNum,
                "houseTitle", theme[0],
                "houseArea", theme[1],
                "focusPlanet", focusPlanet.get("name") + " · " + focusPlanet.get("formatted"),
                "interpretation", ai.orElse(fallback),
                "aiGenerated", ai.isPresent()
        );
    }

    private Map<String, Object> readUserBirth(Principal principal) {
        if (principal == null) return Map.of();
        return kullaniciRepository.findByEmail(principal.getName())
                .map(dogumBilgisiServis::oku)
                .orElse(Map.of());
    }
}
