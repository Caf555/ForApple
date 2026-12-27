package tw.weatherclock.widget;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 368 個鄉鎮市區的代碼與界線、測站位置。定位後在手機裡直接比對，座標不會傳到網路上。 */
final class Geo {
    static final class Town {
        String tid, cid, county, name; double lon, lat;
        String label() { return county + " " + name; }
    }
    static final class Station { String id, cid; double lon, lat; boolean pressure; }

    static final double NEAR_KM = 15;   // 站在界線外（海邊、港口）時，最多找這麼遠的鄉鎮
    private static List<Town> towns;
    private static List<Station> stations;

    static synchronized List<Town> towns(Context c) {
        if (towns == null) {
            List<Town> r = new ArrayList<>();
            for (String[] f : table(c, "towns.tsv")) {
                Town t = new Town();
                t.tid = f[0]; t.cid = f[1]; t.county = f[2]; t.name = f[3];
                t.lon = Double.parseDouble(f[4]); t.lat = Double.parseDouble(f[5]);
                r.add(t);
            }
            towns = r;
        }
        return towns;
    }

    static synchronized List<Station> stations(Context c) {
        if (stations == null) {
            List<Station> r = new ArrayList<>();
            for (String[] f : table(c, "stations.tsv")) {
                Station s = new Station();
                s.id = f[0]; s.cid = f[1]; s.lon = Double.parseDouble(f[2]); s.lat = Double.parseDouble(f[3]);
                s.pressure = f[4].equals("1");
                r.add(s);
            }
            stations = r;
        }
        return stations;
    }

    static Town byId(Context c, String tid) {
        for (Town t : towns(c)) if (t.tid.equals(tid)) return t;
        return null;
    }

    /** 座標落在哪個鄉鎮；在海上就找附近的，離臺灣太遠回傳 null。 */
    static Town find(Context c, double lat, double lon) {
        int best = 0; double bestD = NEAR_KM * NEAR_KM;
        double kx = 111.32 * Math.cos(Math.toRadians(lat)), ky = 110.9;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(c.getAssets().open("towns.bin"), 1 << 16))) {
            for (int n = towns(c).size(); n > 0; n--) {
                int id = in.readInt(), rings = in.readUnsignedShort();
                boolean inside = false;
                while (rings-- > 0) {
                    int pts = in.readUnsignedShort();
                    double px = 0, py = 0;
                    for (int i = 0; i < pts; i++) {
                        double x = in.readUnsignedShort() / 3500.0 + 110, y = in.readUnsignedShort() / 3500.0 + 10;
                        if (i > 0) {
                            if ((y > lat) != (py > lat) && lon < (px - x) * (lat - y) / (py - y) + x) inside = !inside;
                            double d = segment((px - lon) * kx, (py - lat) * ky, (x - lon) * kx, (y - lat) * ky);
                            if (d < bestD) { bestD = d; best = id; }
                        }
                        px = x; py = y;
                    }
                }
                if (inside) return byCode(c, id);
            }
        } catch (IOException e) { return null; }
        return best == 0 ? null : byCode(c, best);
    }

    /** 原點到線段的距離平方 */
    private static double segment(double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, l = dx * dx + dy * dy;
        double t = l == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / l));
        double x = ax + t * dx, y = ay + t * dy;
        return x * x + y * y;
    }

    private static Town byCode(Context c, int id) {
        for (Town t : towns(c)) if (Integer.parseInt(t.tid) == id) return t;
        return null;
    }

    static double km(double lon1, double lat1, double lon2, double lat2) {
        return Math.hypot((lon1 - lon2) * 111.32 * Math.cos(Math.toRadians(lat1)), (lat1 - lat2) * 110.9);
    }

    private static List<String[]> table(Context c, String name) {
        List<String[]> r = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getAssets().open(name), StandardCharsets.UTF_8))) {
            for (String l; (l = in.readLine()) != null; ) if (!l.isEmpty()) r.add(l.split("\t"));
        } catch (IOException e) { throw new IllegalStateException(e); }
        return r;
    }
}
