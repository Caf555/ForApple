package tw.weatherclock.widget;

import android.content.*;
import org.json.*;
import java.util.*;

/** 使用者的設定、預存地點，以及每個地點最近一次的天氣。全部只存在手機裡。 */
final class Store {
    static final String[] STYLES = {"cute", "pro", "classic", "paper"};
    static final String GPS = "gps";
    static final int MAX_PLACES = 5;

    /** 一個標籤：目前位置，或自訂地點 */
    static final class Slot {
        final String key, name, tid, zone;      // tid：鄉鎮代碼，或國外的 om:緯度,經度
        Slot(String key, String name, String tid) { this(key, name, tid, "Asia/Taipei"); }
        Slot(String key, String name, String tid, String zone) { this.key = key; this.name = name; this.tid = tid; this.zone = zone; }
        /** 這個地點的時區：預存地點固定；目前位置跟著手機，出國時就是當地時間 */
        String zone() { return gps() ? TimeZone.getDefault().getID() : zone; }
        boolean gps() { return key.equals(GPS); }
        String icon() { return !gps() && OpenMeteo.is(tid) ? "star" : gps() ? "pin" : name.contains("家") ? "home" : name.contains("班") || name.contains("公司") ? "work" : "star"; }
    }

    private final Context c;
    private final SharedPreferences p;
    Store(Context c) {
        this.c = c; p = c.getSharedPreferences("weatherclock", Context.MODE_PRIVATE);
        synchronized (Store.class) { if (p.getInt("version", 0) < 2) migrate(); if (p.getInt("version", 0) < 3) rename(); }
    }

    /** 從 1.0、1.1 版升級：復古換成剪紙；原本自選的鄉鎮變成一個預存地點 */
    private void migrate() {
        SharedPreferences.Editor e = p.edit().putInt("version", 2);
        if ("retro".equals(p.getString("style", ""))) e.putString("style", "paper");
        String tid = p.getString("tid", null);
        Weather w = weather0("weather");
        if (w != null) e.putString("weather_" + w.tid, w.toJson()).remove("weather");
        Geo.Town t = tid == null ? null : Geo.byId(c, tid);
        if (!p.getBoolean("auto", true)) {
            if (t == null) e.putBoolean("auto", true);
            else e.putString("places", json(Collections.singletonList(new Slot("p1", t.name, tid)))).remove("tid");
        }
        e.commit();
    }

    /** 1.3.3 以前，換了城市名稱不會跟著換（名稱「沖繩」、實際是蘇黎世），改成實際的城市 */
    private void rename() {
        List<Slot> l = places();
        for (int i = 0; i < l.size(); i++) l.set(i, honest(l.get(i)));
        p.edit().putInt("version", 3).putString("places", json(l)).commit();
    }

    /** 名稱是「另一個」內建城市時，改用實際地點的名稱；住家、出差這類自取的名稱不動 */
    Slot honest(Slot s) {
        String real = OpenMeteo.is(s.tid) ? OpenMeteo.brief(OpenMeteo.city(c, s.tid)) : "";
        Geo.Town t = Geo.byId(c, s.tid);
        if (t != null) real = OpenMeteo.brief(t.name);
        if (real.isEmpty() || real.equals(s.name)) return s;
        for (OpenMeteo.City x : OpenMeteo.builtin(c, "")) if (OpenMeteo.brief(x.name).equals(s.name)) return new Slot(s.key, real, s.tid, s.zone);
        return s;
    }

    /** 手機時間和臺灣不同，代表人在國外；定位更新前，不能再用臺灣的鄉鎮當作目前位置 */
    static boolean abroad() {
        long now = System.currentTimeMillis();
        return TimeZone.getDefault().getOffset(now) != Cwa.TAIPEI.getOffset(now);
    }

    String style() { return p.getString("style", "pro"); }
    String ink() { return p.getString("ink", "light"); }
    String bg() { return p.getString("bg", "none"); }
    String size() { return p.getString("size", "m"); }
    String font() { return p.getString("font", "auto"); }
    String weight() { return p.getString("weight", "normal"); }
    float scale() { switch (size()) { case "s": return .88f; case "l": return 1.16f; case "xl": return 1.34f; default: return 1; } }
    /** 時間的倍率。「跟著字體大小」時依字體大小，也可以單獨指定 */
    float clock() {
        String t = time().equals("auto") ? size() : time();
        switch (t) { case "s": return .8f; case "l": return 1.24f; case "xl": return 1.5f; default: return 1; }
    }
    String time() { return p.getString("time", "auto"); }
    String calendar() { return p.getString("calendar", "both"); }
    /** 實際使用的字型；「跟隨風格」時依圖示風格決定 */
    String face() {
        if (!font().equals("auto")) return font();
        switch (style()) { case "cute": return "hand"; case "paper": return "serif"; case "classic": return "sans"; default: return "pro"; }
    }
    boolean auto() { return p.getBoolean("auto", true); }
    boolean show(String what) { return p.getBoolean("show_" + what, true); }

    // ---------- 地點 ----------
    String tid() { return p.getString("tid", null); }
    List<Slot> places() {
        List<Slot> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("places", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); r.add(new Slot(o.getString("key"), o.getString("name"), o.getString("tid"), o.optString("zone", "Asia/Taipei"))); }
        } catch (JSONException ignored) { }
        return r;
    }
    void places(List<Slot> l) { set("places", json(l)); }
    private static String json(List<Slot> l) {
        JSONArray a = new JSONArray();
        try { for (Slot s : l) a.put(new JSONObject().put("key", s.key).put("name", s.name).put("tid", s.tid).put("zone", s.zone)); } catch (JSONException e) { throw new IllegalStateException(e); }
        return a.toString();
    }
    List<Slot> slots() {
        List<Slot> r = new ArrayList<>(places());
        if (auto() || r.isEmpty()) {
            String tid = abroad() && !OpenMeteo.is(tid()) ? null : tid();
            Geo.Town t = tid == null ? null : Geo.byId(c, tid);
            r.add(0, new Slot(GPS, t == null ? "目前位置" : t.name, tid));
        }
        return r;
    }
    /** 每個桌面工具各自記住選了哪個標籤 */
    int tab(int widget) {
        String k = p.getString("tab_" + widget, "");
        List<Slot> l = slots();
        for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(k)) return i;
        return 0;
    }
    /** 多地點時鐘目前的預設格數 */
    int rows() { return p.getInt("rows", 0); }
    void rows(int n) { p.edit().putInt("rows", n).apply(); }
    void tab(int widget, String key) { set("tab_" + widget, key); }

    // ---------- 天氣 ----------
    Weather weather(String tid) { return tid == null ? null : weather0("weather_" + tid); }
    private Weather weather0(String k) { return Weather.fromJson(p.getString(k, null)); }
    boolean failed(String tid) { return tid != null && p.getBoolean("failed_" + tid, false); }
    void failed(String tid, boolean v) { set("failed_" + tid, v); }
    void weather(Weather w) { set("weather_" + w.tid, w.toJson()); }
    /** 清掉已經不用的地點 */
    void tidy() {
        Set<String> keep = new HashSet<>();
        for (Slot s : slots()) if (s.tid != null) keep.add(s.tid);
        if (tid() != null) keep.add(tid());
        SharedPreferences.Editor e = p.edit();
        for (String k : p.getAll().keySet()) if ((k.startsWith("weather_") || k.startsWith("failed_")) && !keep.contains(k.substring(k.indexOf('_') + 1))) e.remove(k);
        e.apply();
    }

    void set(String k, String v) { p.edit().putString(k, v).apply(); }
    void set(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    void remove(String k) { p.edit().remove(k).apply(); }
}
