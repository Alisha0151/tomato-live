package live.tomato.admin;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** SEED_DEMO=true loads demo restaurants, menus, riders, a customer and coupons (all passwords: demo1234). Safe to repeat. */
@Component
public class DemoSeed {
    private final JdbcTemplate db;
    private final boolean enabled;
    public DemoSeed(JdbcTemplate db, @Value("${demo.seed:false}") boolean enabled) { this.db = db; this.enabled = enabled; }
    @EventListener(ApplicationReadyEvent.class)
    void seed() throws java.io.IOException {
        if (!enabled) return;
        for (String statement : DemoSql.statements(new ClassPathResource("demo.sql").getContentAsString(StandardCharsets.UTF_8))) db.update(statement);
    }
}
