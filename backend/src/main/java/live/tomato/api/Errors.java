package live.tomato.api;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class Errors {
    private static final Logger log = LoggerFactory.getLogger(Errors.class);

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Object> status(ResponseStatusException e) { return body(e.getStatusCode().value(), e.getReason()); }

    @ExceptionHandler({IllegalArgumentException.class, org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.bind.MissingRequestHeaderException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.dao.DataIntegrityViolationException.class})
    ResponseEntity<Object> invalid(Exception e) { return body(400, "invalid request"); }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e) {
        log.error("Unhandled API exception", e);
        return body(500, "internal server error");
    }

    private ResponseEntity<Object> body(int code, String message) {
        return ResponseEntity.status(code).body(Map.of("error", Map.of("code", code, "message", String.valueOf(message))));
    }
}