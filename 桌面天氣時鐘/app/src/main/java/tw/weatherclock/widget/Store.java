package tw.weatherclock.widget;

import android.content.*;
import org.json.*;
import java.util.*;

/** 使用者的設定、預存地點，以及每個地點最近一次的天氣。全部只存在手機裡。 */
final class Store {
    static final String[] STYLES = {"cute", "pro", "classic", "paper"};
    static final String GPS = "gps";
    static final int MAX_PLACES = 3;

    /** 一個標籤：目前位置，或自訂地點 */
    static final class Slot {
        final String key, name, tid;
        Slot(String key, String name, String tid) { this.key = key; this.name = name; this.tid = tid; }
        /** 這個地點的時區：預存地點都在臺灣；目前位置跟著手機，出國時就是當地時間 */
        String zone() { return gps() ? TimeZone.getDefault().getID() : "Asia/Taipei"; }
        boolean gps() { return key.equals(GPS); }
        String icon() { return gps() ? "pin" : name.contains("家") ? "home" : name.contains("班") || name.contains("公司") ? "work" : "star"; }
    }

    private final Context c;
    private final SharedPreferences p;
    Store(Context c) {
        this.c = c; p = c.getSharedPreferences("weatherclock", Context.MODE_PRIVATE);
        synchronized (Store.class) { if (p.getInt("version", 0) < 2) migrate(); }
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

    /** 手機時間和臺灣不同，代表人在國外：目前位置沒有氣象署天氣，只顯示當地時間 */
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
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); r.add(new Slot(o.getString("key"), o.getString("name"), o.getString("tid"))); }
        } catch (JSONException ignored) { }
        return r;
    }
    void places(List<Slot> l) { set("places", json(l)); }
    private static String json(List<Slot> l) {
        JSONArray a = new JSONArray();
        try { for (Slot s : l) a.put(new JSONObject().put("key", s.key).put("name", s.name).put("tid", s.tid)); } catch (JSONException e) { throw new IllegalStateException(e); }
        return a.toString();
    }
    List<Slot> slots() {
        List<Slot> r = new ArrayList<>(places());
        if (auto() || r.isEmpty()) {
            String tid = abroad() ? null : tid();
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
