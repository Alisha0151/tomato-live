import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.util.function.Function;
import live.tomato.support.SupportAgent;

public class SupportCheck {
    static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); System.out.println("PASS " + name); }
    static JsonNode json(String s) { try { return new ObjectMapper().readTree(s); } catch (Exception e) { throw new RuntimeException(e); } }
    public static void main(String[] args) {
        var called = new ArrayList<String>();
        Function<String, Map<String, Object>> tools = n -> { called.add(n);
            return n.equals("get_order_status") ? Map.of("status", "READY") : n.equals("analyze_delay") ? Map.of("delay_reason", "DISPATCH_DELAY") : Map.of(); };
        String use = "{\"content\":[{\"type\":\"tool_use\",\"id\":\"1\",\"name\":\"get_order_status\",\"input\":{}}]}";
        for (var c : new String[][] {{"Your order is READY.", "llm"}, {"Arriving in 7 minutes.", "fallback"}, {"It was delivered.", "fallback"}}) {
            var replies = new ArrayDeque<>(List.of(json(use), json("{\"content\":[{\"type\":\"text\",\"text\":\"" + c[0] + "\"}]}")));
            check(SupportAgent.answer("where?", tools, r -> replies.poll()).source().equals(c[1]), c[0] + " -> " + c[1]);
        }
        check(called.contains("get_order_status"), "tool call reaches order data");
        check(SupportAgent.answer("where?", tools, r -> { throw new IllegalStateException(); }).text().contains("ETA is unavailable"), "LLM down uses fallback");
        check(SupportAgent.answer("where?", tools, null).source().equals("fallback"), "no API key uses fallback");
        check(SupportAgent.answer("where?", n -> Map.of(), null).text().equals("Order information is unavailable."), "missing order data");
        for (String bad : new String[] {null, "abc", "-1", "0", "99999999999999999999"}) {
            try { SupportAgent.parseId(bad); throw new AssertionError("accepted " + bad); } catch (IllegalArgumentException e) { System.out.println("PASS rejects id " + bad); }
        }
        check(SupportAgent.classify("PLACED", 9, false, 1, null).equals("PAYMENT_ISSUE"), "payment");
        check(SupportAgent.classify("ACCEPTED", 25, false, 1, null).equals("RESTAURANT_DELAY"), "restaurant");
        check(SupportAgent.classify("READY", 3, false, 0, null).equals("RIDER_UNAVAILABLE"), "rider");
        check(SupportAgent.classify("PICKED_UP", 5, true, 1, "TRAFFIC").equals("TRAFFIC"), "traffic");
        check(SupportAgent.classify("PICKED_UP", 5, true, 1, "CUSTOMER_ADDRESS").equals("CUSTOMER_ADDRESS"), "address");
    }
}
