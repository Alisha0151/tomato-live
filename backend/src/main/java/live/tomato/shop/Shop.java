package live.tomato.shop;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import live.tomato.payment.WebhookVerifier;

/** Checkout and payments on plain JDBC, so they can be tested without Spring. */
public final class Shop {
    public enum Result { ACCEPTED, FAILED_RECORDED, DUPLICATE, IGNORED, BAD_SIGNATURE, INVALID, NOT_FOUND, AMOUNT_MISMATCH }
    public interface Work<T> { T run(Connection c) throws Exception; }

    public static <T> T tx(javax.sql.DataSource ds, Work<T> work) {
        try (var c = ds.getConnection()) {
            c.setAutoCommit(false);
            try { T out = work.run(c); c.commit(); return out; }
            catch (Exception e) { c.rollback(); throw e; }
        } catch (RuntimeException e) { throw e; } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** Prices come from the menu, never from the client. */
    public static long checkout(Connection c, long customer, String key, long restaurant, Map<Long, Integer> cart,
                                String address, double lat, double lng) throws SQLException {
        return checkout(c, customer, key, restaurant, cart, address, lat, lng, "");
    }

    /** coupon may be blank. The discount is computed here, never trusted from the client. */
    public static long checkout(Connection c, long customer, String key, long restaurant, Map<Long, Integer> cart,
                                String address, double lat, double lng, String coupon) throws SQLException {
        if (key == null || key.isBlank() || cart.isEmpty() || address.isBlank() || Math.abs(lat) > 85 || Math.abs(lng) > 180)
            throw new IllegalArgumentException("invalid checkout");
        var existing = one(c, "select id from orders where customer_id=? and idem_key=?", customer, key);
        if (existing != null) return (Long) existing;
        var lines = new ArrayList<Object[]>();
        var total = BigDecimal.ZERO;
        for (var item : cart.entrySet()) {
            int quantity = item.getValue();
            try (var p = prepare(c, "select name,price from menu_items where id=? and restaurant_id=? and available", item.getKey(), restaurant); var r = p.executeQuery()) {
                if (!r.next() || quantity < 1 || quantity > 20) throw new IllegalArgumentException("invalid cart item");
                lines.add(new Object[] {item.getKey(), r.getString(1), r.getBigDecimal(2), quantity});
                total = total.add(r.getBigDecimal(2).multiply(BigDecimal.valueOf(quantity)));
            }
        }
        String code = coupon == null || coupon.isBlank() ? null : coupon.trim().toUpperCase();
        var discount = BigDecimal.ZERO;
        if (code != null) {
            try (var p = prepare(c, "select percent,min_order from coupons where code=? and active", code); var r = p.executeQuery()) {
                if (!r.next() || total.compareTo(r.getBigDecimal(2)) < 0) throw new IllegalArgumentException("invalid coupon");
                discount = total.multiply(BigDecimal.valueOf(r.getInt(1))).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            }
        }
        var id = one(c, "insert into orders(status,total,customer_id,restaurant_id,lat,lng,idem_key,address,coupon_code,discount) values('PLACED',?,?,?,?,?,?,?,?,?) on conflict(customer_id,idem_key) do nothing returning id",
                total.subtract(discount), customer, restaurant, lat, lng, key, address, code, discount);
        if (id == null) return (Long) one(c, "select id from orders where customer_id=? and idem_key=?", customer, key);
        for (var l : lines) update(c, "insert into order_items values(?,?,?,?,?)", id, l[0], l[1], l[2], l[3]);
        return (Long) id;
    }

    /** Repeated initiation returns the same pending payment. */
    public static Map<String, Object> initiate(Connection c, long order) throws SQLException {
        var total = one(c, "select total from orders where id=? and status='PLACED' for update", order);
        if (total == null) throw new IllegalArgumentException("order is not awaiting payment");
        update(c, "insert into payments(order_id,amount) values(?,?) on conflict(order_id) where status='PENDING' do nothing", order, total);
        return Map.of("payment_id", one(c, "select id from payments where order_id=? and status='PENDING'", order), "order_id", "" + order, "amount", total);
    }

    /** The caller must roll back on the four error results, so the event id is not consumed. */
    public static Result webhook(Connection c, String signature, byte[] raw, String secret, long now) throws SQLException {
        if (!WebhookVerifier.verify(signature, raw, secret, now)) return Result.BAD_SIGNATURE;
        String event, type;
        long order;
        BigDecimal amount;
        try {
            var json = new ObjectMapper().readTree(raw);
            event = json.required("id").asText();
            type = json.required("type").asText();
            order = Long.parseLong(json.required("data").required("order_id").asText());
            amount = new BigDecimal(json.required("data").required("amount").asText());
        } catch (Exception e) { return Result.INVALID; }
        if (update(c, "insert into payment_webhook_events(id) values(?) on conflict do nothing", event) == 0) return Result.DUPLICATE;
        boolean ok = type.equals("payment.succeeded");
        if (!ok && !type.equals("payment.failed")) return Result.IGNORED;
        var total = (BigDecimal) one(c, "select total from orders where id=? for update", order);
        if (total == null) return Result.NOT_FOUND;
        if (total.compareTo(amount) != 0) return Result.AMOUNT_MISMATCH;
        update(c, "update payments set status=? where order_id=? and status='PENDING'", ok ? "SUCCEEDED" : "FAILED", order);
        if (!ok) return Result.FAILED_RECORDED;
        update(c, "update orders set status='ACCEPTED', changed_at=now() where id=? and status='PLACED'", order);
        return Result.ACCEPTED;
    }

    private static PreparedStatement prepare(Connection c, String sql, Object... args) throws SQLException {
        var p = c.prepareStatement(sql);
        for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
        return p;
    }
    public static Object one(Connection c, String sql, Object... args) throws SQLException {
        try (var p = prepare(c, sql, args); var r = p.executeQuery()) { return r.next() ? r.getObject(1) : null; }
    }
    public static int update(Connection c, String sql, Object... args) throws SQLException {
        try (var p = prepare(c, sql, args)) { return p.executeUpdate(); }
    }
}
