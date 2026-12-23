package live.tomato;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import live.tomato.dispatch.DispatchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Needs Docker: starts PostgreSQL 17 and Redis 7, then drives the real application over HTTP. Run with `mvn test`. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "jwt.secret=test-secret-test-secret-test-secret-123", "payment.webhook-secret=whsec_aiopen_r2_test", "eval.enabled=true"})
@Testcontainers
@SuppressWarnings({"unchecked", "rawtypes"})
class DispatchIT {
    @Container static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:17");
    @Container static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", pg::getJdbcUrl);
        r.add("spring.datasource.username", pg::getUsername);
        r.add("spring.datasource.password", pg::getPassword);
        r.add("spring.data.redis.host", redis::getHost);
        r.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired TestRestTemplate http;
    @Autowired DispatchService dispatch;
    @Autowired JdbcTemplate db;

    ResponseEntity<Map> send(HttpMethod method, String path, String token, Object body, String idempotencyKey) {
        var h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        if (idempotencyKey != null) h.set("Idempotency-Key", idempotencyKey);
        return http.exchange(path, method, new HttpEntity<>(body, h), Map.class);
    }

    ResponseEntity<Map> webhook(String body, String secret) throws Exception {
        long t = System.currentTimeMillis() / 1000;
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        var h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Signature", "t=" + t + ",v1=" + HexFormat.of().formatHex(mac.doFinal((t + "." + body).getBytes(StandardCharsets.UTF_8))));
        return http.exchange("/api/payments/webhook", HttpMethod.POST, new HttpEntity<>(body, h), Map.class);
    }

    Map<String, Object> actors(int riders, int capacity) {
        return send(HttpMethod.POST, "/api/eval/actors", null, Map.of("riders", riders, "restaurants", 1, "customers", 1,
                "near", Map.of("lat", 28.6139, "lng", 77.209), "rider_capacity", capacity), null).getBody();
    }

    @Test
    void customerToDeliveryJourney() throws Exception {
        var a = actors(2, 2);
        var riders = (List<Map<String, Object>>) a.get("riders");
        var shop = ((List<Map<String, Object>>) a.get("restaurants")).get(0);
        var customer = ((List<Map<String, Object>>) a.get("customers")).get(0);
        var order = send(HttpMethod.POST, "/api/orders", (String) customer.get("token"), Map.of("restaurant_id", shop.get("id"), "total", 100,
                "destination", Map.of("lat", 28.6139, "lng", 77.209)), UUID.randomUUID().toString()).getBody();
        String id = (String) order.get("id");
        assertEquals("PLACED", order.get("status"));

        String event = "{\"id\":\"evt_" + id + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"" + id + "\",\"amount\":100}}";
        assertEquals(HttpStatus.UNAUTHORIZED, webhook(event, "wrong-secret").getStatusCode());
        assertEquals(HttpStatus.CONFLICT, send(HttpMethod.POST, "/api/orders/" + id + "/status", (String) shop.get("token"), Map.of("status", "READY"), null).getStatusCode());
        assertEquals("ACCEPTED", webhook(event, "whsec_aiopen_r2_test").getBody().get("result"));
        assertEquals("DUPLICATE", webhook(event, "whsec_aiopen_r2_test").getBody().get("result"));
        assertEquals(HttpStatus.OK, send(HttpMethod.POST, "/api/orders/" + id + "/status", (String) shop.get("token"), Map.of("status", "READY"), null).getStatusCode());

        Map<String, Object> winner = null;
        for (int i = 0; i < 20 && winner == null; i++) {
            for (var r : riders) {
                var offers = (List<Map<String, Object>>) send(HttpMethod.GET, "/api/riders/" + r.get("id") + "/offers", (String) r.get("token"), null, null).getBody().get("offers");
                for (var o : offers) if (id.equals(o.get("order_id"))
                        && send(HttpMethod.POST, "/api/riders/" + r.get("id") + "/offers/" + o.get("offer_id") + "/accept", (String) r.get("token"), Map.of(), null).getStatusCode() == HttpStatus.OK) winner = r;
            }
            if (winner == null) Thread.sleep(1000);
        }
        assertNotNull(winner, "an offer should arrive within 20 s");
        for (String s : List.of("PICKED_UP", "DELIVERED"))
            assertEquals(s, send(HttpMethod.POST, "/api/orders/" + id + "/status", (String) winner.get("token"), Map.of("status", s), null).getBody().get("status"));
        assertEquals(0, db.queryForObject("select active_load from riders where id=?", Integer.class, Long.parseLong((String) winner.get("id"))));
    }

    @Test
    void parallelAcceptsNeverExceedCapacity() throws Exception {
        db.update("insert into riders(id,capacity) values(900001,2)");
        for (int i = 1; i <= 10; i++) {
            db.update("insert into orders(id,status,total) values(?,'READY',100)", 910000 + i);
            db.update("insert into rider_offers(id,order_id,rider_id,expires_at) values(?,?,900001,now()+interval '30 seconds')", 920000 + i, 910000 + i);
        }
        var pool = Executors.newFixedThreadPool(10);
        var results = new ArrayList<Future<Boolean>>();
        for (int i = 1; i <= 10; i++) { int n = i; results.add(pool.submit(() -> dispatch.accept(910000 + n, 920000 + n, 900001))); }
        long accepted = 0;
        for (var f : results) if (f.get()) accepted++;
        pool.shutdown();
        assertEquals(2, accepted);
        assertEquals(2, db.queryForObject("select active_load from riders where id=900001", Integer.class));
        assertEquals(2, db.queryForObject("select count(*) from rider_assignments where rider_id=900001", Integer.class));
    }

    @Test
    void expiredOfferCannotBeAcceptedAndRejectedOfferMovesOn() {
        db.update("insert into riders(id,capacity) values(900002,2),(900003,2)");
        db.update("insert into orders(id,status,total) values(930001,'READY',100),(930002,'READY',100)");
        db.update("insert into rider_offers(id,order_id,rider_id,expires_at) values(940001,930001,900002,now()-interval '1 second')");
        assertFalse(dispatch.accept(930001, 940001, 900002));
        db.update("insert into rider_offers(id,order_id,rider_id,expires_at) values(940002,930002,900002,now()+interval '30 seconds')");
        assertTrue(dispatch.reject(940002, 900002));
        assertTrue(dispatch.offer(930002, List.of(900002L, 900003L)).isPresent());
        assertEquals(900003, db.queryForObject("select rider_id from rider_offers where order_id=930002 and status='PENDING'", Integer.class));
    }
}
