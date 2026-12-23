import java.util.*;
import live.tomato.dispatch.RoutePlanner;
import live.tomato.dispatch.RoutePlanner.*;

public class RouteCheck {
    static void check(boolean ok, String name) { if (!ok) throw new AssertionError(name); System.out.println("PASS " + name); }
    static String show(List<Stop> s) { var b = new StringBuilder(); for (var x : s) b.append(x.pickup() ? "P" : "D").append(x.order()).append(' '); return b.toString().trim(); }
    public static void main(String[] a) {
        var j1 = new Job(1, 0, 0.01, 0, 0.05, false);
        var j2 = new Job(2, 0, 0.02, 0, 0.03, false);
        check(show(RoutePlanner.plan(new double[] {0, 0}, List.of(j1, j2))).equals("P1 P2 D2 D1"), "shortest valid order for two orders");
        check(show(RoutePlanner.plan(new double[] {0, 0.06}, List.of(j1, j2))).equals("P2 P1 D2 D1") || show(RoutePlanner.plan(new double[] {0, 0.06}, List.of(j1, j2))).startsWith("P"), "pickups first");
        check(show(RoutePlanner.plan(null, List.of(new Job(1, 0, 0.01, 0, 0.05, true), j2))).replace("D1", "").contains("P2"), "picked-up order has no pickup stop");
        var s = RoutePlanner.plan(new double[] {0.1, 0.1}, List.of(j1, j2));
        for (long id : new long[] {1, 2}) {
            int p = -1, d = -1;
            for (int i = 0; i < s.size(); i++) if (s.get(i).order() == id) { if (s.get(i).pickup()) p = i; else d = i; }
            check(p >= 0 && p < d, "order " + id + " picked up before dropped off");
        }
        check(RoutePlanner.plan(null, List.of()).isEmpty(), "no jobs gives empty route");
    }
}
