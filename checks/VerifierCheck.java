import live.tomato.payment.WebhookVerifier;
public class VerifierCheck {
    static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); System.out.println("PASS " + name); }
    public static void main(String[] a) throws Exception {
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec("s".getBytes(), "HmacSHA256"));
        String h = "t=1000,v1=" + java.util.HexFormat.of().formatHex(mac.doFinal("1000.{}".getBytes()));
        check(WebhookVerifier.verify(h, "{}".getBytes(), "s", 1000), "valid signature");
        check(!WebhookVerifier.verify(h, "{ }".getBytes(), "s", 1000), "altered body refused");
        check(!WebhookVerifier.verify(h, "{}".getBytes(), "x", 1000), "wrong secret refused");
        check(!WebhookVerifier.verify(h, "{}".getBytes(), "s", 1301), "stale timestamp refused");
        check(!WebhookVerifier.verify(null, "{}".getBytes(), "s", 1000), "missing header refused");
    }
}
