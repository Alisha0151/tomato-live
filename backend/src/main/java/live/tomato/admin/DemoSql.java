package live.tomato.admin;
import java.sql.*;
import java.util.*;

/** Splits demo.sql into statements; shared by DemoSeed (Spring) and checks/DemoCheck (plain JDBC). */
public final class DemoSql {
    public static List<String> statements(String file) {
        var out = new ArrayList<String>();
        for (String s : file.replace("\r\n", "\n").split("\n-- next\n")) if (!s.isBlank()) out.add(s.trim());
        return out;
    }
    public static void load(Connection c, String file) throws SQLException {
        for (String s : statements(file)) try (var st = c.createStatement()) { st.executeUpdate(s); }
    }
}
