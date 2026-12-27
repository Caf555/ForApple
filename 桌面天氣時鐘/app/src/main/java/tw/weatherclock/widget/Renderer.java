package tw.weatherclock.widget;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Typeface;
import android.os.*;
import android.text.*;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * 把設定與天氣畫成桌面工具。原則：字級先滿足使用者選的大小；放不下時先省略次要資訊，最後才縮小字。
 */
final class Renderer {
    static final int[] DAY = {R.id.day0, R.id.day1, R.id.day2, R.id.day3, R.id.day4};
    static final int[] NAME = {R.id.day0_name, R.id.day1_name, R.id.day2_name, R.id.day3_name, R.id.day4_name};
    static final int[] ICON = {R.id.day0_icon, R.id.day1_icon, R.id.day2_icon, R.id.day3_icon, R.id.day4_icon};
    static final int[] TEMP = {R.id.day0_temp, R.id.day1_temp, R.id.day2_temp, R.id.day3_temp, R.id.day4_temp};
    static final int[] POP = {R.id.day0_pop, R.id.day1_pop, R.id.day2_pop, R.id.day3_pop, R.id.day4_pop};
    static final int[] TAB = {R.id.tab0, R.id.tab1, R.id.tab2, R.id.tab3};
    static final int STRIP = 28;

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
        RemoteViews tall = draw(c, id, minW > 0 ? minW : 340, maxH > 0 ? maxH : h, two);
        RemoteViews flat = draw(c, id, maxW > 0 ? maxW : 340, minH > 0 ? minH : h, two);
        m.updateAppWidget(id, new RemoteViews(flat, tall));
    }

    /** 依高度選版面：拉矮就用精簡版，拉高就用完整版。two：從 5×2 放上來的，拉到明顯夠高才換成完整版 */
    static RemoteViews draw(Context c, int widget, float w, float h, boolean two) {
        return new Renderer(c, widget, w, h, h < (two ? 225 : 175)).v;
    }

    // ---------- 這次要畫的內容 ----------
    private final Context c;
    private final Store s;
    private final RemoteViews v;
    private final boolean abroad;             // 這個標籤是目前位置，而且人在國外
    private final long now = System.currentTimeMillis();
    private final List<Store.Slot> slots;
    private final Store.Slot slot;
    private final int widget;
    private final Weather d;
    private final float w, h, x, one, z;      // x：寬度比例；one：x 但不超過 1；z：使用者選的字體大小
    private final Ruler num, txt, bold;
    private final List<String> alerts;
    private final Weather.Rain rain;

    private Renderer(Context c, int widget, float w, float h, boolean small) {
        this.c = c; this.widget = widget; this.w = w; this.h = h;
        s = new Store(c);
        slots = s.slots();
        slot = slots.get(s.tab(widget));
        abroad = slot.gps() && Store.abroad();
        d = s.weather(slot.tid);
        x = w / 345; one = Math.min(1, x); z = s.scale();
        num = new Ruler(s.face(), s.weight(), 0); txt = new Ruler(s.face(), s.weight(), 1); bold = new Ruler(s.face(), s.weight(), 2);
        alerts = d == null || !s.show("alert") ? new ArrayList<>() : d.activeAlerts(now);
        rain = d == null || !s.show("rain") ? null : d.umbrella(now);
        v = new RemoteViews(c.getPackageName(), res(c, "layout", (small ? "compact_" : "full_") + s.ink() + "_" + s.face() + "_" + s.weight()));
        v.setInt(android.R.id.background, "setBackgroundResource", res(c, "drawable", s.bg().equals("none") ? "bg_none" : "bg_" + s.ink() + "_" + s.bg()));
        if (small) compact(); else full();
        taps();
    }

    // ==================== 5×3 完整版 ====================
    private void full() {
        header();
        boolean strip = notice(true);
        float body = h - 54 - (strip ? STRIP : 0);
        List<Weather.Day> days = d == null ? new ArrayList<>() : coming(d, now);
        boolean week = body >= 112 && !days.isEmpty();
        float main = week ? body * 1.25f / 2.25f : body, fore = body - main;
        // 各欄可用寬度，對應 make_layouts.py 的比重與留白
        float clockW = (w - 12) * 1.4f / 3.4f - 13, nowW = (w - 12) * 2 / 3.4f - 8, detailW = (nowW - 8) / 1.7f - 1, tempW = (nowW - 8) * .7f / 1.7f;
        clock(clockW, main, true);

        // ----- 目前天氣：可省略的順序是氣壓、濕度、風 -----
        String desc = abroad ? "臺灣以外" : d == null ? "尚無資料" : d.desc;
        float want = 14.5f * x * z, ok = Math.max(9.6f, 12 * one * z);
        String[] line = new String[4];                               // 體感、濕度、氣壓、風
        if (d == null) line[0] = abroad ? "只顯示時間" : slot.tid == null ? "請設定地點" : "請點更新";
        else {
            if (d.feel != null) line[0] = "體感 " + d.feel + "°";
            if (d.hum != null) line[1] = "濕度 " + d.hum + "%";
            if (d.press != null) line[2] = pick(txt, detailW, ok, "氣壓 " + d.press + " hPa", d.press + " hPa");
            if (d.wind != null) line[3] = pick(txt, detailW, ok, (d.windDir.isEmpty() ? "風速" : d.windDir) + " " + d.wind + "km/h", "風速 " + d.wind + "km/h", "風 " + d.wind + "km/h");
        }
        float size;
        int[] drop = {2, 1, 3};
        for (int k = 0; ; k++) {
            int n = 0; float fit = want;
            for (String t : line) if (t != null) { n++; fit = Math.min(fit, txt.fit(t, detailW)); }
            size = Math.min(fit, (main - 1 - 3 * n) / (1.2f * bold.height + n * txt.height));
            if (size >= ok || k == drop.length) break;
            if (drop[k] == 1 && line[1] != null && line[0] != null) {  // 濕度併到體感那一行
                String both = line[0] + " 濕度" + d.hum + "%";
                if (txt.fit(both, detailW) >= ok) line[0] = both;
            }
            line[drop[k]] = null;
        }
        size = clamp(size, 9.5f, 28);
        size(size, R.id.now_feel, R.id.now_hum, R.id.now_press, R.id.now_wind);
        size(Math.min(size * 1.2f, Math.max(size, bold.fit(desc, detailW))), R.id.now_desc);
        text(R.id.now_desc, desc);
        text(R.id.now_feel, line[0]); text(R.id.now_hum, line[1]); text(R.id.now_press, line[2]); text(R.id.now_wind, line[3]);
        String temp = d == null ? "" : d.temp + "°";
        size(clamp(Math.min(Math.min(28 * x * z, main * .34f), bold.fit(temp, tempW)), 14, 56), R.id.now_temp);
        text(R.id.now_temp, temp);
        icon(R.id.now_icon, abroad ? "" : d == null ? "cloud_sun" : d.icon);

        // ----- 預報：字放大時少顯示一天 -----
        v.setViewVisibility(R.id.forecast, week ? View.VISIBLE : View.GONE);
        if (!week) return;
        int n = Math.min(z > 1.1f ? 4 : 5, days.size());
        String slash = z > 1.1f ? "/" : " / ";
        float dayW = (w - 12) / n - 6, day = Math.min(14 * x * z, bold.fit("28°" + slash + "28°", dayW));
        for (int i = 0; i < n; i++) day = Math.min(day, bold.fit(range(days.get(i), slash), dayW));
        float full = (fore - 7) * .68f / (2 * bold.height + .9f * txt.height);
        boolean pop = full >= Math.min(day, 11.5f * one * z);
        day = clamp(Math.min(day, pop ? full : (fore - 7) * .66f / (2 * bold.height)), 9.5f, 26);
        for (int i = 0; i < 5; i++) {
            v.setViewVisibility(DAY[i], i < n ? View.VISIBLE : View.GONE);
            if (i >= n) continue;
            Weather.Day t = days.get(i);
            size(day, NAME[i], TEMP[i]); size(day * .9f, POP[i]);
            day(i, t, slash);
            v.setTextViewText(POP[i], t.pop.isEmpty() ? "雨" : "雨 " + t.pop + "%");   // 較遠的日期沒有降雨機率，留白但保持對齊
            v.setViewVisibility(POP[i], !pop ? View.GONE : t.pop.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        }
    }

    /** 上方列：一個地點顯示完整地名，兩個以上顯示標籤 */
    private void header() {
        boolean many = slots.size() > 1;
        String stamp = stamp();
        boolean showStamp = !many || w >= 300;
        float stampSize = clamp(12.5f * x * Math.min(z, 1.16f), 11, 17), right = 40 + 32 + (showStamp ? txt.width(stamp, stampSize) + 6 : 12);
        v.setTextViewText(R.id.updated, stamp);
        size(stampSize, R.id.updated);
        v.setViewVisibility(R.id.updated, showStamp ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.place_box, many ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.tabs, many ? View.VISIBLE : View.GONE);
        if (many) {
            float tabW = (w - 12 - right) / slots.size() - 6, size = 14.5f * x * z;
            for (Store.Slot t : slots) size = Math.min(size, bold.fit(t.name, tabW));
            size = clamp(size, 9.5f, 20);
            for (int i = 0; i < TAB.length; i++) {
                v.setViewVisibility(TAB[i], i < slots.size() ? View.VISIBLE : View.GONE);
                if (i >= slots.size()) continue;
                Store.Slot t = slots.get(i);
                boolean on = t == slot;
                v.setTextViewText(TAB[i], t.name);
                size(size, TAB[i]);
                v.setInt(TAB[i], "setBackgroundResource", on ? res(c, "drawable", "tab_on_" + s.ink()) : R.drawable.tab_off);
                Geo.Town g = t.tid == null ? null : Geo.byId(c, t.tid);
                v.setContentDescription(TAB[i], (on ? "已選擇 " : "切換到 ") + t.name + (g == null ? "" : "，" + g.label()));
                v.setOnClickPendingIntent(TAB[i], switchTo(t));
            }
        } else {
            Geo.Town g = slot.tid == null ? null : Geo.byId(c, slot.tid);
            String place = abroad ? slot.name : g == null ? "點這裡設定地點" : slot.name.equals(g.name) ? g.label() : slot.name + "・" + g.name;
            v.setImageViewResource(R.id.place_icon, res(c, "drawable", "ui_" + slot.icon() + "_" + s.ink()));
            v.setTextViewText(R.id.place, place);
            size(clamp(Math.min(16 * x * z, bold.fit(place, w - 12 - right - 36)), 11, 24), R.id.place);
        }
        v.setOnClickPendingIntent(R.id.gear_box, settings());
        v.setOnClickPendingIntent(R.id.place_box, settings());
        v.setContentDescription(R.id.gear_box, "設定");
        v.setContentDescription(R.id.place_box, "地點。點一下開啟設定");
    }

    // ==================== 5×2 精簡版 ====================
    private void compact() {
        boolean strip = h >= 150 && notice(true);
        if (!strip) notice(false);
        List<Weather.Day> days = d == null ? new ArrayList<>() : coming(d, now);
        Weather.Day today = !days.isEmpty() && name(days.get(0).date, now).equals("今天") ? days.remove(0) : null;
        float body = h - 9 - (strip ? STRIP : 0);
        boolean week = body >= 113 && !days.isEmpty();
        float main = week ? body * 1.9f / 2.9f : body, fore = body - main, rest = w - 12 - 52;
        float clockW = rest * 1.2f / 2.65f - 13, textW = (rest * 1.45f / 2.65f - 14) * .62f - 1;
        clock(clockW, main, false);

        // ----- 目前天氣 -----
        float ok = Math.max(9.6f, 11 * one * z);
        String temp = d == null ? "" : d.temp + "°", feel = d == null || d.feel == null ? "" : "體感" + d.feel + "°", desc = abroad ? "臺灣以外" : d == null ? slot.tid == null ? "請設定地點" : "點更新" : d.desc;
        String brief = strip ? "" : !alerts.isEmpty() ? alerts.get(0) : rain != null ? umbrella(rain, true) : "";   // 太矮放不下提示條，就取代高低溫那一行
        String range = !brief.isEmpty() ? brief : today == null ? "" : today.pop.isEmpty() ? range(today, "/") : pick(txt, textW, ok, range(today, "/") + " 雨" + today.pop + "%", range(today, "/"));
        float big = clamp(Math.min(30 * x * z, main * .36f), 18, 56);
        float small = Math.min(14 * x * z, txt.fit(feel, textW - 5 - bold.width(temp, big)));
        if (small < Math.max(10, 10.5f * one * z)) {                  // 氣溫旁放不下，就接在天氣描述後面；再放不下就省略，不硬縮
            if (!feel.isEmpty() && bold.fit(desc + " " + feel, textW) >= 12 * one * z) desc += " " + feel;
            feel = ""; small = 12;
        }
        float room = main - 3 - big * bold.height, info = Math.min(Math.min(14.5f * x * z, txt.fit(range, textW)), room / (1.15f * bold.height + txt.height));
        if (info < ok && brief.isEmpty() && room / (1.15f * bold.height) > info) { range = ""; info = Math.min(14.5f * x * z, room / (1.15f * bold.height)); }
        info = clamp(info, 9.5f, 26);
        size(big, R.id.now_temp); size(small, R.id.now_feel); size(info, R.id.now_range);
        size(clamp(Math.min(info * 1.15f, bold.fit(desc, textW)), 9.5f, 30), R.id.now_desc);
        text(R.id.now_temp, temp); text(R.id.now_feel, feel); text(R.id.now_desc, desc); text(R.id.now_range, range);
        icon(R.id.now_icon, abroad ? "" : d == null ? "cloud_sun" : d.icon);

        // ----- 明天起的預報 -----
        v.setViewVisibility(R.id.forecast, week ? View.VISIBLE : View.GONE);
        int n = Math.min(z > 1.1f ? 3 : 4, days.size());
        if (week) {
            float dayW = ((w - 12) / n - 3) * .62f - 1, day = Math.min(15 * x * z, bold.fit("28°/28°", dayW));
            for (int i = 0; i < n; i++) day = Math.min(day, bold.fit(range(days.get(i), "/"), dayW));
            day = clamp(Math.min(day, (fore - 2) / (2 * bold.height)), 9.5f, 26);
            for (int i = 0; i < 4; i++) {
                v.setViewVisibility(DAY[i], i < n ? View.VISIBLE : View.GONE);
                if (i < n) { size(day, NAME[i], TEMP[i]); day(i, days.get(i), "/"); }
            }
        }

        // ----- 右側按鈕：多個地點時輪流切換，只有一個時開設定 -----
        boolean many = slots.size() > 1;
        float tag = clamp(Math.min(12.5f * Math.min(z, 1.16f), (main / 2 - 21) / bold.height), 9.5f, 14);
        String place = slot.tid == null && !many && !abroad ? "設定" : many ? slot.name + " ›" : slot.name, stamp = stamp();
        size(Math.min(tag, bold.fit(place, 51)), R.id.place); v.setTextViewText(R.id.place, place);
        size(Math.min(tag, bold.fit(stamp, 51)), R.id.updated); v.setTextViewText(R.id.updated, stamp);
        v.setImageViewResource(R.id.place_icon, res(c, "drawable", "ui_" + slot.icon() + "_" + s.ink()));
        Store.Slot next = slots.get((slots.indexOf(slot) + 1) % slots.size());
        v.setOnClickPendingIntent(R.id.place_box, many ? switchTo(next) : settings());
        v.setContentDescription(R.id.place_box, slot.name + (many ? "。點一下切換到 " + next.name : "。點一下開啟設定"));
    }

    // ==================== 共用 ====================
    /** 日期、時間；extras：下方加上農曆與下一個鬧鐘，擠到時間太小就依序省略 */
    private void clock(float width, float main, boolean extras) {
        // 時間跟著標籤的地點走。農曆以臺灣為準、鬧鐘以手機為準，時區不同時就不顯示，免得誤會
        TimeZone zone = TimeZone.getTimeZone(slot.zone());
        for (int id : new int[]{R.id.date, R.id.ampm, R.id.time}) v.setString(id, "setTimeZone", slot.zone());
        boolean phone = zone.getOffset(now) == TimeZone.getDefault().getOffset(now);
        float head = clamp(Math.min(Math.min(16 * x * z, main * .24f), txt.fit("12月28日 週三上午", width - 7)), 9.5f, 26);
        String lunar = extras && !abroad && s.show("lunar") ? lunar(now) : "", alarm = extras && phone && s.show("alarm") ? alarm(c, now) : "";
        float a = Math.min(head, txt.fit(lunar, width)), b = Math.min(head, txt.fit(alarm, width)), left = main - head * txt.height - 2, need = 34 * one;
        if ((left - a(lunar, a) - a(alarm, b)) / num.height < need) lunar = "";
        if ((left - a(alarm, b)) / num.height < need) alarm = "";
        float digits = Math.min(Math.min(56 * x * Math.max(1, z), (left - a(lunar, a) - a(alarm, b)) / num.height), num.fit("20:08", width));
        size(head, R.id.date, R.id.ampm);
        size(clamp(digits, 20, 100), R.id.time);
        if (extras) { size(Math.max(9.5f, a), R.id.lunar); size(Math.max(9.5f, b), R.id.alarm); text(R.id.lunar, lunar); text(R.id.alarm, alarm); }
        v.setContentDescription(R.id.clock_box, (Store.abroad() ? abroad ? "當地日期與時間。" : "臺灣日期與時間。" : "日期與時間。") + (lunar.isEmpty() ? "" : lunar + "。") + (alarm.isEmpty() ? "" : alarm + "。") + "點一下開啟鬧鐘");
    }
    private float a(String t, float size) { return t.isEmpty() ? 0 : size * txt.height + 1; }

    static String lunar(long now) {
        String t = Almanac.term(now), l = Almanac.lunar(now);
        return l.isEmpty() ? t : t.isEmpty() ? "農曆" + l : l + "・" + t;
    }

    static String alarm(Context c, long now) {
        AlarmManager m = c.getSystemService(AlarmManager.class);
        AlarmManager.AlarmClockInfo i = m == null ? null : m.getNextAlarmClock();
        if (i == null || i.getTriggerTime() <= now) return "";
        long t = i.getTriggerTime();
        String day = t - now < 86400000L ? "" : t - now < 6 * 86400000L ? "EEE " : "M/d ";
        return "鬧鐘 " + new SimpleDateFormat(day + (DateFormat.is24HourFormat(c) ? "HH:mm" : "ah:mm"), Locale.TAIWAN).format(new Date(t));
    }

    /** 提示條。回傳有沒有內容；show 為 false 時一律收起 */
    private boolean notice(boolean show) {
        boolean any = show && (!alerts.isEmpty() || rain != null);
        v.setViewVisibility(R.id.notice, any ? View.VISIBLE : View.GONE);
        if (!any) return false;
        String a = String.join("・", alerts), r = rain == null ? "" : umbrella(rain, false);
        float want = 13.5f * x * z, ok = 11.5f * one * z, room = w - 12 - 8 - (a.isEmpty() ? 0 : 25) - (r.isEmpty() ? 0 : 25);
        Ruler b = new Ruler("sans", "bold", 2);
        if (b.fit(a + r, room) < ok && alerts.size() > 1) a = alerts.get(0) + " 等" + alerts.size() + "則";
        if (b.fit(a + r, room) < ok && !r.isEmpty()) r = umbrella(rain, true);
        float size = clamp(Math.min(Math.min(want, b.fit(a + r, room)), (STRIP - 7) / b.height), 9.5f, 17);
        size(size, R.id.notice_alert, R.id.notice_rain);
        text(R.id.notice_alert, a); text(R.id.notice_rain, r);
        v.setContentDescription(R.id.notice, (alerts.isEmpty() ? "" : "天氣特報：" + String.join("、", alerts) + "。") + (rain == null ? "" : umbrella(rain, false) + "，記得帶傘。") + "點一下開啟中央氣象署 App");
        return true;
    }

    private String umbrella(Weather.Rain r, boolean brief) {
        if (r.start <= now) return brief ? "降雨" + r.pop + "%" : "帶傘！降雨 " + r.pop + "%";
        Calendar k = Calendar.getInstance(Cwa.TAIPEI); int today = k.get(Calendar.DAY_OF_YEAR);
        k.setTimeInMillis(r.start);
        String t = k.get(Calendar.HOUR_OF_DAY) + "時";
        return brief ? t + "雨" + r.pop + "%" : (k.get(Calendar.DAY_OF_YEAR) == today ? "" : "明天 ") + t + "後降雨 " + r.pop + "%";
    }

    /** 平常顯示更新時間；抓不到新資料時明講，不讓人誤以為是最新的 */
    private String stamp() {
        if (d == null) return "更新";
        return s.failed(slot.tid) ? "未更新" : Cwa.format(now - d.time > 12 * 3600000L ? "M/d" : "HH:mm").format(new Date(d.time));
    }

    private void day(int i, Weather.Day t, String slash) {
        String name = name(t.date, now);
        v.setTextViewText(NAME[i], name);
        v.setTextViewText(TEMP[i], range(t, slash));
        icon(ICON[i], t.icon);
        v.setContentDescription(DAY[i], name + " " + t.desc + "，最高 " + t.hi + " 度，最低 " + t.lo + " 度" + (t.pop.isEmpty() ? "" : "，降雨機率 " + t.pop + "%"));
    }

    private void taps() {
        PendingIntent cwa = open(2, new Intent(c, OpenActivity.class).setAction(OpenActivity.WEATHER));
        v.setOnClickPendingIntent(R.id.clock_box, open(1, new Intent(c, OpenActivity.class).setAction(OpenActivity.CLOCK)));
        v.setOnClickPendingIntent(R.id.now_box, cwa);
        v.setOnClickPendingIntent(R.id.forecast, cwa);
        v.setOnClickPendingIntent(R.id.notice, cwa);
        v.setOnClickPendingIntent(R.id.refresh_box, open(4, new Intent(c, RefreshActivity.class)));
        v.setContentDescription(R.id.refresh_box, d == null ? "更新天氣" : "更新天氣。上次更新 " + Cwa.format("M月d日 HH:mm").format(new Date(d.time)));
        if (d != null) v.setContentDescription(R.id.now_box, slot.name + "目前天氣 " + d.desc + "，氣溫 " + d.temp + " 度" + (d.feel == null ? "" : "，體感 " + d.feel + " 度") + (d.hum == null ? "" : "，濕度 " + d.hum + "%") + "。點一下開啟中央氣象署 App");
    }

    private PendingIntent settings() { return open(3, new Intent(c, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); }
    private PendingIntent switchTo(Store.Slot t) {
        return PendingIntent.getBroadcast(c, 0, WeatherWidget.tab(c, widget, t.key).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private PendingIntent open(int code, Intent i) {
        return PendingIntent.getActivity(c, code, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 量測字型實際的寬與高（各廠牌手機的字型不同），換算成放得下的字級。字型表與 make_layouts.py 的 fonts 相同 */
    static final class Ruler {
        final TextPaint p = new TextPaint();
        final float height;
        /** role：0 時間、1 內文、2 標題 */
        Ruler(String face, String weight, int role) {
            boolean sans = face.equals("sans") || face.equals("pro");
            String f = sans ? "sans-serif" : face.equals("hand") ? "casual" : face.equals("mono") ? "monospace" : "serif";
            boolean b = weight.equals("bold") || (weight.equals("normal") && role == 2);
            if (sans && weight.equals("light") && role < 2) f = face.equals("pro") && role == 0 ? "sans-serif-thin" : "sans-serif-light";
            if (face.equals("pro") && weight.equals("normal") && role == 0) f = "sans-serif-light";
            p.setTypeface(Typeface.create(f, b ? Typeface.BOLD : Typeface.NORMAL));
            p.setTextSize(100);
            String t = role == 0 ? "20:08" : "20:08月";
            StaticLayout.Builder l = StaticLayout.Builder.obtain(t, 0, t.length(), p, 10000).setIncludePad(false);
            if (Build.VERSION.SDK_INT >= 28) l.setUseLineSpacingFromFallbacks(true);
            height = l.build().getHeight() / 100f;
        }
        float width(String t, float size) { return p.measureText(t) * size / 100; }
        float fit(String t, float width) { return t.isEmpty() ? 1000 : Math.max(0, width) * .96f / p.measureText(t) * 100; }
    }

    /** 由長到短挑第一個放得下的寫法；都放不下就用最短的 */
    private static String pick(Ruler r, float width, float ok, String... t) {
        for (String s : t) if (r.fit(s, width) >= ok) return s;
        return t[t.length - 1];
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

    private static String range(Weather.Day t, String slash) { return t.hi + "°" + slash + t.lo + "°"; }
    private void icon(int id, String name) {
        String set = s.style().equals("pro") && s.ink().equals("dark") ? "prodark" : s.style();
        int r = name.isEmpty() ? 0 : res(c, "drawable", "ic_" + set + "_" + name);
        v.setImageViewResource(id, r == 0 ? android.R.color.transparent : r);
    }
    private void text(int id, String t) { v.setTextViewText(id, t == null ? "" : t); v.setViewVisibility(id, t == null || t.isEmpty() ? View.GONE : View.VISIBLE); }
    private void size(float dp, int... ids) { for (int id : ids) v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp); }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    static int res(Context c, String type, String name) { return c.getResources().getIdentifier(name, type, "tw.weatherclock.widget"); }
}
