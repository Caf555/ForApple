package tw.weatherclock.widget;

import android.content.*;

/** 使用者的設定與最近一次的天氣 */
final class Store {
    static final String[] STYLES = {"cute", "pro", "classic", "retro"};
    private final SharedPreferences p;
    Store(Context c) { p = c.getSharedPreferences("weatherclock", Context.MODE_PRIVATE); }

    String style() { return p.getString("style", "pro"); }
    String ink() { return p.getString("ink", "light"); }
    String bg() { return p.getString("bg", "none"); }
    boolean auto() { return p.getBoolean("auto", true); }
    String tid() { return p.getString("tid", null); }
    boolean failed() { return p.getBoolean("failed", false); }
    Weather weather() { return Weather.fromJson(p.getString("weather", null)); }

    void set(String k, String v) { p.edit().putString(k, v).apply(); }
    void set(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
}
