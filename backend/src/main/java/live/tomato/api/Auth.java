package live.tomato.api;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class Auth {
    public record User(long id, String role) {}
    private static final String HEAD = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes());
    private final byte[] key;

    public Auth(@Value("${jwt.secret}") String secret) {
        if (secret.length() < 32) throw new IllegalStateException("JWT_SECRET needs 32+ characters");
        key = secret.getBytes(StandardCharsets.UTF_8);
    }
    public String issue(long id, String role) {
        String claims = "{\"sub\":\"" + id + "\",\"role\":\"" + role + "\",\"exp\":" + (Instant.now().getEpochSecond() + 86400) + "}";
        String data = HEAD + "." + b64(claims.getBytes());
        return data + "." + sign(data);
    }
    public User require(String header, String... roles) {
        String[] p = header == null || !header.startsWith("Bearer ") ? new String[0] : header.substring(7).split("\\.");
        if (p.length != 3 || !MessageDigest.isEqual(sign(p[0] + "." + p[1]).getBytes(), p[2].getBytes()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid token");
        var m = java.util.regex.Pattern.compile("\"sub\":\"(\\d+)\",\"role\":\"(\\w+)\",\"exp\":(\\d+)")
                .matcher(new String(Base64.getUrlDecoder().decode(p[1])));
        if (!m.find() || Long.parseLong(m.group(3)) < Instant.now().getEpochSecond())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "expired token");
        if (roles.length > 0 && !List.of(roles).contains(m.group(2)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "wrong role");
        return new User(Long.parseLong(m.group(1)), m.group(2));
    }
    private String sign(String data) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return b64(mac.doFinal(data.getBytes()));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private static String b64(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
}
