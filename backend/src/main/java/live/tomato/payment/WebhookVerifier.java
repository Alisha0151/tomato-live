package live.tomato.payment;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class WebhookVerifier {
    private static final Pattern HEADER = Pattern.compile("t=(\\d{1,12}),v1=([0-9a-fA-F]{64})");

    public static boolean verify(String header, byte[] body, String secret, long now) {
        var m = HEADER.matcher(header == null ? "" : header);
        if (!m.matches() || Math.abs(now - Long.parseLong(m.group(1))) > 300) return false;
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((m.group(1) + ".").getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(mac.doFinal(body), HexFormat.of().parseHex(m.group(2)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
