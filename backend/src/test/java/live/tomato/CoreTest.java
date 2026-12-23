package live.tomato;
import static org.junit.jupiter.api.Assertions.*;
import live.tomato.dispatch.Surge;
import live.tomato.payment.WebhookVerifier;
import org.junit.jupiter.api.Test;
class CoreTest {
    @Test void surgeIsClamped() {
        assertEquals(1, Surge.multiplier(0, 0, 3));
        assertEquals(1, Surge.multiplier(2, 10, 3));
        assertEquals(2, Surge.multiplier(20, 10, 3));
        assertEquals(3, Surge.multiplier(50, 0, 3));
    }
    @Test void forgedSignatureIsRejected() {
        assertFalse(WebhookVerifier.verify("t=1,v1=" + "0".repeat(64), "{}".getBytes(), "secret", 1));
    }
}
