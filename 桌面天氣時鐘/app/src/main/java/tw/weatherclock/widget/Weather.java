package tw.weatherclock.widget;

import org.json.*;
import java.util.*;

/** 一份天氣資料，存成 JSON 放在手機裡，沒有網路時照樣顯示。沒有的數值是 null 或空字串。 */
final class Weather {
    static final class Day { String date, icon = "", desc = "", pop = ""; Integer hi, lo; }

    /** 一則特報，until 之後不再顯示 */
    static final class Alert { final String title; final long until; Alert(String t, long u) { title = t; until = u; } }
    /** 某個整點的預報 */
    static final class Hour { final long start; final int temp; final String icon; Hour(long s, int t, String i) { start = s; temp = t; icon = i; } }
    /** 某個時段的降雨機率 */
    static final class Rain { final long start; final int pop; Rain(long s, int p) { start = s; pop = p; } }

    String tid, place, desc = "", icon = "", windDir = "", source = "";    // source：空白是氣象署，om 是 Open-Meteo
    Integer temp, feel, hum, press, wind;
    Integer aqi;                              // 空氣品質指標
    long time, aqiTime;
    String aqiSite = "";                      // 測站名稱；空白是 Open-Meteo 的推估
    final List<Day> days = new ArrayList<>();
    List<Alert> alerts;                       // null：這次沒抓到
    final List<Rain> rain = new ArrayList<>();
    final List<Hour> hours = new ArrayList<>();

    String toJson() {
        try {
            JSONObject o = new JSONObject().put("tid", tid).put("place", place).put("desc", desc).put("icon", icon).put("windDir", windDir)
                    .putOpt("temp", temp).putOpt("feel", feel).putOpt("hum", hum).putOpt("press", press).putOpt("wind", wind).put("time", time).putOpt("aqi", aqi).put("aqiTime", aqiTime).put("aqiSite", aqiSite);
            JSONArray a = new JSONArray();
            for (Day d : days) a.put(new JSONObject().put("date", d.date).put("icon", d.icon).put("desc", d.desc).put("pop", d.pop).putOpt("hi", d.hi).putOpt("lo", d.lo));
            JSONArray al = new JSONArray(), ra = new JSONArray(), ho = new JSONArray();
            for (Hour x : hours) ho.put(new JSONArray().put(x.start).put(x.temp).put(x.icon));
            if (alerts != null) for (Alert x : alerts) al.put(new JSONObject().put("title", x.title).put("until", x.until));
            for (Rain x : rain) ra.put(new JSONArray().put(x.start).put(x.pop));
            return o.put("days", a).put("alerts", al).put("rain", ra).put("hours", ho).put("source", source).toString();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static Weather fromJson(String s) {
        if (s == null) return null;
        try {
            JSONObject o = new JSONObject(s);
            Weather w = new Weather();
            w.tid = o.getString("tid"); w.place = o.getString("place"); w.desc = o.optString("desc"); w.icon = o.optString("icon");
            w.windDir = o.optString("windDir"); w.temp = num(o, "temp"); w.feel = num(o, "feel"); w.hum = num(o, "hum");
            w.press = num(o, "press"); w.wind = num(o, "wind"); w.time = o.getLong("time");
            w.aqi = num(o, "aqi"); w.aqiTime = o.optLong("aqiTime"); w.aqiSite = o.optString("aqiSite");
            JSONArray a = o.getJSONArray("days");
            for (int i = 0; i < a.length(); i++) {
                JSONObject j = a.getJSONObject(i); Day d = new Day();
                d.date = j.getString("date"); d.icon = j.optString("icon"); d.desc = j.optString("desc"); d.pop = j.optString("pop");
                d.hi = num(j, "hi"); d.lo = num(j, "lo"); w.days.add(d);
            }
            w.alerts = new ArrayList<>();
            JSONArray al = o.optJSONArray("alerts"), ra = o.optJSONArray("rain"), ho = o.optJSONArray("hours");
            w.source = o.optString("source");
            for (int i = 0; ho != null && i < ho.length(); i++) w.hours.add(new Hour(ho.getJSONArray(i).getLong(0), ho.getJSONArray(i).getInt(1), ho.getJSONArray(i).getString(2)));
            for (int i = 0; al != null && i < al.length(); i++) w.alerts.add(new Alert(al.getJSONObject(i).getString("title"), al.getJSONObject(i).getLong("until")));
            for (int i = 0; ra != null && i < ra.length(); i++) w.rain.add(new Rain(ra.getJSONArray(i).getLong(0), ra.getJSONArray(i).getInt(1)));
            return w;
        } catch (JSONException e) { return null; }
    }

    /** 目前有效的特報，例如「低溫橙色燈號」 */
    List<String> activeAlerts(long now) {
        List<String> r = new ArrayList<>();
        if (alerts != null) for (Alert a : alerts) if (a.until > now) r.add(a.title);
        return r;
    }

    /** 大約 n 小時後的整點預報：13:17 的 1 小時後是 14 時，13:40 的 1 小時後是 15 時 */
    Hour after(long now, int n) {
        long at = Math.round((now + n * 3600000L) / 3600000.0) * 3600000L;
        for (Hour h : hours) if (Math.abs(h.start - at) < 1800001L) return h;   // 有些時區差半小時
        return null;
    }

    static final int UMBRELLA = 50; static final long AHEAD = 12 * 3600000L;
    /** 未來 12 小時內第一個降雨機率達 50% 的時段；沒有就是 null */
    Rain umbrella(long now) {
        for (int i = 0; i < rain.size(); i++) {
            Rain r = rain.get(i);
            long end = i + 1 < rain.size() ? rain.get(i + 1).start : r.start + 3 * 3600000L;
            if (end <= now) continue;
            if (r.start > now + AHEAD) break;
            if (r.pop >= UMBRELLA) return r;
        }
        return null;
    }

    private static Integer num(JSONObject o, String k) { return o.has(k) ? o.optInt(k) : null; }

    /** 把氣象署的天氣文字（例如「多雲時陰短暫雨」）對應到圖示名稱。 */
    static String iconFor(String t, boolean night) {
        if (t.isEmpty()) return "";
        String sky = night ? "moon" : "sun";
        if (t.contains("雪")) return "snow";
        if (t.contains("雷")) return "thunder";
        if (t.contains("雨")) return t.contains("晴") ? sky + "_rain" : "rain";
        if (t.contains("霧") || t.contains("霾") || t.contains("塵")) return "fog";
        if (t.startsWith("陰")) return "overcast";
        if (t.startsWith("多雲")) return "cloud_" + sky;
        if (t.startsWith("晴")) return t.contains("雲") || t.contains("陰") ? sky + "_cloud" : sky;
        return "cloud_" + sky;
    }
}
