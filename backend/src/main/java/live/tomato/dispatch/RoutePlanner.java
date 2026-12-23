package live.tomato.dispatch;
import java.util.*;

/** Exact stop sequencing for a small batch: every pickup comes before its own drop-off, total distance is minimal. */
public final class RoutePlanner {
    public record Job(long id, double plat, double plng, double dlat, double dlng, boolean pickedUp) {}
    public record Stop(long order, boolean pickup, double lat, double lng) {}
    private static final class Best { double cost = Double.MAX_VALUE; List<Stop> path = List.of(); }

    /** start may be null (position unknown): the first stop is then free. */
    public static List<Stop> plan(double[] start, List<Job> jobs) {
        var stops = new ArrayList<Stop>();
        for (var j : jobs) {
            if (!j.pickedUp()) stops.add(new Stop(j.id(), true, j.plat(), j.plng()));
            stops.add(new Stop(j.id(), false, j.dlat(), j.dlng()));
        }
        if (stops.size() > 10) throw new IllegalArgumentException("batch too large");
        var best = new Best();
        search(start, stops, new boolean[stops.size()], new ArrayList<>(), 0, best);
        return best.path;
    }

    private static void search(double[] at, List<Stop> stops, boolean[] used, List<Stop> path, double cost, Best best) {
        if (cost >= best.cost) return;
        if (path.size() == stops.size()) { best.cost = cost; best.path = List.copyOf(path); return; }
        for (int i = 0; i < stops.size(); i++) {
            var s = stops.get(i);
            if (used[i] || (!s.pickup() && !ready(s, stops, path))) continue;
            used[i] = true; path.add(s);
            search(new double[] {s.lat(), s.lng()}, stops, used, path, cost + (at == null ? 0 : km(at[0], at[1], s.lat(), s.lng())), best);
            path.remove(path.size() - 1); used[i] = false;
        }
    }

    /** A drop-off is allowed when its pickup is already done, or was never needed. */
    private static boolean ready(Stop drop, List<Stop> stops, List<Stop> path) {
        boolean pickupNeeded = stops.stream().anyMatch(x -> x.pickup() && x.order() == drop.order());
        return !pickupNeeded || path.stream().anyMatch(x -> x.pickup() && x.order() == drop.order());
    }

    static double km(double a, double b, double c, double d) {
        double x = Math.sin(Math.toRadians(c - a) / 2), y = Math.sin(Math.toRadians(d - b) / 2);
        return 12742 * Math.asin(Math.sqrt(x * x + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * y * y));
    }
}
