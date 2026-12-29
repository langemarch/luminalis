package com.luminalis.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Google Gemini REST API iletişim servisi.
 * Harici SDK gerektirmeden Java'nın yerleşik HttpClient sınıfıyla JSON istek atar.
 * Metin yorumlarının yanında kahve falı için Base64 fotoğraf (Vision) analizi yapar;
 * yoğunluk (429/5xx) durumunda otomatik olarak yedek modele geçer.
 */
@Service
public class YapayZekaServis {

    private static final Logger log = LoggerFactory.getLogger(YapayZekaServis.class);

    public static final String DEFAULT_SYSTEM_PROMPT =
            "Luminalis sitesinde astroloji, tarot ve fal yorumu yazıyorsun. "
                    + "Tanıdığın birine anlatır gibi, günlük ve sade Türkçe ile yaz. Kısa cümleler kur, imlaya dikkat et. "
                    + "Günlük hayattan somut şeyler söyle: iş, okul, aile, para, dinlenme, konuşulacak biri gibi. "
                    + "Süslü ve kalıp sözler kullanma. Şunları yazma: fısıldıyor, dans ediyor, kucakla, ışığın, içsel, enerji, "
                    + "yolculuk, evren, derinlik, dönüşüm, farkındalık, unutma ki, adeta, sevgili. "
                    + "Korkutma, kesin gelecek tahmini yapma, sağlık veya yatırım tavsiyesi verme. "
                    + "Yapay zekâ olup olmadığın sorulursa dürüstçe söyle. "
                    + "Emoji, başlık (#), kalın yazı (**), madde işareti ve uzun tire kullanma; düz paragraf yaz.";

    private final String apiKey;
    private final String primaryModel;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public YapayZekaServis(
            @Value("${luminalis.gemini.api-key:}") String configuredKey,
            @Value("${luminalis.gemini.model:gemini-flash-lite-latest}") String primaryModel,
            ObjectMapper objectMapper
    ) {
        String envKey = System.getenv("GEMINI_API_KEY");
        this.apiKey = (configuredKey != null && !configuredKey.isBlank())
                ? configuredKey.trim()
                : (envKey != null ? envKey.trim() : "");
        this.primaryModel = (primaryModel != null && !primaryModel.isBlank())
                ? primaryModel.trim()
                : "gemini-flash-lite-latest";
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public boolean isGeminiActive() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String getPrimaryModel() {
        return primaryModel;
    }

    public Optional<String> generateText(String prompt, String systemInstruction, int maxTokens) {
        if (!isGeminiActive()) {
            log.warn("GEMINI_API_KEY tanimli degil; Gemini cagrisi atlandi.");
            return Optional.empty();
        }
        List<String> models = new ArrayList<>();
        models.add(primaryModel);
        for (String fb : List.of("gemini-flash-lite-latest", "gemini-flash-latest")) {
            if (!models.contains(fb)) models.add(fb);
        }

        String sys = (systemInstruction != null && !systemInstruction.isBlank())
                ? systemInstruction
                : DEFAULT_SYSTEM_PROMPT;

        for (String model : models) {
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    Map<String, Object> payload = new LinkedHashMap<>();
                    payload.put("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))));
                    payload.put("systemInstruction", Map.of("parts", List.of(Map.of("text", sys))));
                    payload.put("generationConfig", Map.of(
                            "temperature", 0.72,
                            "maxOutputTokens", maxTokens
                    ));

                    String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                            + model + ":generateContent?key=" + apiKey;

                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(url))
                            .timeout(Duration.ofSeconds(35))
                            .header("Content-Type", "application/json; charset=UTF-8")
                            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                            .build();

                    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                    if (response.statusCode() == 200) {
                        String text = extractCandidateText(response.body());
                        if (text != null && !text.isBlank()) {
                            return Optional.of(text.trim());
                        }
                    } else {
                        log.warn("Gemini ({}) attempt {} HTTP {}", model, attempt + 1, response.statusCode());
                        if (response.statusCode() == 429 || response.statusCode() >= 500) {
                            Thread.sleep(900);
                            continue;
                        }
                        break;
                    }
                } catch (Exception e) {
                    log.warn("Gemini ({}) hatasi: {}", model, e.getMessage());
                }
                break;
            }
        }
        return Optional.empty();
    }

    public Optional<String> analyzeCoffeeVision(
            String cupBase64,
            String cupMime,
            String saucerBase64,
            String saucerMime,
            String notes
    ) {
        if (!isGeminiActive() || cupBase64 == null || cupBase64.isBlank()) {
            return Optional.empty();
        }
        boolean hasSaucer = saucerBase64 != null && !saucerBase64.isBlank();
        String safeCupMime = normalizeMime(cupMime);
        String safeSaucerMime = normalizeMime(saucerMime);
        String cleanNotes = (notes != null && !notes.isBlank()) ? notes.trim() : "Yok";

        String prompt = hasSaucer
                ? "Sana iki fotoğraf gönderildi: 1. fotoğraf kahve fincanının iç yüzeyi, 2. fotoğraf ise kahve tabağıdır. "
                  + "Eğer ilk görüntüde kahve telvesi bulunan bir fincanın içi net görünmüyorsa yalnızca INVALID_IMAGE yaz. "
                  + "Görünüyorsa önce fincandaki gerçekten seçebildiğin şekilleri (yakın dönem, dış dünya ve fırsatlar), "
                  + "ardından tabaktaki izleri (kalp, hane ve niyetin sonucu) birlikte yorumla; "
                  + "belirsiz şekilleri kesinmiş gibi anlatma. Günlük, sade Türkçe ve kısa paragraflarla yaz; "
                  + "markdown başlığı (#), kalın yazı (**) veya madde işareti kullanma. "
                  + "Kesin gelecek tahmini, sağlık veya finans tavsiyesi verme. Kullanıcının ek notu: " + cleanNotes
                : "Bu görüntünün içinde kahve telvesi bulunan bir fincanın iç yüzeyi veya tabağı net görünmüyorsa "
                  + "yalnızca INVALID_IMAGE yaz. Görünüyorsa yalnızca gerçekten seçebildiğin şekilleri ve konumlarını "
                  + "betimle; belirsiz şekilleri kesinmiş gibi anlatma. Sonra bunların geleneksel sembolik yorumunu "
                  + "günlük, sade Türkçe ve kısa paragraflarla yaz; markdown başlığı (#) veya kalın yazı (**) kullanma. "
                  + "Kesin gelecek tahmini, sağlık veya finans tavsiyesi verme. Kullanıcının ek notu: " + cleanNotes;

        List<String> models = new ArrayList<>();
        models.add(primaryModel);
        for (String fb : List.of("gemini-flash-lite-latest", "gemini-flash-latest")) {
            if (!models.contains(fb)) models.add(fb);
        }

        for (String model : models) {
            try {
                List<Map<String, Object>> parts = new ArrayList<>();
                parts.add(Map.of("inline_data", Map.of("mime_type", safeCupMime, "data", cupBase64)));
                if (hasSaucer) {
                    parts.add(Map.of("inline_data", Map.of("mime_type", safeSaucerMime, "data", saucerBase64)));
                }
                parts.add(Map.of("text", prompt));

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("contents", List.of(Map.of("parts", parts)));
                payload.put("generationConfig", Map.of("temperature", 0.5, "maxOutputTokens", 1000));

                String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                        + model + ":generateContent?key=" + apiKey;

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(40))
                        .header("Content-Type", "application/json; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() == 200) {
                    String text = extractCandidateText(response.body());
                    if (text != null && !text.isBlank()) {
                        return Optional.of(text.trim());
                    }
                } else {
                    log.warn("Gemini Vision ({}) HTTP {}", model, response.statusCode());
                    if (response.statusCode() != 404 && response.statusCode() != 429 && response.statusCode() < 500) {
                        break;
                    }
                }
            } catch (Exception e) {
                log.warn("Gemini Vision ({}) hatasi: {}", model, e.getMessage());
            }
        }
        return Optional.empty();
    }

    /**
     * Backward-compatible helper used by existing controllers.
     */
    public Map<String, Object> callGenerate(Map<String, Object> body) {
        String prompt = String.valueOf(body.getOrDefault("prompt",
                body.getOrDefault("message", "Bugünü kısaca yorumla.")));
        Optional<String> ai = generateText(prompt, DEFAULT_SYSTEM_PROMPT, 950);
        if (ai.isPresent()) {
            return Map.of("interpretation", ai.get(), "text", ai.get(), "source", "gemini");
        }
        String fallback = "Şu an cevap veremiyorum. Biraz sonra tekrar yazar mısın?";
        return Map.of("interpretation", fallback, "text", fallback, "source", "spring-fallback");
    }

    /**
     * Backward-compatible vision helper.
     */
    public Map<String, Object> callCoffeeVision(Map<String, Object> body) {
        String cup = body.get("imageBase64") != null ? String.valueOf(body.get("imageBase64")) : null;
        String cupMime = body.get("mimeType") != null ? String.valueOf(body.get("mimeType")) : "image/jpeg";
        String saucer = body.get("saucerImageBase64") != null ? String.valueOf(body.get("saucerImageBase64")) : null;
        String saucerMime = body.get("saucerMimeType") != null ? String.valueOf(body.get("saucerMimeType")) : "image/jpeg";
        String notes = body.get("notes") != null ? String.valueOf(body.get("notes")) : null;

        Optional<String> res = analyzeCoffeeVision(cup, cupMime, saucer, saucerMime, notes);
        if (res.isPresent()) {
            return Map.of("interpretation", res.get(), "text", res.get(), "source", "gemini-vision");
        }
        return Map.of(
                "interpretation", "Fincanınızda ferah bir yol ve haber getiren kuş figürleri seçiliyor; yakın dönemde içinizi rahatlatacak bir gelişme bekleniyor.",
                "text", "Fincanınızda ferah bir yol ve haber getiren kuş figürleri seçiliyor.",
                "source", "spring-fallback"
        );
    }

    private String normalizeMime(String mime) {
        if ("image/png".equalsIgnoreCase(mime)) return "image/png";
        if ("image/webp".equalsIgnoreCase(mime)) return "image/webp";
        return "image/jpeg";
    }

    private String extractCandidateText(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode candidates = root.path("candidates");
            if (candidates.isArray() && !candidates.isEmpty()) {
                JsonNode parts = candidates.get(0).path("content").path("parts");
                if (parts.isArray()) {
                    StringBuilder sb = new StringBuilder();
                    for (JsonNode p : parts) {
                        if (p.has("text")) sb.append(p.get("text").asText());
                    }
                    return sb.toString();
                }
            }
        } catch (Exception e) {
            log.warn("Gemini JSON ayristirma hatasi: {}", e.getMessage());
        }
        return null;
    }
}
