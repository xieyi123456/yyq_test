package com.webox.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webox.common.ApiException;
import com.webox.common.JsonUtil;
import com.webox.menu.MenuDtos.MenuDish;
import com.webox.menu.MenuService;
import com.webox.order.OrderItemRepository;
import com.webox.realtime.SseHub;
import com.webox.user.Preference;
import com.webox.user.PreferenceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI dining assistant (PRD 5.2). Talks to any OpenAI-compatible chat
 * completion endpoint (OpenAI / DeepSeek / Zhipu / local Ollama...), streams
 * tokens to the browser over SSE, and finally emits structured picks that the
 * client renders as dish cards with add-to-cart.
 *
 * Candidate context: today's available dishes (sold-out excluded), the user's
 * allergens (dishes containing them excluded entirely), and dishes the user
 * ordered in the last 7 days (excluded to avoid repeats).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiService {

    @Value("${llm.api-key}")
    private String apiKey;
    @Value("${llm.base-url}")
    private String baseUrl;
    @Value("${llm.model}")
    private String model;
    @Value("${llm.timeout-seconds:60}")
    private int timeoutSeconds;

    private final MenuService menuService;
    private final PreferenceRepository preferences;
    private final OrderItemRepository orderItems;

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    private static final Pattern JSON_BLOCK = Pattern.compile("\\{.*\\}", Pattern.DOTALL);

    /**
     * Streams the recommendation as SSE events (delta / done / error) straight to the
     * servlet response writer - synchronous write keeps the chunked framing clean.
     */
    public void streamRecommendation(Long uid, String query, java.io.PrintWriter out) {
        if (apiKey == null || apiKey.isBlank()) {
            send(out, "error", Map.of("message",
                    "AI assistant is not configured. Please set the LLM_API_KEY environment variable and restart the backend."));
            return;
        }
        try {
            List<MenuDish> candidates = candidates(uid);
            if (candidates.isEmpty()) {
                send(out, "done", Map.of("dishes", List.of(), "text", "No dishes are available for today."));
                return;
            }
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl.replaceAll("/$", "") + "/chat/completions"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .POST(HttpRequest.BodyPublishers.ofString(buildBody(query, candidates, profileLine(uid))))
                    .build();

            StringBuilder full = new StringBuilder();
            HttpResponse<java.io.InputStream> resp = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() != 200) {
                String body = new String(resp.body().readAllBytes());
                log.warn("LLM call failed: {} {}", resp.statusCode(), truncate(body));
                send(out, "error", Map.of("message", "AI service returned an error (" + resp.statusCode() + "). Check LLM_API_KEY / model settings."));
                return;
            }
            try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(resp.body()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) continue;
                    String data = line.substring(5).trim();
                    if (data.equals("[DONE]")) break;
                    try {
                        JsonNode node = mapper.readTree(data);
                        String delta = node.path("choices").path(0).path("delta").path("content").asText("");
                        if (!delta.isEmpty()) {
                            full.append(delta);
                            send(out, "delta", Map.of("text", delta));
                        }
                    } catch (Exception ignored) { /* skip malformed chunk */ }
                }
            }
            emitPicks(out, full.toString(), candidates);
        } catch (Exception e) {
            log.warn("AI recommendation failed", e);
            send(out, "error", Map.of("message", "AI assistant is temporarily unavailable. Please try again."));
        }
    }

    /** Visible dishes: in today's menu, not sold out, no flagged allergens, not ordered in the last 7 days. */
    public List<MenuDish> candidates(Long uid) {
        LocalDate today = LocalDate.now();
        Preference p = preferences.findById(uid).orElse(null);
        List<String> flagged = p == null ? List.of() : JsonUtil.readList(p.getAllergensJson());
        Set<String> recent = new HashSet<>(orderItems.recentDishNames(uid, today.minusDays(7)));
        return menuService.dayMenu(today).stream()
                .filter(d -> !d.soldOut())
                .filter(d -> d.allergens().stream().noneMatch(flagged::contains))
                .filter(d -> !recent.contains(d.name()))
                .toList();
    }

    /** Employee preference profile injected into the LLM context (PRD 5.2). */
    public String profileLine(Long uid) {
        Preference p = preferences.findById(uid).orElse(null);
        if (p == null) return "";
        StringBuilder s = new StringBuilder();
        List<String> cats = JsonUtil.readList(p.getPreferredCategoriesJson());
        if (!cats.isEmpty()) s.append("Preferred cuisines: ").append(String.join(", ", cats)).append(". ");
        if (p.getSpicePreference() != null) s.append("Spice tolerance: ").append(p.getSpicePreference()).append(". ");
        if (p.getTastePreference() != null) s.append("Taste intensity: ").append(p.getTastePreference()).append(". ");
        if (p.getBudgetMinCents() != null && p.getBudgetMaxCents() != null)
            s.append("Budget per meal: ¥").append(p.getBudgetMinCents() / 100.0)
             .append("-").append(p.getBudgetMaxCents() / 100.0).append(". ");
        return s.isEmpty() ? "" : "Employee preferences: " + s;
    }

    private String buildBody(String query, List<MenuDish> candidates, String profileLine) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("Today's menu (id | name | price CNY | category | protein | allergens | spice | stock):\n");
        for (MenuDish d : candidates) {
            sb.append(d.id()).append(" | ").append(d.name()).append(" | ").append(d.priceCents() / 100.0)
              .append(" | ").append(d.category()).append(" | ").append(d.protein() == null ? "None" : d.protein())
              .append(" | ").append(d.allergens().isEmpty() ? "None" : String.join(",", d.allergens()))
              .append(" | ").append(d.spiceLevel()).append(" | ").append(d.stock()).append('\n');
        }
        String systemPrompt = "You are the WeBox dining assistant for a corporate canteen. Recommend 3-5 dishes from the menu for the employee. "
                + "Personalize using their preferences if provided. Reply ONLY with a JSON object, no markdown, "
                + "exactly in this shape: {\"picks\":[{\"dishId\":123,\"reason\":\"...\"}]}. "
                + "Reasons must be short (max 30 words), friendly, in English, and explain WHY this dish fits the request.";
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("stream", true);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content",
                        (profileLine == null || profileLine.isEmpty() ? "" : profileLine + "\n")
                        + "Menu:\n" + sb + "\nMy request: " + query)));
        return mapper.writeValueAsString(body);
    }

    private void emitPicks(java.io.PrintWriter out, String text, List<MenuDish> candidates) {
        try {
            Matcher m = JSON_BLOCK.matcher(text);
            if (!m.find()) throw new IllegalStateException("No JSON in LLM output");
            JsonNode root = mapper.readTree(m.group());
            Map<Long, String> picks = new LinkedHashMap<>();
            for (JsonNode pick : root.path("picks")) picks.put(pick.path("dishId").asLong(), pick.path("reason").asText(""));
            Map<Long, MenuDish> byId = new HashMap<>();
            for (MenuDish d : candidates) byId.put(d.id(), d);
            List<Map<String, Object>> dishes = new ArrayList<>();
            for (Map.Entry<Long, String> e : picks.entrySet()) {
                MenuDish d = byId.get(e.getKey());
                if (d == null) continue;
                dishes.add(Map.of("dish", d, "reason", e.getValue()));
            }
            send(out, "done", Map.of("dishes", dishes));
        } catch (Exception e) {
            log.warn("Failed to parse LLM output: {}", truncate(text));
            send(out, "error", Map.of("message", "Could not understand the AI reply. Please try again."));
        }
    }

    private void send(java.io.PrintWriter out, String event, Object payload) {
        try {
            out.write("event:" + event + "\ndata:" + mapper.writeValueAsString(payload) + "\n\n");
            out.flush();
        } catch (Exception ignored) { }
    }

    private String truncate(String s) { return s.length() > 300 ? s.substring(0, 300) : s; }
}
