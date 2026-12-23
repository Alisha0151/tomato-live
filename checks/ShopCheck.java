import java.sql.*;
import java.util.*;
import live.tomato.shop.Shop;

public class ShopCheck {
    static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); System.out.println("PASS " + name); }
    static Connection c;
    static Shop.Result send(String event, String type, long order, String amount, String secret) throws Exception {
        String body = "{\"id\":\"" + event + "\",\"type\":\"" + type + "\",\"data\":{\"order_id\":\"" + order + "\",\"amount\":" + amount + "}}";
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(), "HmacSHA256"));
        var r = Shop.webhook(c, "t=100,v1=" + HexFormat.of().formatHex(mac.doFinal(("100." + body).getBytes())), body.getBytes(), "s", 100);
        if (r.ordinal() >= Shop.Result.BAD_SIGNATURE.ordinal()) c.rollback(); else c.commit();
        return r;
    }
    static String status(long order) throws Exception { return (String) Shop.one(c, "select status from orders where id=?", order); }
    public static void main(String[] a) throws Exception {
        c = DriverManager.getConnection(a[0]);
        c.setAutoCommit(false);
        long rest = (Long) Shop.one(c, "insert into users(role) values('RESTAURANT') returning id"), cust = (Long) Shop.one(c, "insert into users(role) values('CUSTOMER') returning id");
        long item = (Long) Shop.one(c, "insert into menu_items(restaurant_id,name,price) values(?,'Thali',120) returning id", rest);
        long order = Shop.checkout(c, cust, "k1", rest, Map.of(item, 2), "A-1", 28.6, 77.2);
        check(Shop.checkout(c, cust, "k1", rest, Map.of(item, 2), "A-1", 28.6, 77.2) == order, "duplicate checkout returns same order");
        check(Shop.one(c, "select total from orders where id=?", order).toString().equals("240.00"), "server computes total");
        var first = Shop.initiate(c, order).get("payment_id");
        check(first.equals(Shop.initiate(c, order).get("payment_id")), "repeated initiation reuses payment");
        c.commit();
        check(send("f1", "payment.failed", order, "240", "s") == Shop.Result.FAILED_RECORDED && status(order).equals("PLACED"), "failed payment leaves order PLACED");
        check(send("e1", "payment.succeeded", order, "240", "wrong") == Shop.Result.BAD_SIGNATURE, "forged signature");
        check(send("e1", "payment.succeeded", order, "1", "s") == Shop.Result.AMOUNT_MISMATCH && status(order).equals("PLACED"), "wrong amount");
        check(send("e2", "payment.succeeded", 999999, "240", "s") == Shop.Result.NOT_FOUND, "unknown order");
        Shop.initiate(c, order); c.commit();
        check(send("e1", "payment.succeeded", order, "240", "s") == Shop.Result.ACCEPTED && status(order).equals("ACCEPTED"), "success accepts order");
        check(send("e1", "payment.succeeded", order, "240", "s") == Shop.Result.DUPLICATE, "duplicate webhook");
        Shop.update(c, "insert into coupons(code,percent,min_order) values('WELCOME20',20,200),('BIG',10,5000) on conflict do nothing");
        long cheap = Shop.checkout(c, cust, "k3", rest, Map.of(item, 2), "A-1", 28.6, 77.2, "welcome20");
        check(Shop.one(c, "select total from orders where id=?", cheap).toString().equals("192.00"), "coupon takes 20% off the server-side subtotal");
        for (String bad : new String[] {"NOPE", "BIG"}) {
            try { Shop.checkout(c, cust, "k-" + bad, rest, Map.of(item, 2), "A-1", 28.6, 77.2, bad); check(false, "coupon " + bad); }
            catch (IllegalArgumentException e) { check(true, "coupon " + bad + " refused"); }
        }
        try { Shop.checkout(c, cust, "k2", rest, Map.of(item, 0), "A-1", 28.6, 77.2); check(false, "zero quantity"); }
        catch (IllegalArgumentException e) { check(true, "zero quantity refused"); }
    }
}
