package live.tomato.support;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Tools are bound to one already-authorised order, so the model cannot ask for another. */
public final class SupportAgent {
    public static final List<String> TOOLS = List.of("get_order_status", "get_rider_location", "get_eta", "get_order_history", "analyze_delay");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)?");

    public record Answer(String text, String source) {}

    public static long parseId(String id) {
        if (id == null || !id.matches("[1-9]\\d{0,17}")) throw new IllegalArgumentException("invalid order id");
        return Long.parseLong(id);
    }

    public static String classify(String status, long minutes, boolean hasRider, long freeRiders, String issue) {
        if ("DELIVERED".equals(status) || "CANCELLED".equals(status)) return "NONE";
        if ("CUSTOMER_ADDRESS".equals(issue) || "TRAFFIC".equals(issue)) return issue;
        if ("PLACED".equals(status)) return minutes >= 5 ? "PAYMENT_ISSUE" : "NONE";
        if ("ACCEPTED".equals(status)) return minutes >= 20 ? "RESTAURANT_DELAY" : "NONE";
        if ("READY".equals(status) && minutes >= 2) return hasRider ? "PICKUP_DELAY" : freeRiders == 0 ? "RIDER_UNAVAILABLE" : "DISPATCH_DELAY";
        if ("PICKED_UP".equals(status) && minutes >= 30) return "UNKNOWN";
        return "NONE";
    }

    /** llm may be null. Any failure or unsupported claim falls back to a fixed template. */
    public static Answer answer(String question, Function<String, Map<String, Object>> tools, Function<ObjectNode, JsonNode> llm) {
        if (llm != null) try {
            var request = JSON.createObjectNode().put("max_tokens", 400)
                    .put("system", "Answer a food delivery customer using only tool results. Call get_order_status first. If a value is null or missing, say it is unavailable. Never guess.");
            var defs = request.putArray("tools");
            for (String name : TOOLS) defs.addObject().put("name", name).put("description", name.replace('_', ' '))
                    .putObject("input_schema").put("type", "object").putObject("properties");
            var messages = request.putArray("messages");
            messages.addObject().put("role", "user").put("content", question);
            var seen = new StringBuilder();
            String status = null;
            for (int round = 0; round < 5; round++) {
                JsonNode content = llm.apply(request.deepCopy()).required("content");
                var results = JSON.createArrayNode();
                var text = new StringBuilder();
                for (JsonNode block : content) {
                    if ("text".equals(block.path("type").asText())) text.append(block.path("text").asText());
                    if (!"tool_use".equals(block.path("type").asText())) continue;
                    String name = block.required("name").asText();
                    if (!TOOLS.contains(name)) throw new IllegalStateException("unknown tool");
                    var data = tools.apply(name);
                    if (name.equals("get_order_status")) status = (String) data.get("status");
                    String result = JSON.writeValueAsString(data);
                    seen.append(result).append(' ');
                    results.addObject().put("type", "tool_result").put("tool_use_id", block.required("id").asText()).put("content", result);
                }
                if (results.isEmpty()) {
                    if (status != null && grounded(text.toString(), status, seen.toString())) return new Answer(text.toString(), "llm");
                    break;
                }
                messages.addObject().put("role", "assistant").set("content", content);
                messages.addObject().put("role", "user").set("content", results);
            }
        } catch (Exception e) { /* fall through to the template */ }
        var s = tools.apply("get_order_status");
        if (s.get("status") == null) return new Answer("Order information is unavailable.", "fallback");
        var eta = tools.apply("get_eta").get("eta_minutes");
        var reason = tools.apply("analyze_delay").get("delay_reason");
        return new Answer("Your order is " + s.get("status") + ". "
                + (eta == null ? "An ETA is unavailable." : "Estimated arrival: " + eta + " minutes.")
                + (reason == null || "NONE".equals(reason) ? "" : " Delay reason: " + reason + "."), "fallback");
    }

    /** Conservative check: no unseen numbers and no status that is not the current one. */
    static boolean grounded(String text, String status, String seen) {
        if (text.isBlank()) return false;
        var known = NUMBER.matcher(seen).results().map(m -> m.group()).collect(java.util.stream.Collectors.toSet());
        if (!NUMBER.matcher(text).results().allMatch(m -> known.contains(m.group()))) return false;
        String t = text.toLowerCase(Locale.ROOT).replace('_', ' ');
        for (String other : List.of("delivered", "picked up", "cancelled", "on the way", "out for delivery"))
            if (t.contains(other) && !(status.toLowerCase(Locale.ROOT).replace('_', ' ').equals(other)
                    || (status.equals("PICKED_UP") && (other.startsWith("on") || other.startsWith("out"))))) return false;
        return true;
    }

    public static Function<ObjectNode, JsonNode> http(String baseUrl, String key, String model) {
        if (key == null || key.isBlank()) return null;
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        return body -> {
            try {
                var request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/messages")).timeout(Duration.ofSeconds(15))
                        .header("x-api-key", key).header("anthropic-version", "2023-06-01").header("content-type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.put("model", model).toString())).build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) throw new IllegalStateException("LLM " + response.statusCode());
                return JSON.readTree(response.body());
            } catch (Exception e) { throw new IllegalStateException("LLM unavailable", e); }
        };
    }
}
