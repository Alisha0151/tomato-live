package live.tomato.api;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 120 requests per minute per caller and path on sensitive POST routes. */
@Component
public class RateLimit extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(RateLimit.class);
    private final StringRedisTemplate redis;

    public RateLimit(StringRedisTemplate redis) { this.redis = redis; }

    @Override
    protected void doFilterInternal(HttpServletRequest q, HttpServletResponse s, FilterChain chain)
            throws ServletException, IOException {
        String path = q.getRequestURI();
        if (q.getMethod().equals("POST")
                && path.matches("/api/(auth/login|orders|support/ask|riders/\\d+/location)")) {
            String who = q.getHeader("Authorization") == null ? q.getRemoteAddr() : q.getHeader("Authorization");
            String key = "rate:" + path + ":" + who.hashCode() + ":" + System.currentTimeMillis() / 60000;
            try {
                Long n = redis.opsForValue().increment(key);
                redis.expire(key, Duration.ofMinutes(2));
                if (n != null && n > 120) {
                    s.setStatus(429);
                    s.setContentType("application/json");
                    s.getWriter().write("{\"error\":{\"code\":429,\"message\":\"rate limit exceeded\"}}");
                    return;
                }
            } catch (DataAccessException e) {
                // Redis is an optional distributed rate-limit store. Keep auth and ordering
                // available during a Redis outage; the limit is temporarily unenforced.
                log.warn("Redis rate limiter unavailable; allowing request without distributed rate limiting: {}",
                        e.getMostSpecificCause() == null ? e.getMessage() : e.getMostSpecificCause().getMessage());
            }
        }
        chain.doFilter(q, s);
    }
}
