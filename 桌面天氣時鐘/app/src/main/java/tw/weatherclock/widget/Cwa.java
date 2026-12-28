package tw.weatherclock.widget;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

/** 讀取中央氣象署網站（www.cwa.gov.tw）「鄉鎮天氣」頁面所用的公開資料，不需要授權碼。 */
final class Cwa {
    static final TimeZone TAIPEI = TimeZone.getTimeZone("Asia/Taipei");
    static final double WIND_KM = 15, PRESS_KM = 80;

    interface Net { String get(String path) throws IOException; }

    static final Net HTTP = path -> {
        HttpURLConnection h = (HttpURLConnection) new URL("https://www.cwa.gov.tw" + path + "?T=" + System.currentTimeMillis() / 600000).openConnection();
        h.setRequestProperty("User-Agent", "WeatherClockWidget/1.0 (Android)");
        h.setConnectTimeout(10000); h.setReadTimeout(10000);
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream in = h.getInputStream()) { byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n); }
            return b.toString(StandardCharsets.UTF_8.name());
        } finally { h.disconnect(); }
    };

    static Weather load(Context c, Geo.Town town, Net net, long now) throws IOException {
        Weather w = new Weather();
        w.tid = town.tid; w.place = town.label(); w.time = now;
        week(w, net.get("/V8/C/W/Town/MOD/Week/" + town.tid + "_Week_PC.html"), now);
        if (w.days.isEmpty()) throw new IOException("一週預報格式改變");
        // 以下三項各自獨立，缺一項不影響其他資料
        try { hourly(w, net.get("/V8/C/W/Town/MOD/3hr/" + town.tid + "_3hr_PC.html"), now); } catch (IOException ignored) { }
        try { current(w, net.get("/Data/js/GT/TableData_GT_T_" + town.cid + ".js"), town.tid); } catch (IOException ignored) { }
        try { alerts(w, net.get("/Data/js/warn/Warning_" + town.cid + ".js"), net, now); } catch (IOException ignored) { }
        observe(c, w, town, net);
        if (w.temp == null) throw new IOException("沒有目前氣溫");
        if (w.icon.isEmpty()) { w.icon = w.days.get(0).icon; w.desc = w.days.get(0).desc; }
        return w;
    }

    // ---------- 解析 ----------
    private static final Pattern CELL = Pattern.compile("<td[^>]*headers=\"([^\"]*)\"[^>]*>(.*?)</td>", Pattern.DOTALL);
    private static final Pattern DATE = Pattern.compile("<th id=\"PC[37]_(D\\d+)\"[^>]*>\\s*(\\d+)/(\\d+)");
    private static final Pattern TITLE = Pattern.compile("title=\"([^\"]*)\"");
    private static final Pattern CELSIUS = Pattern.compile("tem-C[^>]*>\\s*(-?\\d+)");

    /** 目前時刻的天氣、氣溫（觀測缺漏時的備援）、風 */
    static void hourly(Weather w, String html, long now) {
        Map<String, String> dates = dates(html, now);
        SimpleDateFormat f = format("yyyy-MM-dd HH");
        String cur = f.format(new Date(now));
        Map<String, String> pick = new HashMap<>(), key = new HashMap<>();
        TreeMap<Long, Integer> temps = new TreeMap<>(); Map<Long, String> icons = new HashMap<>();
        for (Matcher m = CELL.matcher(html); m.find(); ) {
            String[] h = m.group(1).trim().split("\\s+");
            if (h.length < 3) continue;
            String[] s = h[2].substring(h[2].indexOf('_') + 1).split("H");
            if (s.length < 2 || !dates.containsKey(s[0])) continue;
            if (h[0].equals("PC3_T") || h[0].equals("PC3_Wx")) for (int i = 2; i < h.length; i++) {   // 一格可能涵蓋好幾個小時
                String[] q = h[i].substring(h[i].indexOf('_') + 1).split("H");
                if (q.length < 2 || !dates.containsKey(q[0])) continue;
                try {
                    long at = f.parse(dates.get(q[0]) + " " + q[1]).getTime();
                    Integer t = integer(first(CELSIUS, m.group(2)));
                    if (h[0].equals("PC3_Wx")) icons.put(at, Weather.iconFor(first(TITLE, m.group(2)), m.group(2).contains("/night/"))); else if (t != null) temps.put(at, t);
                } catch (java.text.ParseException ignored) { }
            }
            if (h[0].equals("PC3_Po")) {
                Integer pop = integer(m.group(2).replace("%", ""));
                if (pop != null) try { w.rain.add(new Weather.Rain(f.parse(dates.get(s[0]) + " " + s[1]).getTime(), pop)); } catch (java.text.ParseException ignored) { }
            }
            String start = dates.get(s[0]) + " " + s[1], old = key.get(h[0]);
            // 取「已經開始的最後一格」；都還沒開始就取第一格
            if (old == null || (start.compareTo(cur) <= 0 && start.compareTo(old) > 0)) { key.put(h[0], start); pick.put(h[0], m.group(2)); }
        }
        for (Map.Entry<Long, Integer> e : temps.entrySet()) w.hours.add(new Weather.Hour(e.getKey(), e.getValue(), icons.getOrDefault(e.getKey(), "")));
        String wx = pick.getOrDefault("PC3_Wx", "");
        w.desc = first(TITLE, wx); w.icon = Weather.iconFor(w.desc, wx.contains("/night/"));
        w.temp = integer(first(CELSIUS, pick.getOrDefault("PC3_T", "")));
        w.feel = integer(first(CELSIUS, pick.getOrDefault("PC3_AT", "")));
        w.hum = integer(pick.getOrDefault("PC3_RH", "").replace("%", ""));
        Double ms = decimal(pick.getOrDefault("PC3_MS", ""));
        if (ms != null) { w.wind = (int) Math.round(ms * 3.6); w.windDir = pick.getOrDefault("PC3_WD", "").trim(); }
    }

    static void week(Weather w, String html, long now) {
        Map<String, Weather.Day> days = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : dates(html, now).entrySet()) {
            Weather.Day d = new Weather.Day(); d.date = e.getValue(); days.put(e.getKey(), d);
        }
        for (Matcher m = CELL.matcher(html); m.find(); ) {
            String[] h = m.group(1).trim().split("\\s+");
            if (h.length < 2) continue;
            Weather.Day d = days.get(h[1].substring(h[1].indexOf('_') + 1));
            if (d == null) continue;
            String v = m.group(2);
            switch (h[0]) {
                case "PC7_Wx":  // 白天在前，晚上在後；有白天就用白天
                    if (d.icon.isEmpty()) { d.desc = first(TITLE, v); d.icon = Weather.iconFor(d.desc, v.contains("/night/")); }
                    break;
                case "PC7_MaxT": { Integer t = integer(first(CELSIUS, v)); if (t != null && (d.hi == null || t > d.hi)) d.hi = t; break; }
                case "PC7_MinT": { Integer t = integer(first(CELSIUS, v)); if (t != null && (d.lo == null || t < d.lo)) d.lo = t; break; }
                case "PC7_Po": {
                    Integer p = integer(v.replace("%", "")), old = integer(d.pop);
                    if (p != null && (old == null || p > old)) d.pop = String.valueOf(p);
                    break;
                }
                default:
            }
        }
        for (Weather.Day d : days.values()) if (d.hi != null && d.lo != null) w.days.add(d);
    }

    private static final Pattern CODE = Pattern.compile("'(W\\d+)(?:-(\\d))?[^']*'");
    private static final Pattern NOTICE = Pattern.compile("'(W\\d+)':\\{\\s*'C':\\{\\s*'title':'([^']*)',\\s*'issued':'[^']*',\\s*'validto':'([^']*)'");

    /** 這個鄉鎮目前有效的特報。沒有特報時只讀一個小檔案 */
    static void alerts(Weather w, String js, Net net, long now) throws IOException {
        Matcher row = Pattern.compile("'" + w.tid + "'\\s*:\\s*\\[([^\\]]*)\\]").matcher(js);
        if (!row.find()) throw new IOException("特報格式改變");
        List<Weather.Alert> r = new ArrayList<>();
        Map<String, String[]> all = new HashMap<>();
        if (row.group(1).contains("'"))
            for (Matcher m = NOTICE.matcher(net.get("/Data/js/warn/Warning_Content.js")); m.find(); ) all.put(m.group(1), new String[]{m.group(2), m.group(3)});
        for (Matcher m = CODE.matcher(row.group(1)); m.find(); ) {
            String[] info = all.get(m.group(1));
            if (info == null) continue;
            long until = now + 6 * 3600000L;                        // 沒寫截止時間（例如颱風警報）就保留到下次更新
            try { until = format("yyyy/MM/dd HH:mm").parse(info[1]).getTime(); } catch (java.text.ParseException ignored) { }
            r.add(new Weather.Alert(level(m.group(1), m.group(2), info[0]), until));
        }
        w.alerts = r;
    }

    /** 有分級的特報用等級名稱，與氣象署網站一致 */
    private static String level(String code, String level, String title) {
        if (level == null) return title;
        int n = level.charAt(0) - '1';
        String kind = code.equals("W25") ? "陸上強風" : code.equals("W28") ? "低溫" : code.equals("W29") ? "高溫" : null;
        if (kind != null && n >= 0 && n < 3) return kind + "黃橙紅".charAt(n) + "色燈號";
        if (code.equals("W26") && n >= 0 && n < 4) return new String[]{"大雨", "豪雨", "大豪雨", "超大豪雨"}[n] + "特報";
        return title;
    }

    /** 鄉鎮即時氣溫、體感、濕度 */
    static void current(Weather w, String js, String tid) {
        String row = first(Pattern.compile("'" + tid + "'\\s*:\\s*\\{(.*?)\\}"), js);
        Integer t = integer(value(row, "C_T")), a = integer(value(row, "C_AT")), h = integer(value(row, "RH"));
        if (t != null) { w.temp = t; if (a != null) w.feel = a; if (h != null) w.hum = h; }
    }

    /** 最近測站的實測風與氣壓 */
    private static void observe(Context c, Weather w, Geo.Town town, Net net) {
        Map<String, String> files = new HashMap<>();
        List<Geo.Station> near = new ArrayList<>(Geo.stations(c));
        near.sort(Comparator.comparingDouble(s -> Geo.km(town.lon, town.lat, s.lon, s.lat)));
        boolean wind = false;
        for (Geo.Station s : near) {
            double km = Geo.km(town.lon, town.lat, s.lon, s.lat);
            if (km > PRESS_KM || (wind && w.press != null)) break;
            boolean needWind = !wind && km <= WIND_KM && s.cid.equals(town.cid), needPress = w.press == null && s.pressure;
            if (!needWind && !needPress) continue;
            if (!files.containsKey(s.cid)) {
                String t = "";
                try { t = net.get("/Data/js/Observe/County/" + s.cid + ".js"); } catch (IOException ignored) { }
                files.put(s.cid, t);
            }
            String row = station(files.get(s.cid), s.id);
            if (needWind) wind = wind(w, row);
            if (needPress) {
                Double p = decimal(first(Pattern.compile("'Pressure':\\{'C':'([^']*)'"), row));
                if (p != null && p > 940 && p < 1060) w.press = (int) Math.round(p);   // 高山測站的數值不是海平面氣壓，略過
            }
        }
    }

    static String station(String js, String id) {
        for (String l : js.split("\n")) if (l.contains("'StationID':'" + id + "'")) return l;
        return "";
    }

    static boolean wind(Weather w, String row) {
        Double ms = decimal(first(Pattern.compile("'Wind':\\{'MS':\\{'C':'([^']*)'"), row));
        if (ms == null) return false;
        String dir = first(Pattern.compile("'WindDir':\\{'C':'([^']*)'"), row).replace("-", "").trim();
        w.wind = (int) Math.round(ms * 3.6);
        w.windDir = dir.isEmpty() || dir.endsWith("風") ? dir : dir + "風";
        return true;
    }

    /** 網頁只有「月/日」，補上最接近現在的年份 */
    private static Map<String, String> dates(String html, long now) {
        Map<String, String> r = new LinkedHashMap<>();
        Calendar c = Calendar.getInstance(TAIPEI); c.setTimeInMillis(now);
        int y = c.get(Calendar.YEAR), mon = c.get(Calendar.MONTH) + 1;
        for (Matcher m = DATE.matcher(html); m.find(); ) {
            int mm = Integer.parseInt(m.group(2)), dd = Integer.parseInt(m.group(3));
            int yy = mm - mon > 6 ? y - 1 : mon - mm > 6 ? y + 1 : y;
            r.put(m.group(1), String.format(Locale.US, "%04d-%02d-%02d", yy, mm, dd));
        }
        return r;
    }

    static SimpleDateFormat format(String p) { SimpleDateFormat f = new SimpleDateFormat(p, Locale.TAIWAN); f.setTimeZone(TAIPEI); return f; }
    private static String value(String row, String k) { return first(Pattern.compile("'" + k + "':'([^']*)'"), row); }
    private static String first(Pattern p, String s) { Matcher m = p.matcher(s); return m.find() ? m.group(1).trim() : ""; }
    private static Integer integer(String s) { Double d = decimal(s); return d == null ? null : (int) Math.round(d); }
    private static Double decimal(String s) { try { return Double.valueOf(s.trim()); } catch (NumberFormatException e) { return null; } }
}
