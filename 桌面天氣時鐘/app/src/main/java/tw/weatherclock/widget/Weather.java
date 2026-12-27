package tw.weatherclock.widget;

import org.json.*;
import java.util.*;

/** 一份天氣資料，存成 JSON 放在手機裡，沒有網路時照樣顯示。沒有的數值是 null 或空字串。 */
final class Weather {
    static final class Day { String date, icon = "", desc = "", pop = ""; Integer hi, lo; }

    String tid, place, desc = "", icon = "", windDir = "";
    Integer temp, feel, hum, press, wind;
    long time;
    final List<Day> days = new ArrayList<>();

    String toJson() {
        try {
            JSONObject o = new JSONObject().put("tid", tid).put("place", place).put("desc", desc).put("icon", icon).put("windDir", windDir)
                    .putOpt("temp", temp).putOpt("feel", feel).putOpt("hum", hum).putOpt("press", press).putOpt("wind", wind).put("time", time);
            JSONArray a = new JSONArray();
            for (Day d : days) a.put(new JSONObject().put("date", d.date).put("icon", d.icon).put("desc", d.desc).put("pop", d.pop).putOpt("hi", d.hi).putOpt("lo", d.lo));
            return o.put("days", a).toString();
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
            JSONArray a = o.getJSONArray("days");
            for (int i = 0; i < a.length(); i++) {
                JSONObject j = a.getJSONObject(i); Day d = new Day();
                d.date = j.getString("date"); d.icon = j.optString("icon"); d.desc = j.optString("desc"); d.pop = j.optString("pop");
                d.hi = num(j, "hi"); d.lo = num(j, "lo"); w.days.add(d);
            }
            return w;
        } catch (JSONException e) { return null; }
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
