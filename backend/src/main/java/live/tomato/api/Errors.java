package live.tomato.api;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class Errors {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Object> status(ResponseStatusException e) { return body(e.getStatusCode().value(), e.getReason()); }
    @ExceptionHandler({IllegalArgumentException.class, org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.bind.MissingRequestHeaderException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.dao.DataIntegrityViolationException.class})
    ResponseEntity<Object> invalid(Exception e) { return body(400, "invalid request"); }
    private ResponseEntity<Object> body(int code, String message) {
        return ResponseEntity.status(code).body(Map.of("error", Map.of("code", code, "message", String.valueOf(message))));
    }
}
