package live.tomato.payment;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;
import live.tomato.api.Auth;
import live.tomato.shop.Shop;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/payments")
public class WebhookController {
    private final DataSource ds;
    private final Auth auth;
    private final String secret;
    private final boolean mock;

    public WebhookController(DataSource ds, Auth auth, @Value("${payment.webhook-secret}") String secret, @Value("${eval.enabled}") boolean mock) {
        if (secret.isBlank()) throw new IllegalStateException("PAYMENT_WEBHOOK_SECRET is required");
        this.ds = ds; this.auth = auth; this.secret = secret; this.mock = mock;
    }

    @PostMapping("/webhook")
    public Map<String, Object> receive(@RequestHeader(value = "X-Signature", required = false) String signature, @RequestBody byte[] raw) {
        var result = Shop.tx(ds, c -> {
            var r = Shop.webhook(c, signature, raw, secret, Instant.now().getEpochSecond());
            switch (r) {
                case BAD_SIGNATURE -> throw fail(HttpStatus.UNAUTHORIZED, "invalid signature");
                case INVALID, AMOUNT_MISMATCH -> throw fail(HttpStatus.BAD_REQUEST, r.name());
                case NOT_FOUND -> throw fail(HttpStatus.NOT_FOUND, "order not found");
                default -> { return r; }
            }
        });
        return Map.of("result", result.name(), "duplicate", result == Shop.Result.DUPLICATE);
    }

    @PostMapping("/initiate")
    Object initiate(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Map<String, String> b) {
        var u = auth.require(h, "CUSTOMER");
        long order = Long.parseLong(b.get("order_id"));
        return Shop.tx(ds, c -> { own(c, order, u.id()); return Shop.initiate(c, order); });
    }

    /** Stand-in for the provider (eval flag only): signs an event and sends it through the real webhook. */
    @PostMapping("/mock/{payment}")
    Object provider(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String payment, @RequestParam boolean success) throws Exception {
        if (!mock) throw fail(HttpStatus.NOT_FOUND, "not found");
        var u = auth.require(h, "CUSTOMER");
        String body = Shop.tx(ds, c -> {
            var order = (Long) Shop.one(c, "select order_id from payments where id=?", payment);
            if (order == null) throw fail(HttpStatus.NOT_FOUND, "payment not found");
            own(c, order, u.id());
            return "{\"id\":\"evt_" + UUID.randomUUID() + "\",\"type\":\"payment." + (success ? "succeeded" : "failed") + "\",\"data\":{\"order_id\":\"" + order
                    + "\",\"amount\":" + Shop.one(c, "select amount from payments where id=?", payment) + "}}";
        });
        long t = Instant.now().getEpochSecond();
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = "t=" + t + ",v1=" + HexFormat.of().formatHex(mac.doFinal((t + "." + body).getBytes(StandardCharsets.UTF_8)));
        return receive(sig, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void own(java.sql.Connection c, long order, long customer) throws java.sql.SQLException {
        if (Shop.one(c, "select 1 from orders where id=? and customer_id=?", order, customer) == null) throw fail(HttpStatus.NOT_FOUND, "order not found");
    }
    private static ResponseStatusException fail(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
}
