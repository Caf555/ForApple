package tw.weatherclock.widget;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.graphics.Typeface;
import android.os.*;
import android.text.*;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;

/** 把設定與天氣畫成桌面工具，字級依工具的實際大小計算。 */
final class Renderer {
    static final int[] DAY = {R.id.day0, R.id.day1, R.id.day2, R.id.day3, R.id.day4};
    static final int[] NAME = {R.id.day0_name, R.id.day1_name, R.id.day2_name, R.id.day3_name, R.id.day4_name};
    static final int[] ICON = {R.id.day0_icon, R.id.day1_icon, R.id.day2_icon, R.id.day3_icon, R.id.day4_icon};
    static final int[] TEMP = {R.id.day0_temp, R.id.day1_temp, R.id.day2_temp, R.id.day3_temp, R.id.day4_temp};
    static final int[] POP = {R.id.day0_pop, R.id.day1_pop, R.id.day2_pop, R.id.day3_pop, R.id.day4_pop};

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : ids(c)) update(c, m, id);
    }

    /** 桌面上所有的工具，5×3 與 5×2 都算 */
    static int[] ids(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] a = m.getAppWidgetIds(new ComponentName(c, WeatherWidget.class)), b = m.getAppWidgetIds(new ComponentName(c, CompactWidget.class));
        int[] r = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    static void update(Context c, AppWidgetManager m, int id) {
        Bundle o = m.getAppWidgetOptions(id);
        int minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH);
        int minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT), maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        // 直拿時寬度最小、高度最大；橫拿相反
        AppWidgetProviderInfo info = m.getAppWidgetInfo(id);
        boolean two = info != null && info.provider.getClassName().equals(CompactWidget.class.getName());
        int h = two ? 165 : 260;
        RemoteViews tall = draw(c, minW > 0 ? minW : 340, maxH > 0 ? maxH : h, two);
        RemoteViews flat = draw(c, maxW > 0 ? maxW : 340, minH > 0 ? minH : h, two);
        m.updateAppWidget(id, new RemoteViews(flat, tall));
    }

    /** 依高度選版面：拉矮就用精簡版，拉高就用完整版。two：從 5×2 放上來的，拉到明顯夠高才換成完整版 */
    static RemoteViews draw(Context c, float w, float h, boolean two) { return h < (two ? 225 : 175) ? compact(c, w, h) : full(c, w, h); }

    /** 5×2 精簡版 */
    private static RemoteViews compact(Context c, float w, float h) {
        Store s = new Store(c);
        Weather d = s.weather();
        String style = s.style();
        RemoteViews v = base(c, s, "compact_");
        long now = System.currentTimeMillis();
        List<Weather.Day> days = d == null ? new ArrayList<>() : coming(d, now);
        Weather.Day today = !days.isEmpty() && name(days.get(0).date, now).equals("今天") ? days.remove(0) : null;

        // ---------- 大小（比重對應 make_layouts.py 的 compact）----------
        boolean week = h >= 122 && !days.isEmpty();
        float body = h - 9, main = week ? body * 1.9f / 2.9f : body, fore = body - main, x = w / 345, rest = w - 12 - 52;
        float clockW = rest * 1.2f / 2.65f - 13, textW = (rest * 1.45f / 2.65f - 14) * .62f - 1, dayW = ((w - 12) / 4 - 3) * .62f - 1;
        Ruler txt = new Ruler(style, false), bold = new Ruler(style, true), num = new Ruler(style.equals("pro") ? "light" : style, false);

        float head = clamp(Math.min(Math.min(16 * x, main * .22f), txt.fit("12月28日 週三上午", clockW - 7)), 9.5f, 24);
        size(v, head, R.id.date, R.id.ampm);
        size(v, clamp(Math.min(Math.min(56 * x, (main - head * txt.height - 1) / num.height), num.fit("20:08", clockW)), 20, 92), R.id.time);

        String temp = d == null ? "" : d.temp + "°", feel = d == null || d.feel == null ? "" : "體感" + d.feel + "°", desc = d == null ? "點更新" : d.desc;
        String rain = today == null || today.pop.isEmpty() ? "" : " 雨" + today.pop + "%", range = today == null ? "" : today.hi + "°/" + today.lo + "°" + rain;
        if (today != null && txt.fit(range, textW) < 11) range = today.hi + "°/" + today.lo + "°";
        float big = clamp(Math.min(30 * x, main * .34f), 18, 44);
        float small = Math.min(14 * x, txt.fit(feel, textW - 5 - bold.width(temp, big)));
        if (small < 10.5f) {                                          // 氣溫旁放不下，就接在天氣描述後面；再放不下就省略，不硬縮
            if (!feel.isEmpty() && bold.fit(desc + " " + feel, textW) >= 12.5f * Math.min(1, x)) desc += " " + feel;
            feel = ""; small = 12;
        }
        float info = Math.min(Math.min(14.5f * x, txt.fit(range, textW)), (main - 3 - big * bold.height) / (2.15f * bold.height));
        info = clamp(info, 9.5f, 20);
        size(v, big, R.id.now_temp);
        size(v, small, R.id.now_feel);
        size(v, info, R.id.now_range);
        size(v, clamp(Math.min(info * 1.15f, bold.fit(desc, textW)), 9.5f, 23), R.id.now_desc);
        float day = Math.min(15 * x, bold.fit("28°/28°", dayW));
        for (int i = 0; i < Math.min(4, days.size()); i++) day = Math.min(day, bold.fit(days.get(i).hi + "°/" + days.get(i).lo + "°", dayW));
        size(v, clamp(Math.min(day, (fore - 2) / (2 * bold.height)), 9.5f, 22), NAME[0], NAME[1], NAME[2], NAME[3], TEMP[0], TEMP[1], TEMP[2], TEMP[3]);
        float tag = clamp(Math.min(12.5f, (main / 2 - 21) / bold.height), 9.5f, 12.5f);

        // ---------- 內容 ----------
        String place = d == null ? "設定" : d.place.substring(d.place.indexOf(' ') + 1);
        size(v, Math.min(tag, bold.fit(place, 51)), R.id.place);
        v.setTextViewText(R.id.place, place);
        // 平常顯示更新時間；抓不到新資料時明講，不讓人誤以為是最新的
        String stamp = d == null ? "更新" : s.failed() ? "未更新" : Cwa.format(now - d.time > 12 * 3600000L ? "M/d" : "HH:mm").format(new Date(d.time));
        size(v, Math.min(tag, bold.fit(stamp, 51)), R.id.updated);
        v.setTextViewText(R.id.updated, stamp);
        icon(c, v, R.id.now_icon, icons(s), d == null ? "cloud_sun" : d.icon);
        text(v, R.id.now_temp, temp);
        text(v, R.id.now_feel, feel);
        text(v, R.id.now_desc, desc);
        text(v, R.id.now_range, range);
        v.setViewVisibility(R.id.forecast, week ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) {
            if (i >= days.size()) { v.setViewVisibility(DAY[i], View.INVISIBLE); continue; }
            Weather.Day n = days.get(i);
            v.setViewVisibility(DAY[i], View.VISIBLE);
            v.setTextViewText(NAME[i], name(n.date, now));
            v.setTextViewText(TEMP[i], n.hi + "°/" + n.lo + "°");
            icon(c, v, ICON[i], icons(s), n.icon);
            v.setContentDescription(DAY[i], describe(n, now));
        }
        taps(c, v, d);
        return v;
    }

    private static String icons(Store s) { return s.style().equals("pro") && s.ink().equals("dark") ? "prodark" : s.style(); }

    private static RemoteViews base(Context c, Store s, String kind) {
        RemoteViews v = new RemoteViews(c.getPackageName(), res(c, "layout", kind + s.ink() + "_" + s.style()));
        v.setInt(android.R.id.background, "setBackgroundResource", res(c, "drawable", s.bg().equals("none") ? "bg_none" : "bg_" + s.ink() + "_" + s.bg()));
        return v;
    }

    private static String describe(Weather.Day n, long now) {
        return name(n.date, now) + " " + n.desc + "，最高 " + n.hi + " 度，最低 " + n.lo + " 度" + (n.pop.isEmpty() ? "" : "，降雨機率 " + n.pop + "%");
    }

    /** 5×3 完整版 */
    private static RemoteViews full(Context c, float w, float h) {
        Store s = new Store(c);
        Weather d = s.weather();
        String style = s.style(), icons = icons(s);
        RemoteViews v = base(c, s, "widget_");

        // ---------- 大小 ----------
        boolean week = h >= 170 && d != null;
        float body = h - 54, main = week ? body * 1.25f / 2.25f : body, fore = body - main, x = w / 345;
        boolean brief = main < 92;                                  // 高度不夠：合併成三行，字才不會太小
        // 各欄可用寬度，對應 make_layouts.py 的比重與留白
        float clockW = (w - 12) * 1.4f / 3.4f - 13, nowW = (w - 12) * 2 / 3.4f - 8, detailW = (nowW - 8) / 1.7f - 1, tempW = (nowW - 8) * .7f / 1.7f, dayW = (w - 12) / 5 - 6;
        Ruler txt = new Ruler(style, false), bold = new Ruler(style, true), num = new Ruler(style.equals("pro") ? "light" : style, false);

        String feel = d == null || d.feel == null ? "" : "體感 " + d.feel + "°", hum = d == null || d.hum == null ? "" : "濕度 " + d.hum + "%";
        String press = d == null || d.press == null ? "" : "氣壓 " + d.press + " hPa", wind = d == null || d.wind == null ? "" : (d.windDir.isEmpty() ? "風速" : d.windDir) + " " + d.wind + "km/h";
        String first = feel;
        if (brief) {
            String both = feel + " " + hum.replace(" ", "");
            if (txt.fit(both, detailW) >= 11) first = both.trim();
            hum = press = "";
        }
        if (txt.fit(wind, detailW) < 11 && d != null && d.wind != null) wind = "風速 " + d.wind + "km/h";
        float line = Math.min(15f * x, (main - (brief ? 6 : 13)) / ((brief ? 3.2f : 5.2f) * txt.height));
        for (String t : new String[]{first, hum, press, wind}) line = Math.min(line, txt.fit(t, detailW));
        line = clamp(line, 9.5f, 20);
        float head = clamp(Math.min(Math.min(16 * x, main * .2f), txt.fit("12月28日 週三上午", clockW - 7)), 9.5f, 24);
        float digits = clamp(Math.min(Math.min(56 * x, (main - head * txt.height - 2) / num.height), num.fit("20:08", clockW)), 20, 92);
        float day = Math.min(14 * x, bold.fit("28° / 28°", dayW));
        if (d != null) for (Weather.Day n : d.days) day = Math.min(day, bold.fit(n.hi + "° / " + n.lo + "°", dayW));
        boolean pop = fore >= 76;
        day = clamp(Math.min(day, (fore - 7) * .66f / ((pop ? 2.9f : 2) * bold.height)), 9.5f, 19);
        size(v, digits, R.id.time);
        size(v, head, R.id.date, R.id.ampm);
        size(v, clamp(Math.min(Math.min(28 * x, main * .3f), bold.fit(d == null ? "20°" : d.temp + "°", tempW)), 14, 44), R.id.now_temp);
        size(v, Math.min(line * 1.2f, Math.max(line, bold.fit(d == null ? "尚無資料" : d.desc, detailW))), R.id.now_desc);
        size(v, line, R.id.now_feel, R.id.now_hum, R.id.now_press, R.id.now_wind);
        size(v, clamp(16 * x, 13, 20), R.id.place);
        size(v, clamp(13 * x, 11, 16), R.id.updated);
        for (int i = 0; i < 5; i++) { size(v, day, NAME[i], TEMP[i]); size(v, day * .9f, POP[i]); }

        // ---------- 內容 ----------
        v.setTextViewText(R.id.place, d == null ? "點這裡設定地點" : d.place);
        v.setTextViewText(R.id.updated, d == null ? "更新" : updated(d, s.failed()));
        v.setViewVisibility(R.id.forecast, week ? View.VISIBLE : View.GONE);
        if (d == null) {
            v.setTextViewText(R.id.now_desc, "尚無資料");
            v.setTextViewText(R.id.now_feel, "請點右上角更新");
            for (int id : new int[]{R.id.now_hum, R.id.now_press, R.id.now_wind, R.id.now_temp}) v.setTextViewText(id, "");
            v.setImageViewResource(R.id.now_icon, res(c, "drawable", "ic_" + icons + "_cloud_sun"));
        } else {
            icon(c, v, R.id.now_icon, icons, d.icon);
            v.setTextViewText(R.id.now_temp, d.temp + "°");
            v.setTextViewText(R.id.now_desc, d.desc);
            text(v, R.id.now_feel, first);
            text(v, R.id.now_hum, hum);
            text(v, R.id.now_press, press);
            text(v, R.id.now_wind, wind);
            List<Weather.Day> days = coming(d, System.currentTimeMillis());
            for (int i = 0; i < 5; i++) {
                if (i >= days.size()) { v.setViewVisibility(DAY[i], View.INVISIBLE); continue; }
                Weather.Day n = days.get(i);
                String name = name(n.date, System.currentTimeMillis());
                v.setViewVisibility(DAY[i], View.VISIBLE);
                v.setTextViewText(NAME[i], name);
                icon(c, v, ICON[i], icons, n.icon);
                v.setTextViewText(TEMP[i], n.hi + "° / " + n.lo + "°");
                v.setTextViewText(POP[i], n.pop.isEmpty() ? "雨" : "雨 " + n.pop + "%");   // 較遠的日期沒有降雨機率，留白但保持對齊
                v.setViewVisibility(POP[i], !pop ? View.GONE : n.pop.isEmpty() ? View.INVISIBLE : View.VISIBLE);
                v.setContentDescription(DAY[i], describe(n, System.currentTimeMillis()));
            }
        }

        taps(c, v, d);
        return v;
    }

    private static void taps(Context c, RemoteViews v, Weather d) {
        if (d != null) v.setContentDescription(R.id.now_box, "目前天氣 " + d.desc + "，氣溫 " + d.temp + " 度" + (d.feel == null ? "" : "，體感 " + d.feel + " 度") + (d.hum == null ? "" : "，濕度 " + d.hum + "%") + "。點一下開啟中央氣象署 App");
        PendingIntent cwa = tap(c, 2, new Intent(c, OpenActivity.class).setAction(OpenActivity.WEATHER));
        v.setOnClickPendingIntent(R.id.clock_box, tap(c, 1, new Intent(c, OpenActivity.class).setAction(OpenActivity.CLOCK)));
        v.setOnClickPendingIntent(R.id.now_box, cwa);
        v.setOnClickPendingIntent(R.id.forecast, cwa);
        v.setOnClickPendingIntent(R.id.place_box, tap(c, 3, new Intent(c, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
        v.setOnClickPendingIntent(R.id.refresh_box, tap(c, 4, new Intent(c, RefreshActivity.class)));
        v.setContentDescription(R.id.clock_box, "日期與時間。點一下開啟鬧鐘");
        v.setContentDescription(R.id.place_box, (d == null ? "尚未設定地點" : d.place) + "。點一下開啟設定");
        v.setContentDescription(R.id.refresh_box, d == null ? "更新天氣" : "更新天氣。上次更新 " + Cwa.format("M月d日 HH:mm").format(new Date(d.time)));
    }

    /** 量測字型實際的寬與高（各廠牌手機的字型不同），換算成放得下的字級 */
    private static final class Ruler {
        final TextPaint p = new TextPaint();
        final float height;
        Ruler(String style, boolean bold) {
            String f = style.equals("cute") ? "casual" : style.equals("retro") || style.equals("paper") ? "serif" : style.equals("light") ? "sans-serif-light" : "sans-serif";
            p.setTypeface(Typeface.create(f, bold ? Typeface.BOLD : Typeface.NORMAL));
            p.setTextSize(100);
            String s = style.equals("light") ? "20:08" : "20:08月";
            StaticLayout.Builder b = StaticLayout.Builder.obtain(s, 0, s.length(), p, 10000).setIncludePad(false);
            if (Build.VERSION.SDK_INT >= 28) b.setUseLineSpacingFromFallbacks(true);
            height = b.build().getHeight() / 100f;
        }
        float width(String s, float size) { return p.measureText(s) * size / 100; }
        float fit(String s, float width) { return s.isEmpty() ? 1000 : width * .96f / p.measureText(s) * 100; }
    }

    /** 過了午夜，昨天的預報就不再顯示 */
    static List<Weather.Day> coming(Weather d, long now) {
        String today = Cwa.format("yyyy-MM-dd").format(new Date(now));
        List<Weather.Day> r = new ArrayList<>();
        for (Weather.Day x : d.days) if (x.date.compareTo(today) >= 0) r.add(x);
        return r;
    }

    static String name(String date, long now) {
        if (date.equals(Cwa.format("yyyy-MM-dd").format(new Date(now)))) return "今天";
        Calendar k = Calendar.getInstance(Cwa.TAIPEI);
        k.set(Integer.parseInt(date.substring(0, 4)), Integer.parseInt(date.substring(5, 7)) - 1, Integer.parseInt(date.substring(8)), 12, 0);
        return "週" + "日一二三四五六".charAt(k.get(Calendar.DAY_OF_WEEK) - 1);
    }

    private static String updated(Weather d, boolean failed) {
        boolean old = System.currentTimeMillis() - d.time > 12 * 3600000L;
        String t = Cwa.format(old ? "M/d HH:mm" : "HH:mm").format(new Date(d.time));
        return failed ? "更新失敗 " + t : t + " 更新";
    }

    private static void icon(Context c, RemoteViews v, int id, String set, String name) {
        int r = name.isEmpty() ? 0 : res(c, "drawable", "ic_" + set + "_" + name);
        v.setImageViewResource(id, r == 0 ? android.R.color.transparent : r);
    }
    private static void text(RemoteViews v, int id, String t) { v.setTextViewText(id, t); v.setViewVisibility(id, t.isEmpty() ? View.GONE : View.VISIBLE); }
    private static void size(RemoteViews v, float dp, int... ids) { for (int id : ids) v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp); }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    private static PendingIntent tap(Context c, int code, Intent i) {
        return PendingIntent.getActivity(c, code, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static int res(Context c, String type, String name) { return c.getResources().getIdentifier(name, type, "tw.weatherclock.widget"); }
}
