package live.tomato.dispatch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Lock order: order, offer, rider. Offer creation never waits on a rider (SKIP LOCKED). */
@Service
public class DispatchService {
    private final JdbcTemplate db;
    private final Map<String, String> sql = new HashMap<>();

    public DispatchService(JdbcTemplate db) throws IOException {
        this.db = db;
        String file = new ClassPathResource("dispatch.sql").getContentAsString(StandardCharsets.UTF_8);
        for (String block : file.split("(?m)^-- ")) {
            String[] p = block.split("\n", 2);
            if (p.length == 2) sql.put(p[0].trim(), p[1].trim());
        }
    }

    /** candidates: nearest first, from a Redis GEO radius search. Safe to retry. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<Long> offer(long orderId, List<Long> candidates) {
        var order = db.queryForMap(sql.get("lockOrder"), orderId);
        if (!"READY".equals(order.get("status")) || order.get("rider_id") != null) return Optional.empty();
        db.update(sql.get("expireForOrder"), orderId);
        if (count("hasLive", orderId) > 0) return Optional.empty();
        for (long rider : candidates) {
            var free = db.queryForList(sql.get("lockRider"), Integer.class, rider);
            if (free.isEmpty() || count("riderPending", rider) >= free.get(0)) continue;
            if (conflicts(rider, orderId)) continue; // batch only compatible routes
            var id = db.queryForList(sql.get("insertOffer"), Long.class, orderId, rider);
            if (!id.isEmpty()) return Optional.of(id.get(0));
        }
        return Optional.empty();
    }

    /** True if this rider holds the order, including a repeated accept. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean accept(long orderId, long offerId, long riderId) {
        var order = db.queryForMap(sql.get("lockOrder"), orderId);
        var rows = db.queryForList(sql.get("lockOffer"), offerId, orderId, riderId);
        if (rows.isEmpty()) return false;
        var offer = rows.get(0);
        if ("ACCEPTED".equals(offer.get("status"))) return true;
        if (!"PENDING".equals(offer.get("status")) || !(Boolean) offer.get("live")) return false;
        if (!"READY".equals(order.get("status")) || order.get("rider_id") != null) return false;
        if (conflicts(riderId, orderId)) return false;
        if (db.update(sql.get("takeCapacity"), riderId) != 1) return false;
        db.update(sql.get("assign"), orderId, riderId, offerId);
        db.update(sql.get("acceptOffer"), offerId);
        db.update(sql.get("setRider"), riderId, orderId);
        return true;
    }

    public boolean reject(long offerId, long riderId) {
        return db.update(sql.get("reject"), offerId, riderId) == 1;
    }

    /** Returns order ids that need re-dispatch. */
    public List<Long> sweepExpired() {
        return db.queryForList(sql.get("sweep"), Long.class);
    }

    private boolean conflicts(long riderId, long orderId) {
        return db.queryForObject(sql.get("conflicts"), Integer.class, riderId, riderId, orderId) > 0;
    }

    private int count(String key, long id) {
        return db.queryForObject(sql.get(key), Integer.class, id);
    }
}
