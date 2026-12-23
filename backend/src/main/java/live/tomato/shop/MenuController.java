package live.tomato.shop;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import live.tomato.api.Auth;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class MenuController {
    private final JdbcTemplate db;
    private final Auth auth;
    public MenuController(JdbcTemplate db, Auth auth) { this.db = db; this.auth = auth; }

    @GetMapping("/restaurants/{id}/menu")
    Object menu(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long id) {
        var u = auth.require(h);
        return db.queryForList("select id::text as id,name,description,price,available,category,image_url from menu_items where restaurant_id=? and (available or ?) order by category,name", id, u.id() == id);
    }
    @PostMapping("/menu")
    Object add(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody JsonNode b) {
        var u = auth.require(h, "RESTAURANT");
        String name = b.required("name").asText().trim();
        var price = new BigDecimal(b.required("price").asText());
        if (name.isEmpty() || price.signum() <= 0) throw new IllegalArgumentException("invalid item");
        db.update("insert into menu_items(restaurant_id,name,price,description,category,image_url) values(?,?,?,?,?,?)", u.id(), name, price,
                b.path("description").asText(""), b.path("category").asText("Mains"), b.path("image_url").asText(null));
        return java.util.Map.of("ok", true);
    }
    @PostMapping("/menu/{item}")
    Object edit(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable long item, @RequestBody JsonNode b) {
        var u = auth.require(h, "RESTAURANT");
        if (db.update("update menu_items set price=?, available=? where id=? and restaurant_id=?", new BigDecimal(b.required("price").asText()),
                b.required("available").asBoolean(), item, u.id()) != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "item not found");
        return java.util.Map.of("ok", true);
    }
}
