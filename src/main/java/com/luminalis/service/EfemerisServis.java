package com.luminalis.service;

import org.springframework.stereotype.Service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Saf Java Astronomi / Efemeris Hesaplama Servisi.
 * NASA JPL J2000 standart yörünge sabitleri ve Jean Meeus astronomi formülleri
 * referans alınarak harici API bağımlılığı olmadan yazılmıştır.
 * Hesaplananlar: 10 gezegen konumu (0-360°), retro durumu, Ay evresi,
 * şehir enlem/boylamına göre Yükselen burç, 12 ev ve gezegen açıları.
 */
@Service
public class EfemerisServis {

    private static final double DEG2RAD = Math.PI / 180.0;
    private static final double RAD2DEG = 180.0 / Math.PI;

    public record SignMeta(String id, String name, String element, int startDeg) {}
    public record PlanetDef(String id, String name, String color, String icon) {}

    public static final List<SignMeta> ZODIAC = List.of(
            new SignMeta("aries", "Koç", "Ateş", 0),
            new SignMeta("taurus", "Boğa", "Toprak", 30),
            new SignMeta("gemini", "İkizler", "Hava", 60),
            new SignMeta("cancer", "Yengeç", "Su", 90),
            new SignMeta("leo", "Aslan", "Ateş", 120),
            new SignMeta("virgo", "Başak", "Toprak", 150),
            new SignMeta("libra", "Terazi", "Hava", 180),
            new SignMeta("scorpio", "Akrep", "Su", 210),
            new SignMeta("sagittarius", "Yay", "Ateş", 240),
            new SignMeta("capricorn", "Oğlak", "Toprak", 270),
            new SignMeta("aquarius", "Kova", "Hava", 300),
            new SignMeta("pisces", "Balık", "Su", 330)
    );

    public static final List<PlanetDef> PLANETS = List.of(
            new PlanetDef("sun", "Güneş", "#F59E0B", "sun"),
            new PlanetDef("moon", "Ay", "#E0E7FF", "moon"),
            new PlanetDef("mercury", "Merkür", "#9CA3AF", "compass"),
            new PlanetDef("venus", "Venüs", "#F472B6", "heart"),
            new PlanetDef("mars", "Mars", "#EF4444", "activity"),
            new PlanetDef("jupiter", "Jüpiter", "#D97706", "award"),
            new PlanetDef("saturn", "Satürn", "#B45309", "shield"),
            new PlanetDef("uranus", "Uranüs", "#06B6D4", "zap"),
            new PlanetDef("neptune", "Neptün", "#3B82F6", "droplet"),
            new PlanetDef("pluto", "Plüton", "#8B5CF6", "anchor")
    );

    // Standart NASA JPL J2000 yörünge sabitleri (a, e, eğim, başlangıç boylamı, vb.)
    private static final Map<String, double[]> ELEMENTS = Map.of(
            "earth",   new double[]{1.00000261, 0.01671123, 0.0,       100.46457166, 102.93768193,   0.0,        35999.37244981},
            "mercury", new double[]{0.38709927, 0.20563593, 7.004979,  252.25032350,  77.45779628,  48.33076593, 149472.67411175},
            "venus",   new double[]{0.72333566, 0.00677672, 3.394676,  181.97909950, 131.60246718,  76.67984255,  58517.81538729},
            "mars",    new double[]{1.52371034, 0.09339410, 1.849691,   -4.55343205, -23.94362959,  49.55953891,  19140.30268499},
            "jupiter", new double[]{5.20288700, 0.04838624, 1.304397,   34.39644051,  14.72847983, 100.47390909,   3034.74612775},
            "saturn",  new double[]{9.53667594, 0.05386179, 2.485992,   49.95424423,  92.59887831, 113.66242448,   1222.49362201},
            "uranus",  new double[]{19.1891646, 0.04725744, 0.772638,  313.23810451, 170.95427630,  74.01692503,    428.48202785},
            "neptune", new double[]{30.0699228, 0.00859048, 1.770043,  -55.12002969,  44.96476227, 131.78422574,    218.45945325},
            "pluto",   new double[]{39.4821168, 0.24882730, 17.14001,  238.92903833, 224.06891629, 110.30393684,    145.20780515}
    );

    private final AstrolojiMotorServis motorServis;

    public EfemerisServis(AstrolojiMotorServis motorServis) {
        this.motorServis = motorServis;
    }

    public static double normDeg(double deg) {
        double d = deg % 360.0;
        return d < 0 ? d + 360.0 : d;
    }

    public static double angleDiff(double a, double b) {
        double d = Math.abs(a - b) % 360.0;
        return d > 180.0 ? 360.0 - d : d;
    }

    public static SignMeta signForId(String raw) {
        if (raw == null || raw.isBlank()) return ZODIAC.get(1);
        String low = raw.trim().toLowerCase(Locale.forLanguageTag("tr"));
        for (SignMeta s : ZODIAC) {
            if (s.id().equals(low) || s.name().toLowerCase(Locale.forLanguageTag("tr")).equals(low)) {
                return s;
            }
        }
        return ZODIAC.get(1);
    }

    public static SignMeta signForLon(double lon) {
        int idx = ((int) Math.floor(normDeg(lon) / 30.0)) % 12;
        return ZODIAC.get(idx);
    }

    // Verilen tarihi astronomik Julian Günü'ne (JD) çevirir
    private double toJD(Instant instant) {
        return instant.toEpochMilli() / 86400000.0 + 2440587.5;
    }

    // Kepler denklemini (M = E - e*sin(E)) iterasyonla çözer
    private double solveKepler(double mDeg, double e) {
        double mRad = normDeg(mDeg) * DEG2RAD;
        double E = mRad;
        for (int i = 0; i < 14; i++) {
            double dE = (E - e * Math.sin(E) - mRad) / (1.0 - e * Math.cos(E));
            E -= dE;
            if (Math.abs(dE) < 1e-7) break;
        }
        return E;
    }

    private double[] helioXY(String key, double T) {
        double[] el = ELEMENTS.get(key);
        double a = el[0], e = el[1], inc = el[2] * DEG2RAD;
        double L = normDeg(el[3] + el[6] * T);
        double wBar = el[4], O = el[5] * DEG2RAD;
        double w = (wBar - el[5]) * DEG2RAD;
        double M = normDeg(L - wBar);
        double E = solveKepler(M, e);
        double xp = a * (Math.cos(E) - e);
        double yp = a * Math.sqrt(Math.max(0.0, 1.0 - e * e)) * Math.sin(E);

        double cosO = Math.cos(O), sinO = Math.sin(O);
        double cosW = Math.cos(w), sinW = Math.sin(w);
        double cosI = Math.cos(inc);

        double x = (cosO * cosW - sinO * sinW * cosI) * xp + (-cosO * sinW - sinO * cosW * cosI) * yp;
        double y = (sinO * cosW + cosO * sinW * cosI) * xp + (-sinO * sinW + cosO * cosW * cosI) * yp;
        return new double[]{x, y};
    }

    public double calculateRawLongitude(String planetId, Instant instant) {
        double jd = toJD(instant);
        double T = (jd - 2451545.0) / 36525.0;

        double L0 = normDeg(280.46646 + 36000.76983 * T);
        double mSun = normDeg(357.52911 + 35999.05029 * T);
        double cSun = (1.914602 - 0.004817 * T) * Math.sin(mSun * DEG2RAD)
                + (0.019993 - 0.000101 * T) * Math.sin(2.0 * mSun * DEG2RAD)
                + 0.000289 * Math.sin(3.0 * mSun * DEG2RAD);
        double sunLon = normDeg(L0 + cSun);

        if ("sun".equals(planetId)) return sunLon;

        if ("moon".equals(planetId)) {
            double lp = normDeg(218.3164477 + 481267.88123421 * T);
            double D = normDeg(297.8501921 + 445267.1114034 * T);
            double Mm = normDeg(134.9633964 + 477198.8675055 * T);
            double F = normDeg(93.272095 + 483202.0175233 * T);

            double lon = lp
                    + 6.289 * Math.sin(Mm * DEG2RAD)
                    - 1.274 * Math.sin((Mm - 2.0 * D) * DEG2RAD)
                    + 0.658 * Math.sin(2.0 * D * DEG2RAD)
                    - 0.214 * Math.sin(2.0 * Mm * DEG2RAD)
                    - 0.186 * Math.sin(mSun * DEG2RAD)
                    - 0.114 * Math.sin(2.0 * F * DEG2RAD)
                    + 0.059 * Math.sin((2.0 * Mm - 2.0 * D) * DEG2RAD)
                    + 0.057 * Math.sin((Mm - 2.0 * D + mSun) * DEG2RAD);
            return normDeg(lon);
        }

        if (!ELEMENTS.containsKey(planetId)) return sunLon;
        double[] earth = helioXY("earth", T);
        double[] body = helioXY(planetId, T);
        return normDeg(Math.atan2(body[1] - earth[1], body[0] - earth[0]) * RAD2DEG);
    }

    public List<Map<String, Object>> getPlanetaryPositions(Instant instant) {
        Instant next = instant.plusSeconds(86400);
        List<Map<String, Object>> out = new ArrayList<>();
        for (PlanetDef def : PLANETS) {
            double lon1 = calculateRawLongitude(def.id(), instant);
            double lon2 = calculateRawLongitude(def.id(), next);
            double diff = lon2 - lon1;
            if (diff > 180) diff -= 360;
            if (diff < -180) diff += 360;
            boolean retro = !"sun".equals(def.id()) && !"moon".equals(def.id()) && diff < 0;

            SignMeta sign = signForLon(lon1);
            double rem = lon1 % 30.0;
            int deg = (int) Math.floor(rem);
            int min = (int) Math.floor((rem - deg) * 60.0);
            String formatted = String.format(Locale.ROOT, "%s %d° %02d'", sign.name(), deg, min);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", def.id());
            item.put("name", def.name());
            item.put("color", def.color());
            item.put("icon", def.icon());
            item.put("longitude", Math.round(lon1 * 100.0) / 100.0);
            item.put("totalDegrees", Math.round(lon1 * 100.0) / 100.0);
            item.put("isRetrograde", retro);
            item.put("retrograde", retro);
            item.put("signId", sign.id());
            item.put("sign", sign.name());
            item.put("signName", sign.name());
            item.put("element", sign.element());
            item.put("degree", deg);
            item.put("degrees", deg);
            item.put("minutes", min);
            item.put("formatted", formatted);
            out.add(item);
        }
        return out;
    }

    public Map<String, Object> getMoonPhase(Instant instant) {
        double sunLon = calculateRawLongitude("sun", instant);
        double moonLon = calculateRawLongitude("moon", instant);
        double phaseAngle = normDeg(moonLon - sunLon);
        int illumination = (int) Math.round(((1.0 - Math.cos(phaseAngle * DEG2RAD)) / 2.0) * 100.0);

        String name = "Yeni Ay";
        if (phaseAngle >= 22.5 && phaseAngle < 67.5) name = "Hilal (Büyüyen)";
        else if (phaseAngle >= 67.5 && phaseAngle < 112.5) name = "İlk Dördün";
        else if (phaseAngle >= 112.5 && phaseAngle < 157.5) name = "Şişkin Ay (Büyüyen)";
        else if (phaseAngle >= 157.5 && phaseAngle < 202.5) name = "Dolunay";
        else if (phaseAngle >= 202.5 && phaseAngle < 247.5) name = "Şişkin Ay (Küçülen)";
        else if (phaseAngle >= 247.5 && phaseAngle < 292.5) name = "Son Dördün";
        else if (phaseAngle >= 292.5 && phaseAngle < 337.5) name = "Balsamik Hilal";

        return Map.of(
                "name", name,
                "illumination", illumination,
                "phaseAngle", Math.round(phaseAngle * 10.0) / 10.0
        );
    }

    public int aspectResonancePct(double planetLon, double targetLon) {
        double d = angleDiff(planetLon, targetLon);
        double score = 68.0;
        double[][] aspects = {
                {0, 26, 22}, {120, 24, 22}, {60, 18, 18},
                {30, 8, 14}, {90, -22, 18}, {180, -18, 18}
        };
        for (double[] a : aspects) {
            double dist = Math.abs(d - a[0]);
            if (dist < a[2]) {
                score += a[1] * Math.cos((dist / a[2]) * (Math.PI / 2.0));
            }
        }
        return (int) Math.max(36, Math.min(96, Math.round(score)));
    }

    public Instant parseBirthInstant(String dateStr, String timeStr) {
        String d = (dateStr != null && dateStr.length() >= 10) ? dateStr.substring(0, 10) : "1996-05-05";
        String t = (timeStr != null && timeStr.length() >= 5) ? timeStr.substring(0, 5) : "12:00";
        try {
            LocalDate ld = LocalDate.parse(d);
            LocalTime lt = LocalTime.parse(t);
            // Türkiye saati: eski yılların yaz/kış saati farkını da hesaba katar
            return ZonedDateTime.of(ld, lt, ZoneId.of("Europe/Istanbul")).toInstant();
        } catch (Exception e) {
            return Instant.now();
        }
    }

    /**
     * Doğum anı ve şehir koordinatına (enlem/boylam) göre Yükselen burç derecesini hesaplar.
     * GMST (Greenwich Yıldız Zamanı) ve Dünya eksen eğikliği (23.4393°) formülünü kullanır.
     */
    public double calculateAscendantLon(Instant instant, double latDeg, double lonDeg) {
        double jd = toJD(instant);
        double d = jd - 2451545.0;
        double gmst = normDeg(280.46061837 + 360.98564736629 * d);
        double lst = normDeg(gmst + lonDeg) * DEG2RAD;
        double eps = 23.4393 * DEG2RAD;
        double lat = latDeg * DEG2RAD;

        double y = Math.cos(lst);
        double x = -(Math.sin(lst) * Math.cos(eps) + Math.tan(lat) * Math.sin(eps));
        return normDeg(Math.atan2(y, x) * RAD2DEG);
    }

    public Map<String, Object> calculateNatalChart(String dateStr, String timeStr, String place) {
        Instant birthInstant = parseBirthInstant(dateStr, timeStr);
        AstrolojiMotorServis.SehirKoordinat coord = motorServis.sehirKoordinatiBul(place != null ? place : "İstanbul");
        double ascLon = calculateAscendantLon(birthInstant, coord.enlem(), coord.boylam());
        SignMeta ascSign = signForLon(ascLon);
        double mcLon = normDeg(ascLon + 270.0);
        SignMeta mcSign = signForLon(mcLon);

        List<Map<String, Object>> rawPlanets = getPlanetaryPositions(birthInstant);
        List<Map<String, Object>> planets = new ArrayList<>();
        for (Map<String, Object> p : rawPlanets) {
            Map<String, Object> copy = new LinkedHashMap<>(p);
            double pLon = ((Number) p.get("longitude")).doubleValue();
            int house = ((int) Math.floor(normDeg(pLon - ascLon) / 30.0)) + 1;
            copy.put("house", house);
            planets.add(copy);
        }

        List<Map<String, Object>> houses = new ArrayList<>();
        for (int h = 1; h <= 12; h++) {
            double cusp = normDeg(ascLon + (h - 1) * 30.0);
            SignMeta hs = signForLon(cusp);
            houses.add(Map.of(
                    "house", h,
                    "longitude", Math.round(cusp * 100.0) / 100.0,
                    "signId", hs.id(),
                    "signName", hs.name(),
                    "degree", (int) Math.floor(cusp % 30.0)
            ));
        }

        List<Map<String, Object>> aspects = calculateAspects(planets, planets, true);

        Map<String, Object> chart = new LinkedHashMap<>();
        chart.put("date", dateStr != null ? dateStr : "1996-05-05");
        chart.put("time", timeStr != null ? timeStr : "12:00");
        chart.put("place", coord.ad());
        chart.put("ascendant", Map.of(
                "longitude", Math.round(ascLon * 100.0) / 100.0,
                "signId", ascSign.id(),
                "signName", ascSign.name(),
                "degree", (int) Math.floor(ascLon % 30.0)
        ));
        chart.put("midheaven", Map.of(
                "longitude", Math.round(mcLon * 100.0) / 100.0,
                "signId", mcSign.id(),
                "signName", mcSign.name(),
                "degree", (int) Math.floor(mcLon % 30.0)
        ));
        chart.put("planets", planets);
        chart.put("houses", houses);
        chart.put("aspects", aspects);
        return chart;
    }

    public List<Map<String, Object>> calculateAspects(
            List<Map<String, Object>> listA,
            List<Map<String, Object>> listB,
            boolean sameChart
    ) {
        record AspDef(double deg, double orb, String name, String symbol, String nature, String color) {}
        List<AspDef> defs = List.of(
                new AspDef(0, 7.5, "Kavuşum", "☌", "Güçlü", "#10213E"),
                new AspDef(120, 6.5, "Üçgen", "△", "Uyumlu", "#12834A"),
                new AspDef(60, 5.0, "Sekstil", "⚹", "Destekleyici", "#12834A"),
                new AspDef(90, 6.0, "Kare", "□", "Dinamik", "#D93829"),
                new AspDef(180, 6.5, "Karşıt", "☍", "Gerilimli", "#D93829")
        );

        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < listA.size(); i++) {
            int startJ = sameChart ? i + 1 : 0;
            for (int j = startJ; j < listB.size(); j++) {
                Map<String, Object> a = listA.get(i);
                Map<String, Object> b = listB.get(j);
                double diff = angleDiff(((Number) a.get("longitude")).doubleValue(), ((Number) b.get("longitude")).doubleValue());
                for (AspDef def : defs) {
                    double orb = Math.abs(diff - def.deg());
                    if (orb <= def.orb()) {
                        Map<String, Object> asp = new LinkedHashMap<>();
                        asp.put("planet1", a.get("name"));
                        asp.put("planet2", b.get("name"));
                        asp.put("aspectName", def.name());
                        asp.put("symbol", def.symbol());
                        asp.put("nature", def.nature());
                        asp.put("color", def.color());
                        asp.put("orb", Math.round(orb * 10.0) / 10.0);
                        asp.put("description", a.get("name") + " " + def.name() + " " + b.get("name"));
                        out.add(asp);
                        break;
                    }
                }
            }
        }
        out.sort(Comparator.comparingDouble(x -> ((Number) x.get("orb")).doubleValue()));
        return out.size() > 14 ? out.subList(0, 14) : out;
    }

    public Map<String, Object> calculateSynastry(List<Map<String, Object>> planetsA, List<Map<String, Object>> planetsB) {
        double sunA = lonOf(planetsA, "sun"), moonA = lonOf(planetsA, "moon"), venusA = lonOf(planetsA, "venus"), marsA = lonOf(planetsA, "mars"), mercA = lonOf(planetsA, "mercury");
        double sunB = lonOf(planetsB, "sun"), moonB = lonOf(planetsB, "moon"), venusB = lonOf(planetsB, "venus"), marsB = lonOf(planetsB, "mars"), mercB = lonOf(planetsB, "mercury");

        int love = (aspectResonancePct(venusA, moonB) + aspectResonancePct(venusB, moonA) + aspectResonancePct(sunA, moonB)) / 3;
        int passion = (aspectResonancePct(venusA, marsB) + aspectResonancePct(marsA, venusB)) / 2;
        int comm = (aspectResonancePct(mercA, mercB) + aspectResonancePct(mercA, sunB)) / 2;
        int overall = (int) Math.round(love * 0.4 + passion * 0.3 + comm * 0.3);

        List<Map<String, Object>> aspects = calculateAspects(planetsA, planetsB, false);
        return Map.of(
                "scores", Map.of("overall", overall, "love", love, "passion", passion, "communication", comm),
                "aspects", aspects
        );
    }

    public double lonOf(List<Map<String, Object>> planets, String id) {
        for (Map<String, Object> p : planets) {
            if (id.equals(p.get("id"))) return ((Number) p.get("longitude")).doubleValue();
        }
        return 0.0;
    }

    /**
     * Bir ayın yeni ay, ilk dördün, dolunay, son dördün ve Merkür retrosu tarihlerini hesaplar.
     */
    public List<Map<String, Object>> getMonthlyCalendar(int year, int month) {
        List<Map<String, Object>> events = new ArrayList<>();
        YearMonth ym = YearMonth.of(year, month);
        double prevPhase = -1;
        boolean prevMercRetro = false;

        for (int day = 1; day <= ym.lengthOfMonth(); day++) {
            Instant inst = LocalDate.of(year, month, day).atTime(12, 0).toInstant(ZoneOffset.UTC);
            double sunLon = calculateRawLongitude("sun", inst);
            double moonLon = calculateRawLongitude("moon", inst);
            double phase = normDeg(moonLon - sunLon);
            SignMeta moonSign = signForLon(moonLon);
            String dateIso = LocalDate.of(year, month, day).format(DateTimeFormatter.ISO_LOCAL_DATE);
            String ts = inst.toString();

            if (prevPhase >= 0) {
                if (prevPhase > 300 && phase < 60) {
                    events.add(calEvent("new-moon", moonSign.name() + " Burcunda Yeni Ay", dateIso, ts,
                            "Yeni bir işe başlamak için uygun bir gün.", "moon"));
                } else if (prevPhase < 90 && phase >= 90) {
                    events.add(calEvent("first-quarter", moonSign.name() + " İlk Dördün", dateIso, ts,
                            "Başladığın işte küçük pürüzler çıkabilir, devam et.", "moon"));
                } else if (prevPhase < 180 && phase >= 180) {
                    events.add(calEvent("full-moon", moonSign.name() + " Burcunda Dolunay", dateIso, ts,
                            "Duygular yoğunlaşır. Yarım kalan bir işi bitirmek için iyi bir gün.", "moon"));
                } else if (prevPhase < 270 && phase >= 270) {
                    events.add(calEvent("last-quarter", moonSign.name() + " Son Dördün", dateIso, ts,
                            "Yavaşla, dinlen, eldeki işleri toparla.", "moon"));
                }
            }
            prevPhase = phase;

            // Merkür'ün yön değiştirdiği günü bul
            double m1 = calculateRawLongitude("mercury", inst);
            double m2 = calculateRawLongitude("mercury", inst.plusSeconds(86400));
            double md = m2 - m1;
            if (md > 180) md -= 360;
            if (md < -180) md += 360;
            boolean mercRetro = md < 0;
            if (day > 1 && mercRetro != prevMercRetro) {
                SignMeta ms = signForLon(m1);
                events.add(calEvent(
                        mercRetro ? "mercury-retro-start" : "mercury-retro-end",
                        mercRetro ? "Merkür Retrosu Başlıyor (" + ms.name() + ")" : "Merkür İleri Harekete Geçiyor (" + ms.name() + ")",
                        dateIso, ts,
                        mercRetro
                                ? "Mesajları, seyahat planlarını ve sözleşmeleri iki kez kontrol et."
                                : "Bekleyen görüşmeler ve kararlar netleşmeye başlar.",
                        "retro"
                ));
            }
            prevMercRetro = mercRetro;
        }
        return events;
    }

    private Map<String, Object> calEvent(String id, String title, String date, String ts, String desc, String cat) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("title", title);
        m.put("date", date);
        m.put("timestamp", ts);
        m.put("desc", desc);
        m.put("category", cat);
        return m;
    }
}
