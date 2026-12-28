package tw.weatherclock.widget;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * 備援天氣（open-meteo.com，免金鑰，限非商業用途，資料授權 CC BY 4.0）。
 * 用在氣象署沒有資料的地方：國外，或氣象署網站讀不到的時候。
 */
final class OpenMeteo {
    static final String ID = "om:";
    interface Net { String get(String url) throws IOException; }

    static final Net HTTP = url -> {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setRequestProperty("User-Agent", "WeatherClockWidget/1.0 (Android)");
        h.setConnectTimeout(10000); h.setReadTimeout(10000);
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream in = h.getInputStream()) { byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n); }
            return b.toString(StandardCharsets.UTF_8.name());
        } finally { h.disconnect(); }
    };

    /** 國外地點的代碼就是座標。只取到小數一位（約 10 公里），不送出精確位置 */
    static String id(double lat, double lon) { return String.format(Locale.US, ID + "%.1f,%.1f", lat, lon); }
    static boolean is(String tid) { return tid != null && tid.startsWith(ID); }

    static Weather load(String tid, Net net, long now) throws IOException {
        String[] p = tid.substring(ID.length()).split(",");
        return parse(tid, net.get("https://api.open-meteo.com/v1/forecast?latitude=" + p[0] + "&longitude=" + p[1]
                + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,pressure_msl,wind_speed_10m,wind_direction_10m"
                + "&hourly=temperature_2m,weather_code,precipitation_probability,is_day"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                + "&timezone=auto&timeformat=unixtime&forecast_days=7"), now);
    }

    static Weather parse(String tid, String json, long now) throws IOException {
        try {
            JSONObject o = new JSONObject(json), cur = o.getJSONObject("current"), h = o.getJSONObject("hourly"), d = o.getJSONObject("daily");
            Weather w = new Weather();
            w.tid = tid; w.place = ""; w.time = now; w.source = "om"; w.alerts = new ArrayList<>();
            w.temp = num(cur, "temperature_2m"); w.feel = num(cur, "apparent_temperature"); w.hum = num(cur, "relative_humidity_2m");
            w.press = num(cur, "pressure_msl"); w.wind = num(cur, "wind_speed_10m");
            Integer dir = num(cur, "wind_direction_10m");
            if (dir != null) w.windDir = WIND[(int) Math.round(dir / 22.5) % 16] + "風";
            w.desc = desc(cur.optInt("weather_code", -1)); w.icon = Weather.iconFor(w.desc, cur.optInt("is_day", 1) == 0);
            JSONArray t = h.getJSONArray("time");
            for (int i = 0; i < t.length(); i++) {
                long at = t.getLong(i) * 1000;
                if (at < now - 3600000L || at > now + 48 * 3600000L) continue;
                Integer temp = num(h, "temperature_2m", i), pop = num(h, "precipitation_probability", i), code = num(h, "weather_code", i), day = num(h, "is_day", i);
                if (temp != null) w.hours.add(new Weather.Hour(at, temp, Weather.iconFor(desc(code == null ? -1 : code), day != null && day == 0)));
                if (pop != null) w.rain.add(new Weather.Rain(at, pop));
            }
            // 每日的時間是當地零時；用該地時區換成日期
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setTimeZone(new SimpleTimeZone(o.getInt("utc_offset_seconds") * 1000, "local"));
            JSONArray days = d.getJSONArray("time");
            for (int i = 0; i < days.length(); i++) {
                Weather.Day x = new Weather.Day();
                x.date = f.format(new Date(days.getLong(i) * 1000));
                x.hi = num(d, "temperature_2m_max", i); x.lo = num(d, "temperature_2m_min", i);
                Integer pop = num(d, "precipitation_probability_max", i), code = num(d, "weather_code", i);
                x.pop = pop == null ? "" : String.valueOf(pop); x.desc = desc(code == null ? -1 : code); x.icon = Weather.iconFor(x.desc, false);
                if (x.hi != null && x.lo != null) w.days.add(x);
            }
            if (w.temp == null || w.days.isEmpty()) throw new IOException("資料不完整");
            return w;
        } catch (JSONException e) { throw new IOException("格式改變", e); }
    }

    private static final String[] WIND = {"北", "北北東", "東北", "東北東", "東", "東南東", "東南", "南南東", "南", "南南西", "西南", "西南西", "西", "西北西", "西北", "北北西"};

    /** 世界氣象組織（WMO）天氣代碼 */
    static String desc(int code) {
        switch (code) {
            case 0: return "晴";
            case 1: return "晴時多雲";
            case 2: return "多雲";
            case 3: return "陰";
            case 45: case 48: return "霧";
            case 51: case 53: case 55: return "毛毛雨";
            case 56: case 57: case 66: case 67: return "凍雨";
            case 61: return "小雨";
            case 63: return "中雨";
            case 65: return "大雨";
            case 71: case 73: case 75: case 77: return "下雪";
            case 80: case 81: return "陣雨";
            case 82: return "大陣雨";
            case 85: case 86: return "陣雪";
            case 95: return "雷雨";
            case 96: case 99: return "雷雨冰雹";
            default: return "";
        }
    }

    private static Integer num(JSONObject o, String k) { return o.isNull(k) ? null : (int) Math.round(o.optDouble(k)); }
    private static Integer num(JSONObject o, String k, int i) { JSONArray a = o.optJSONArray(k); return a == null || a.isNull(i) ? null : (int) Math.round(a.optDouble(i)); }

    // ---------- 國外城市 ----------
    static final class City {
        final String name, country, tid, zone;
        City(String n, String cc, double lat, double lon, String z) {
            name = n; country = new Locale("", cc).getDisplayCountry(Locale.TAIWAN); tid = id(lat, lon); zone = z;
        }
        /** 已存的地點，只知道使用者取的名稱 */
        City(Store.Slot s) { name = s.name; country = "目前設定"; tid = s.tid; zone = s.zone; }
        @Override public String toString() { return name + "（" + country + "）"; }
    }

    /** 代碼對應的內建城市名稱；上網搜尋來的城市沒有記錄，回傳空字串 */
    static String city(Context c, String tid) {
        for (City x : builtin(c, "")) if (x.tid.equals(tid)) return x.name;
        return "";
    }
    /** 標籤放得下的短名稱：去掉括號，最多 5 個字 */
    static String brief(String n) { n = n.replaceAll("（.*", ""); return n.length() > 5 ? n.substring(0, 5) : n; }

    /** 先找內建清單（臺灣慣用譯名），打國名也可以 */
    static List<City> builtin(Context c, String q) {
        List<City> r = new ArrayList<>();
        q = q.trim().replace('台', '臺');
        for (String[] f : Geo.table(c, "cities.tsv")) {
            City x = new City(f[0], f[1], Double.parseDouble(f[2]), Double.parseDouble(f[3]), f[4]);
            if (q.isEmpty() || x.name.contains(q) || x.country.contains(q)) r.add(x);
        }
        return r;
    }

    /** 內建清單沒有的，上網查。臺灣的地名不列，因為臺灣要用氣象署的鄉鎮 */
    static List<City> search(String q, Net net) throws IOException {
        List<City> r = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(net.get("https://geocoding-api.open-meteo.com/v1/search?count=10&language=en&name=" + URLEncoder.encode(q.trim(), "UTF-8"))).optJSONArray("results");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String cc = o.optString("country_code"), zone = o.optString("timezone").replace("Europe/Kyiv", "Europe/Kiev");
                if (cc.equals("TW") || zone.isEmpty() || !zone.equals(TimeZone.getTimeZone(zone).getID())) continue;
                r.add(new City(o.getString("name"), cc, o.getDouble("latitude"), o.getDouble("longitude"), zone));
            }
        } catch (JSONException e) { throw new IOException(e); }
        return r;
    }
}
