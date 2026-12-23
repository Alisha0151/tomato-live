package live.tomato.admin;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Creates the first admin from ADMIN_EMAIL and ADMIN_PASSWORD when no such user exists. */
@Component
public class AdminSeed {
    private final JdbcTemplate db;
    private final String email, password;
    public AdminSeed(JdbcTemplate db, @Value("${admin.email:}") String email, @Value("${admin.password:}") String password) {
        this.db = db; this.email = email; this.password = password;
    }
    @EventListener(ApplicationReadyEvent.class)
    void seed() {
        if (email.isBlank() || password.length() < 8) return;
        db.update("insert into users(role,email,password_hash) values('ADMIN',?,crypt(?,gen_salt('bf'))) on conflict(email) do nothing", email, password);
    }
}
