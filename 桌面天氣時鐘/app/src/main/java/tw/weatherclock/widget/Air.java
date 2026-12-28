package tw.weatherclock.widget;

import android.content.Context;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * 空氣品質指標（AQI）。臺灣用環境部空氣品質監測網（airtw.moenv.gov.tw）每小時的測站資料，不需要金鑰；
 * 國外，或環境部讀不到時，用 Open-Meteo 的美國標準 AQI（模式推估）。
 */
final class Air {
    static final long KEEP = 4 * 3600000L;     // 超過四小時的數字不再顯示
    private static final int[] TOP = {50, 100, 150, 200, 300};
    /** 官方六級的簡短說法，與唸給視障使用者聽的完整說法 */
    static final String[] WORD = {"良好", "普通", "稍差", "不良", "很差", "危害"},
            FULL = {"良好", "普通", "對敏感族群不健康", "對所有族群不健康", "非常不健康", "危害"};
    /** 圓點的顏色：綠黃橙紅紫褐紅，照官方分級；深色桌布用亮一點，淺色桌布用深一點 */
    static final int[] LIGHT = {0xFF4FDB7C, 0xFFFFD93B, 0xFFFF9A3D, 0xFFFF5F5F, 0xFFC58BFF, 0xFFD0637F}, DARK = {0xFF1B8A3C, 0xFFB58500, 0xFFD96400, 0xFFCC2828, 0xFF7B3FC4, 0xFF7E0023};

    static int level(int aqi) { int i = 0; while (i < TOP.length && aqi > TOP[i]) i++; return i; }

    /** 抓最新的數字放進 w。抓不到就沿用舊的，不影響天氣 */
    static void load(Context c, Weather w, Geo.Town town, OpenMeteo.Net net, Weather old, long now) {
        if (old != null) { w.aqi = old.aqi; w.aqiTime = old.aqiTime; w.aqiSite = old.aqiSite; }
        try { if (town != null && taiwan(c, w, town, net, now)) return; } catch (IOException ignored) { }
        if (town != null && w.aqi != null && now - w.aqiTime < KEEP) return;
        try { model(w, town == null ? w.tid : OpenMeteo.id(town.lat, town.lon), net); } catch (IOException ignored) { }
    }

    private static final Pattern SITE = Pattern.compile("\"txt\"\\s*:\\s*\"([^\" ]+) +(\\d+)");

    /** 檔案每小時一份，整點過後約二十分鐘才有，所以往前找三個小時 */
    static boolean taiwan(Context c, Weather w, Geo.Town town, OpenMeteo.Net net, long now) throws IOException {
        SimpleDateFormat f = Cwa.format("yyyyMMddHH");
        for (int i = 0; i < 3; i++) {
            long at = now / 3600000L * 3600000L - i * 3600000L;
            Map<String, Integer> aqi = new HashMap<>();
            for (Matcher m = SITE.matcher(net.get("https://airtw.moenv.gov.tw/json/AQI/Taiwan_" + f.format(new Date(at)) + ".json")); m.find(); ) aqi.put(m.group(1), Integer.parseInt(m.group(2)));
            if (aqi.isEmpty()) continue;                             // 還沒公布時，網站回傳的是錯誤網頁
            String site = site(c, town, aqi.keySet());
            if (site == null) return false;
            w.aqi = aqi.get(site); w.aqiTime = at; w.aqiSite = site;
            return true;
        }
        return false;
    }

    /** 這個鄉鎮的測站；沒有數字時（行動測站、儀器校正），改用 30 公里內最近鄉鎮的測站 */
    static String site(Context c, Geo.Town town, Set<String> has) {
        Map<String, String> of = new HashMap<>();
        for (String[] r : Geo.table(c, "air.tsv")) of.put(r[0], r[1]);
        String best = of.get(town.tid);
        if (has.contains(best)) return best;
        best = null; double min = 30;
        for (Geo.Town t : Geo.towns(c)) {
            double km = Geo.km(town.lon, town.lat, t.lon, t.lat);
            if (km < min && has.contains(of.get(t.tid))) { min = km; best = of.get(t.tid); }
        }
        return best;
    }

    static void model(Weather w, String tid, OpenMeteo.Net net) throws IOException {
        String[] p = tid.substring(OpenMeteo.ID.length()).split(",");
        try {
            JSONObject o = new JSONObject(net.get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=" + p[0] + "&longitude=" + p[1] + "&current=us_aqi&timeformat=unixtime")).getJSONObject("current");
            if (o.isNull("us_aqi")) return;
            w.aqi = (int) Math.round(o.getDouble("us_aqi")); w.aqiTime = o.getLong("time") * 1000; w.aqiSite = "";
        } catch (JSONException e) { throw new IOException("格式改變", e); }
    }
}
