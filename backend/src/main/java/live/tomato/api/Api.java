package live.tomato.api;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import live.tomato.dispatch.DispatchService;
import live.tomato.support.SupportAgent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
public class Api {
    private static final String GEO = "riders", QUEUE = "dispatch";
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final StringRedisTemplate redis;
    private final DispatchService dispatch;
    private final Auth auth;
    private final boolean eval;
    private java.util.function.Function<com.fasterxml.jackson.databind.node.ObjectNode, JsonNode> llm;
    @org.springframework.beans.factory.annotation.Autowired
    void configureLlm(@Value("${llm.api-key:}") String key, @Value("${llm.base-url:https://api.anthropic.com}") String url, @Value("${llm.model:claude-haiku-5-5}") String model) {
        llm = SupportAgent.http(url, key, model);
    }
    @Value("${rider.fee:40}")
    private int riderFee;
    @Value("${surge.max:3}")
    private double surgeMax;
    private final Map<SseEmitter, Long> streams = new ConcurrentHashMap<>();

    public Api(JdbcTemplate db, TransactionTemplate tx, StringRedisTemplate redis, DispatchService dispatch,
               Auth auth, @Value("${eval.enabled}") boolean eval) {
        this.db = db; this.tx = tx; this.redis = redis; this.dispatch = dispatch; this.auth = auth; this.eval = eval;
    }

    @PostMapping("/auth/register")
    Object register(@RequestBody JsonNode b) {
        String role = b.required("role").asText(), email = b.required("email").asText(), pw = b.required("password").asText();
        check(Set.of("CUSTOMER", "RESTAURANT", "RIDER").contains(role) && email.contains("@") && pw.length() >= 8);
        double lat = b.path("lat").asDouble(), lng = b.path("lng").asDouble();
        point(lat, lng);
        long id = tx.execute(s -> {
            long u = db.queryForObject("insert into users(role,email,password_hash,lat,lng) values(?,?,crypt(?,gen_salt('bf')),?,?) returning id",
                    Long.class, role, email, pw, lat, lng);
            if (role.equals("RIDER")) db.update("insert into riders(id,capacity) values(?,2)", u);
            return u;
        });
        return Map.of("id", "" + id, "token", auth.issue(id, role));
    }

    @PostMapping("/auth/login")
    Object login(@RequestBody JsonNode b) {
        var rows = db.queryForList("select id,role from users where email=? and password_hash=crypt(?,password_hash)",
                b.required("email").asText(), b.required("password").asText());
        if (rows.isEmpty()) throw fail(HttpStatus.UNAUTHORIZED, "bad credentials");
        long id = num(rows.get(0).get("id"));
        return Map.of("id", "" + id, "token", auth.issue(id, (String) rows.get(0).get("role")));
    }

    @PostMapping("/eval/actors")
    Object actors(@RequestBody JsonNode b) {
        if (!eval) throw fail(HttpStatus.NOT_FOUND, "not found");
        double lat = b.required("near").required("lat").asDouble(), lng = b.required("near").required("lng").asDouble();
        point(lat, lng);
        int cap = b.required("rider_capacity").asInt();
        var out = new LinkedHashMap<String, Object>();
        for (String kind : List.of("riders", "restaurants", "customers")) {
            var list = new ArrayList<Map<String, Object>>();
            String role = kind.substring(0, kind.length() - 1).toUpperCase();
            for (int i = 0; i < b.required(kind).asInt(); i++) {
                long id = db.queryForObject("insert into users(role,lat,lng) values(?,?,?) returning id", Long.class, role, lat, lng);
                var actor = new LinkedHashMap<String, Object>(Map.of("id", "" + id, "token", auth.issue(id, role)));
                if (role.equals("RIDER")) {
                    db.update("insert into riders(id,capacity) values(?,?)", id, cap);
                    redis.opsForGeo().add(GEO, new Point(lng, lat), "" + id);
                    actor.put("capacity", cap);
                }
                list.add(actor);
            }
            out.put(kind, list);
        }
        return out;
    }

    @GetMapping("/orders")
    Object list(@RequestHeader(value = "Authorization", required = false) String h) {
        var u = auth.require(h);
        String col = switch (u.role()) { case "CUSTOMER" -> "customer_id"; case "RESTAURANT" -> "restaurant_id"; case "RIDER" -> "rider_id"; default -> null; };
        var rows = col == null ? db.queryForList("select * from orders order by id desc limit 100")
                : db.queryForList("select * from orders where " + col + "=? order by id desc limit 100", u.id());
        return rows.stream().map(Api::json).toList();
    }

    @GetMapping("/restaurants")
    Object restaurants(@RequestHeader(value = "Authorization", required = false) String h, @RequestParam(required = false) String q, @RequestParam(required = false) String cuisine) {
        auth.require(h);
        String like = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%", c = cuisine == null || cuisine.isBlank() ? null : cuisine;
        return db.queryForList("select u.id::text as id, coalesce(p.name,'Restaurant '||u.id) as name, coalesce(p.cuisine,'Other') as cuisine, coalesce(p.description,'') as description, p.image_url, coalesce(p.rating,4.0) as rating, coalesce(p.eta_min,35) as eta_min from users u left join restaurant_profiles p on p.user_id=u.id where u.role='RESTAURANT' and exists(select 1 from menu_items m where m.restaurant_id=u.id and m.available) and (?::text is null or lower(coalesce(p.name,'')||' '||coalesce(p.cuisine,'')) like ? or exists(select 1 from menu_items m2 where m2.restaurant_id=u.id and m2.available and lower(m2.name) like ?)) and (?::text is null or p.cuisine=?) order by p.rating desc nulls last, u.id desc limit 50", like, like, like, c, c);
    }

    @GetMapping("/coupons/{code}")
    Object coupon(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String code) {
        auth.require(h);
        var rows = db.queryForList("select code, percent, min_order from coupons where code=upper(?) and active", code);
        if (rows.isEmpty()) throw fail(HttpStatus.NOT_FOUND, "coupon not found");
        return rows.get(0);
    }

    @PostMapping("/orders")
    Object create(@RequestHeader(value = "Authorization", required = false) String h,
                  @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode b) {
        var u = auth.require(h, "CUSTOMER");
        long restaurant = Long.parseLong(b.required("restaurant_id").asText());
        if (b.has("items")) {
            var cart = new HashMap<Long, Integer>();
            b.get("items").forEach(x -> cart.merge(Long.parseLong(x.required("id").asText()), x.required("quantity").asInt(), Integer::sum));
            var d = b.required("destination");
            long order = live.tomato.shop.Shop.tx(db.getDataSource(), c -> live.tomato.shop.Shop.checkout(c, u.id(), key, restaurant, cart,
                    b.required("address").asText(), d.required("lat").asDouble(), d.required("lng").asDouble(), b.path("coupon").asText("")));
            return json(db.queryForMap("select * from orders where id=?", order));
        }
        if (!eval) throw fail(HttpStatus.BAD_REQUEST, "items are required"); // client totals are for evaluation only
        var total = new java.math.BigDecimal(b.required("total").asText());
        var dest = b.required("destination");
        double lat = dest.required("lat").asDouble(), lng = dest.required("lng").asDouble();
        point(lat, lng);
        check(!key.isBlank() && total.signum() > 0
                && db.queryForObject("select count(*) from users where id=? and role='RESTAURANT'", Integer.class, restaurant) == 1);
        db.update("insert into orders(status,total,customer_id,restaurant_id,lat,lng,idem_key) values('PLACED',?,?,?,?,?,?) on conflict(customer_id,idem_key) do nothing",
                total, u.id(), restaurant, lat, lng, key);
        return json(db.queryForMap("select * from orders where customer_id=? and idem_key=?", u.id(), key));
    }

    @GetMapping("/orders/{id}")
    Object get(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id) {
        return json(owned(auth.require(h), id, false));
    }

    @PostMapping("/orders/{id}/status")
    Object status(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id, @RequestBody JsonNode b) {
        var u = auth.require(h);
        String to = b.required("status").asText();
        return tx.execute(s -> {
            var o = owned(u, id, true);
            String from = (String) o.get("status"), role = u.role();
            boolean actor = switch (to) {
                case "READY" -> role.equals("RESTAURANT");
                case "PICKED_UP", "DELIVERED" -> role.equals("RIDER");
                case "CANCELLED" -> role.equals("ADMIN") || role.equals("CUSTOMER") || role.equals("RESTAURANT");
                default -> false;
            };
            if (!actor) throw fail(HttpStatus.FORBIDDEN, "not allowed for this role");
            if (to.equals(from)) return json(o);
            boolean legal = switch (to) {
                case "READY" -> from.equals("ACCEPTED");
                case "PICKED_UP" -> from.equals("READY");
                case "DELIVERED" -> from.equals("PICKED_UP");
                default -> role.equals("CUSTOMER") ? from.equals("PLACED")
                        : role.equals("RESTAURANT") ? from.equals("ACCEPTED")
                        : Set.of("PLACED", "ACCEPTED", "READY").contains(from);
            };
            if (!legal) throw fail(HttpStatus.CONFLICT, "illegal transition " + from + " -> " + to);
            db.update("update orders set status=?, changed_at=now() where id=?", to, id);
            if (to.equals("CANCELLED")) db.update("update rider_offers set status='EXPIRED' where order_id=? and status='PENDING'", id);
            if ((to.equals("DELIVERED") || to.equals("CANCELLED")) && o.get("rider_id") != null)
                db.update("update riders set active_load=active_load-1 where id=?", o.get("rider_id"));
            o.put("status", to);
            return json(o);
        });
    }

    @PostMapping("/riders/{id}/location")
    Object location(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id, @RequestBody JsonNode b) {
        self(h, id);
        double lat = b.required("lat").asDouble(), lng = b.required("lng").asDouble();
        point(lat, lng);
        redis.opsForGeo().add(GEO, new Point(lng, lat), "" + id);
        db.update("update riders set last_seen=clock_timestamp(), online=true where id=?", id);
        return Map.of("ok", true);
    }

    @GetMapping("/riders/{id}/offers")
    Object offers(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id) {
        self(h, id);
        return Map.of("offers", db.queryForList("select id::text as offer_id, order_id::text as order_id from rider_offers where rider_id=? and status='PENDING' and expires_at>clock_timestamp()", id));
    }

    @PostMapping("/riders/{id}/offers/{offerId}/accept")
    Object accept(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id, @PathVariable long offerId) {
        self(h, id);
        var order = db.queryForList("select order_id from rider_offers where id=? and rider_id=?", Long.class, offerId, id);
        if (order.isEmpty()) throw fail(HttpStatus.NOT_FOUND, "offer not found");
        if (!dispatch.accept(order.get(0), offerId, id)) throw fail(HttpStatus.CONFLICT, "offer expired or unavailable");
        return Map.of("accepted", true, "order_id", "" + order.get(0));
    }

    @PostMapping("/riders/{id}/offers/{offerId}/reject")
    Object reject(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id, @PathVariable long offerId) {
        self(h, id);
        if (!dispatch.reject(offerId, id)) throw fail(HttpStatus.CONFLICT, "offer is not pending");
        return Map.of("rejected", true); // the dispatch sweep re-queues the order and skips this rider
    }

    @GetMapping("/riders/{id}/history")
    Object history(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id) {
        self(h, id);
        var rows = db.queryForList("select o.id::text as id, o.total, hd.at::text as delivered_at from rider_assignments a join orders o on o.id=a.order_id join order_status_history hd on hd.order_id=o.id and hd.status='DELIVERED' where a.rider_id=? order by hd.at desc limit 50", id);
        long done = db.queryForObject("select count(*) from rider_assignments a join orders o on o.id=a.order_id where a.rider_id=? and o.status='DELIVERED'", Long.class, id);
        return Map.of("deliveries", rows, "completed", done, "fee_per_delivery", riderFee, "earnings", done * riderFee);
    }

    @GetMapping("/riders/{id}/route")
    Object route(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id) {
        self(h, id);
        var jobs = db.query("select o.id, r.lat, r.lng, o.lat, o.lng, o.status='PICKED_UP' from orders o join users r on r.id=o.restaurant_id where o.rider_id=? and o.status in('READY','PICKED_UP')",
                (rs, i) -> new live.tomato.dispatch.RoutePlanner.Job(rs.getLong(1), rs.getDouble(2), rs.getDouble(3), rs.getDouble(4), rs.getDouble(5), rs.getBoolean(6)), id);
        var pos = redis.opsForGeo().position(GEO, "" + id);
        Point p = pos == null || pos.isEmpty() ? null : pos.get(0);
        var stops = live.tomato.dispatch.RoutePlanner.plan(p == null ? null : new double[] {p.getY(), p.getX()}, jobs);
        return Map.of("stops", stops.stream().map(s -> Map.<String, Object>of("order_id", "" + s.order(), "type", s.pickup() ? "PICKUP" : "DROPOFF", "lat", s.lat(), "lng", s.lng())).toList());
    }

    /** Recovery and queue feed: expiries, rejections and lost jobs all end up back here. */
    @Scheduled(fixedDelay = 1000)
    void enqueue() {
        dispatch.sweepExpired();
        db.queryForList("select id from orders o where status='READY' and rider_id is null and not exists(select 1 from rider_offers f where f.order_id=o.id and f.status='PENDING')", Long.class)
                .forEach(id -> redis.opsForSet().add(QUEUE, "" + id));
    }

    @Scheduled(fixedDelay = 200)
    void work() {
        String job;
        for (int n = 0; n < 500 && (job = redis.opsForSet().pop(QUEUE)) != null; n++) {
            long id = Long.parseLong(job);
            var at = db.queryForList("select u.lat,u.lng from orders o join users u on u.id=o.restaurant_id where o.id=?", id);
            if (at.isEmpty()) continue;
            var found = redis.opsForGeo().search(GEO,
                    GeoReference.fromCoordinate(dbl(at.get(0).get("lng")), dbl(at.get(0).get("lat"))),
                    new Distance(surge() > 1 ? 8 : 5, Metrics.KILOMETERS), GeoSearchCommandArgs.newGeoSearchArgs().sortAscending().limit(200));
            if (found == null) continue;
            var riders = new ArrayList<>(found.getContent().stream().map(r -> Long.parseLong(r.getContent().getName())).toList());
            if (surge() > 1) { // under surge, fill batches first; the sort is stable, so nearest stays first
                var loaded = new HashSet<>(db.queryForList("select id from riders where active_load>0", Long.class));
                riders.sort(Comparator.comparing(r -> !loaded.contains(r)));
            }
            dispatch.offer(id, riders);
        }
    }

    private double surge() {
        return live.tomato.dispatch.Surge.multiplier(
                db.queryForObject("select count(*) from orders where status='READY' and rider_id is null", Long.class),
                db.queryForObject("select count(*) from riders where active_load<capacity and last_seen>clock_timestamp()-interval '60 seconds'", Long.class),
                surgeMax);
    }

    @GetMapping("/ops/stats")
    Object stats(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.require(h, "ADMIN");
        var out = new LinkedHashMap<String, Object>(db.queryForMap("select count(*) total_orders, count(*) filter (where status='READY' and rider_id is null) waiting, count(*) filter (where status='DELIVERED') delivered, coalesce(sum(total) filter (where status='DELIVERED'),0) revenue from orders"));
        out.put("surge_multiplier", surge());
        return out;
    }

    @GetMapping("/orders/{id}/track")
    SseEmitter track(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id) {
        owned(auth.require(h, "CUSTOMER"), id, false);
        var e = new SseEmitter(0L);
        e.onCompletion(() -> streams.remove(e));
        e.onError(x -> streams.remove(e));
        streams.put(e, id);
        send(e, id);
        return e;
    }

    @Scheduled(fixedDelay = 2000)
    void publish() { streams.forEach(this::send); }

    private void send(SseEmitter e, long id) {
        try { e.send(SseEmitter.event().name("tracking").data(snapshot(id))); }
        catch (IOException | IllegalStateException x) { streams.remove(e); }
    }

    /** ETA: straight-line distance (via restaurant before pickup) at an assumed 20 km/h. */
    private Map<String, Object> snapshot(long id) {
        var o = db.queryForMap("select o.status,o.rider_id,o.lat,o.lng,u.lat rlat,u.lng rlng from orders o join users u on u.id=o.restaurant_id where o.id=?", id);
        var out = new LinkedHashMap<String, Object>();
        out.put("order_id", "" + id);
        out.put("status", o.get("status"));
        out.put("timestamp", java.time.Instant.now().toString());
        Point p = null;
        if (o.get("rider_id") != null && !"DELIVERED".equals(o.get("status"))) {
            var fresh = db.queryForObject("select count(*) from riders where id=? and last_seen>clock_timestamp()-interval '60 seconds'", Integer.class, o.get("rider_id"));
            var pos = fresh == 1 ? redis.opsForGeo().position(GEO, "" + o.get("rider_id")) : null;
            if (pos != null && !pos.isEmpty()) p = pos.get(0);
        }
        out.put("rider", p == null ? null : Map.of("lat", p.getY(), "lng", p.getX()));
        Double km = null;
        if (p != null) km = "PICKED_UP".equals(o.get("status"))
                ? km(p.getY(), p.getX(), dbl(o.get("lat")), dbl(o.get("lng")))
                : km(p.getY(), p.getX(), dbl(o.get("rlat")), dbl(o.get("rlng"))) + km(dbl(o.get("rlat")), dbl(o.get("rlng")), dbl(o.get("lat")), dbl(o.get("lng")));
        out.put("distance_km", km);
        out.put("eta_minutes", km == null ? null : (int) Math.ceil(km * 3));
        return out;
    }

    @PostMapping("/support/ask")
    Object ask(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody JsonNode b) {
        var u = auth.require(h, "CUSTOMER", "ADMIN");
        long id = SupportAgent.parseId(b.required("order_id").asText());
        owned(u, id, false);
        var data = new LinkedHashMap<String, Object>();
        java.util.function.Function<String, Map<String, Object>> tools = name -> {
            var row = db.queryForMap("select status, issue, rider_id, (extract(epoch from now()-changed_at)/60)::bigint as minutes from orders where id=?", id);
            var live = snapshot(id);
            Map<String, Object> out = new LinkedHashMap<>();
            switch (name) {
                case "get_order_status" -> { out.put("status", row.get("status")); out.put("minutes_in_state", row.get("minutes")); }
                case "get_rider_location" -> out.put("rider", live.get("rider"));
                case "get_eta" -> { out.put("eta_minutes", live.get("eta_minutes")); out.put("distance_km", live.get("distance_km")); }
                case "get_order_history" -> out.put("history", db.queryForList("select status, at::text as at from order_status_history where order_id=? order by id", id));
                default -> out.put("delay_reason", SupportAgent.classify((String) row.get("status"), num(row.get("minutes")), row.get("rider_id") != null,
                        db.queryForObject("select count(*) from riders where active_load<capacity and last_seen>clock_timestamp()-interval '60 seconds'", Long.class), (String) row.get("issue")));
            }
            db.update("insert into support_tool_calls(order_id,tool,result) values(?,?,?)", id, name, out.toString());
            data.putAll(out);
            return out;
        };
        var answer = SupportAgent.answer(b.path("question").asText("Where is my order?"), tools, llm);
        var reason = tools.apply("analyze_delay").get("delay_reason");
        return Map.of("answer", answer.text(), "source", answer.source(), "delay_reason", reason, "data", data);
    }

    /** The assigned rider reports traffic or an address problem; this is the only source for those reasons. */
    @PostMapping("/orders/{id}/issue")
    Object issue(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id, @RequestBody JsonNode b) {
        owned(auth.require(h, "RIDER"), id, false);
        db.update("update orders set issue=? where id=?", b.required("type").asText(), id);
        return Map.of("ok", true);
    }

    private Map<String, Object> owned(Auth.User u, long id, boolean lock) {
        var rows = db.queryForList("select * from orders where id=?" + (lock ? " for update" : ""), id);
        if (!rows.isEmpty()) {
            var o = rows.get(0);
            String column = switch (u.role()) { case "CUSTOMER" -> "customer_id"; case "RESTAURANT" -> "restaurant_id"; case "RIDER" -> "rider_id"; default -> null; };
            if (column == null || (o.get(column) != null && num(o.get(column)) == u.id())) return o;
        }
        throw fail(HttpStatus.NOT_FOUND, "order not found");
    }
    private void self(String h, long id) {
        if (auth.require(h, "RIDER").id() != id) throw fail(HttpStatus.FORBIDDEN, "not your account");
    }
    private static Map<String, Object> json(Map<String, Object> o) {
        var out = new LinkedHashMap<String, Object>();
        out.put("id", "" + o.get("id"));
        out.put("status", o.get("status"));
        out.put("total", o.get("total"));
        out.put("rider_id", o.get("rider_id") == null ? null : "" + o.get("rider_id"));
        return out;
    }
    private static double km(double a, double b, double c, double d) {
        double x = Math.sin(Math.toRadians(c - a) / 2), y = Math.sin(Math.toRadians(d - b) / 2);
        return 12742 * Math.asin(Math.sqrt(x * x + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * y * y));
    }
    private static void point(double lat, double lng) { check(Math.abs(lat) <= 85 && Math.abs(lng) <= 180); }
    private static void check(boolean ok) { if (!ok) throw fail(HttpStatus.BAD_REQUEST, "invalid input"); }
    private static long num(Object o) { return ((Number) o).longValue(); }
    private static double dbl(Object o) { return ((Number) o).doubleValue(); }
    private static ResponseStatusException fail(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
}
