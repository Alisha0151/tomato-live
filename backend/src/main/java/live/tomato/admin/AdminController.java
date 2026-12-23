package live.tomato.admin;
import java.util.*;
import live.tomato.api.Auth;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private static final String Q_SUMMARY = "with placed as (select order_id, at from order_status_history where status='PLACED') select (select count(*) from orders) total_orders, (select count(*) from placed where at>=current_date) orders_today, (select count(*) from orders where status='PICKED_UP' or (status='READY' and rider_id is not null)) active_deliveries, (select count(*) from orders where status not in('DELIVERED','CANCELLED') and changed_at<now()-interval '45 minutes') delayed_orders, (select count(*) from payments where status='FAILED') failed_payments, (select coalesce(sum(total),0) from orders where status='DELIVERED') revenue, (select coalesce(avg(extract(epoch from a.at-r.at)),0) from rider_assignments a join order_status_history r on r.order_id=a.order_id and r.status='READY') avg_dispatch_seconds, (select coalesce(avg(extract(epoch from d.at-p.at)),0) from order_status_history d join placed p on p.order_id=d.order_id where d.status='DELIVERED') avg_delivery_seconds, (select coalesce((select count(*) from rider_assignments)::float8/nullif((select count(distinct order_id) from order_status_history where status='READY'),0),0)) dispatch_success";
    private static final String Q_RIDER_COUNTS = "select count(*) filter (where not online or last_seen<=clock_timestamp()-interval '60 seconds') offline, count(*) filter (where online and last_seen>clock_timestamp()-interval '60 seconds' and active_load>0) busy, count(*) filter (where online and last_seen>clock_timestamp()-interval '60 seconds' and active_load=0) available from riders";
    private static final String Q_BY_STATUS = "select status, count(*) as count from orders group by status order by status";
    private static final String Q_REVENUE_DAYS = "select to_char(d,'MM-DD') as day, coalesce(sum(o.total),0) as revenue from generate_series(current_date-6,current_date,interval '1 day') d left join order_status_history h on h.status='DELIVERED' and h.at::date=d::date left join orders o on o.id=h.order_id group by d order by d";
    private static final String Q_ORDERS = "select o.id::text as id, o.status, o.total, o.rider_id::text as rider_id, o.restaurant_id::text as restaurant_id, o.address, o.changed_at::text as changed_at from orders o where (?::text is null or o.status=?) and (?::text is null or o.id::text like ?) order by o.id desc limit ? offset ?";
    private static final String Q_RIDERS = "select r.id::text as id, r.capacity, r.active_load, (r.online and r.last_seen>clock_timestamp()-interval '60 seconds') as fresh, r.last_seen::text as last_seen from riders r order by r.id desc limit 100";
    private static final String Q_RESTAURANTS = "select u.id::text as id, count(o.id) as orders, coalesce(sum(o.total) filter (where o.status='DELIVERED'),0) as revenue from users u left join orders o on o.restaurant_id=u.id where u.role='RESTAURANT' group by u.id order by count(o.id) desc, u.id desc limit 100";
    private static final String Q_PAYMENTS = "select p.id, p.order_id::text as order_id, p.amount, p.status, p.created_at::text as created_at from payments p where (?::text is null or p.status=?) order by p.created_at desc limit 100";

    private static final String Q_RIDER_JOBS = "select rider_id::text as rider_id, id::text as order_id, status from orders where rider_id is not null and status in('READY','PICKED_UP')";

    private final JdbcTemplate db;
    private final Auth auth;
    private final org.springframework.data.redis.core.StringRedisTemplate redis;
    public AdminController(JdbcTemplate db, Auth auth, org.springframework.data.redis.core.StringRedisTemplate redis) { this.db = db; this.auth = auth; this.redis = redis; }

    /** Live rider positions from Redis GEO joined with database status and active orders. */
    @GetMapping("/rider-map")
    Object riderMap(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.require(h, "ADMIN");
        var riders = db.queryForList(Q_RIDERS);
        var jobs = db.queryForList(Q_RIDER_JOBS).stream().collect(java.util.stream.Collectors.groupingBy(j -> (String) j.get("rider_id")));
        var points = riders.isEmpty() ? List.<org.springframework.data.geo.Point>of()
                : redis.opsForGeo().position("riders", riders.stream().map(r -> (String) r.get("id")).toArray(String[]::new));
        var out = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < riders.size(); i++) {
            var r = riders.get(i);
            var p = points == null || i >= points.size() ? null : points.get(i);
            var row = new LinkedHashMap<String, Object>();
            row.put("id", r.get("id"));
            row.put("status", !Boolean.TRUE.equals(r.get("fresh")) ? "offline" : ((Number) r.get("active_load")).intValue() > 0 ? "busy" : "available");
            row.put("active_load", r.get("active_load"));
            row.put("capacity", r.get("capacity"));
            row.put("lat", p == null ? null : p.getY());
            row.put("lng", p == null ? null : p.getX());
            row.put("orders", jobs.getOrDefault((String) r.get("id"), List.of()));
            out.add(row);
        }
        return out;
    }

    @GetMapping("/summary")
    Object summary(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.require(h, "ADMIN");
        var out = new LinkedHashMap<String, Object>(db.queryForMap(Q_SUMMARY));
        out.put("riders", db.queryForMap(Q_RIDER_COUNTS));
        out.put("by_status", db.queryForList(Q_BY_STATUS));
        out.put("revenue_by_day", db.queryForList(Q_REVENUE_DAYS));
        return out;
    }
    @GetMapping("/orders")
    Object orders(@RequestHeader(value = "Authorization", required = false) String h, @RequestParam(required = false) String status,
                  @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page) {
        auth.require(h, "ADMIN");
        String s = status == null || status.isBlank() ? null : status, like = q == null || q.isBlank() ? null : "%" + q.trim() + "%";
        var rows = db.queryForList(Q_ORDERS, s, s, like, like, 21, Math.max(0, page) * 20);
        return Map.of("orders", rows.size() > 20 ? rows.subList(0, 20) : rows, "has_more", rows.size() > 20);
    }
    @GetMapping("/riders")
    Object riders(@RequestHeader(value = "Authorization", required = false) String h) { auth.require(h, "ADMIN"); return db.queryForList(Q_RIDERS); }
    @GetMapping("/restaurants")
    Object restaurants(@RequestHeader(value = "Authorization", required = false) String h) { auth.require(h, "ADMIN"); return db.queryForList(Q_RESTAURANTS); }
    @GetMapping("/payments")
    Object payments(@RequestHeader(value = "Authorization", required = false) String h, @RequestParam(required = false) String status) {
        auth.require(h, "ADMIN");
        String s = status == null || status.isBlank() ? null : status;
        return db.queryForList(Q_PAYMENTS, s, s);
    }
}
