package live.tomato.api;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

/** CORS_ORIGINS is a comma-separated list; the default allows any origin, so set it when deploying. */
@Configuration
public class Cors implements WebMvcConfigurer {
    private final String[] origins;
    public Cors(@Value("${cors.origins:*}") String origins) { this.origins = origins.split("\\s*,\\s*"); }
    @Override public void addCorsMappings(CorsRegistry r) {
        r.addMapping("/api/**").allowedOriginPatterns(origins).allowedMethods("GET", "POST", "OPTIONS").allowedHeaders("*").maxAge(3600);
    }
}
