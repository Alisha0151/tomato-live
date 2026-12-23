import java.sql.*;
import live.tomato.admin.DemoSql;

/** Loads demo.sql with the same splitter DemoSeed uses, twice, then checks what the database holds. */
public class DemoCheck {
    static int n(Connection c, String sql) throws Exception { try (var r = c.createStatement().executeQuery(sql)) { r.next(); return r.getInt(1); } }
    public static void main(String[] a) throws Exception {
        String file = new String(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(a[1])));
        try (var c = DriverManager.getConnection(a[0])) {
            for (int run = 1; run <= 2; run++) DemoSql.load(c, file);
            int[] want = {6, 26, 2, 9, 2};
            String[] sql = {"select count(*) from restaurant_profiles", "select count(*) from menu_items", "select count(*) from coupons",
                    "select count(*) from users where email like '%@demo.tomato'", "select count(*) from riders r join users u on u.id=r.id where u.email like '%@demo.tomato'"};
            for (int i = 0; i < sql.length; i++) { int got = n(c, sql[i]); if (got != want[i]) throw new AssertionError(sql[i] + " = " + got); }
            if (n(c, "select count(*) from users where email='customer@demo.tomato' and password_hash=crypt('demo1234',password_hash)") != 1) throw new AssertionError("demo password");
            System.out.println("PASS demo data loads twice with no duplicates: 6 restaurants, 26 dishes, 2 coupons, 9 users, 2 riders, demo password verifies");
        }
    }
}
