package tw.weatherclock.widget;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Rect;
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

    static final Class<?>[] KINDS = {StripWidget.class, CompactWidget.class, WeatherWidget.class, CalendarWidget.class, WorldWidget.class};
    static final int WORLD = 10;
    /** 這個工具原本是幾格高：1、2、3 或 5；多地點時鐘是 WORLD */
    static int rows(AppWidgetProviderInfo i) {
        String n = i == null ? "" : i.provider.getClassName();
        return n.equals(StripWidget.class.getName()) ? 1 : n.equals(CompactWidget.class.getName()) ? 2 : n.equals(CalendarWidget.class.getName()) ? 5 : n.equals(WorldWidget.class.getName()) ? WORLD : 3;
    }

    /** 桌面上所有的工具，每一款都算 */
    static int[] ids(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        return Arrays.stream(KINDS).flatMapToInt(k -> Arrays.stream(m.getAppWidgetIds(new ComponentName(c, k)))).toArray();
    }

    static void update(Context c, AppWidgetManager m, int id) {
        Bundle o = m.getAppWidgetOptions(id);
        int minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH);
        int minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT), maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        // 直拿時寬度最小、高度最大；橫拿相反
        int rows = rows(m.getAppWidgetInfo(id)), h = rows == 1 ? 80 : rows == 2 ? 165 : rows == 5 ? 440 : rows == WORLD ? 80 * new Store(c).slots().size() : 260;
        RemoteViews tall = draw(c, id, minW > 0 ? minW : 340, maxH > 0 ? maxH : h, rows);
        RemoteViews flat = draw(c, id, maxW > 0 ? maxW : 340, minH > 0 ? minH : h, rows);
        m.updateAppWidget(id, new RemoteViews(flat, tall));
    }

    /** 依高度選版面：拉矮就換較精簡的，拉高就換較完整的。rows：從哪一款放上來的，拉到明顯夠高才換成更完整的版面 */
    static RemoteViews draw(Context c, int widget, float w, float h, int rows) {
        if (rows == WORLD) return new Renderer(c, widget, w, h, "world", -1).v;
        String kind = h < (rows == 1 ? 125 : 92) ? "strip" : h < (rows <= 2 ? 225 : 175) ? "compact" : rows == 5 && h >= 340 ? "big" : "full";
        return new Renderer(c, widget, w, h, kind, -1).v;
    }

    // ---------- 這次要畫的內容 ----------
    private final Context c;
    private final Store s;
    private final RemoteViews v;
    private final boolean foreign;            // 國外的地點，天氣來自 Open-Meteo
    private final TimeZone zone;
    private final long now = System.currentTimeMillis();
    private final List<Store.Slot> slots;
    private final Store.Slot slot;
    private final int widget;
    private final Weather d;
    private final float w, h, x, one, z, t;   // x：寬度比例；one：x 但不超過 1；z：字體大小；t：時間大小
    private final Ruler num, txt, bold;
    private final List<String> alerts;
    private final Weather.Rain rain;
    private final Integer hum, aqi;           // 濕度、空氣品質；沒資料、太舊或使用者關閉時是 null

    private Renderer(Context c, int widget, float w, float h, String kind, int at) {      // at：多地點時鐘的第幾個地點
        this.c = c; this.widget = widget; this.w = w; this.h = h;
        s = new Store(c);
        slots = s.slots();
        slot = slots.get(at < 0 ? s.tab(widget) : at);
        foreign = OpenMeteo.is(slot.tid) || (slot.gps() && Store.abroad());
        zone = TimeZone.getTimeZone(slot.zone());
        d = s.weather(slot.tid);
        x = w / 345; one = Math.min(1, x); z = s.scale(); t = s.clock();
        num = new Ruler(s.face(), s.weight(), 0); txt = new Ruler(s.face(), s.weight(), 1); bold = new Ruler(s.face(), s.weight(), 2);
        alerts = d == null || !s.show("alert") ? new ArrayList<>() : d.activeAlerts(now);
        rain = d == null || !s.show("rain") ? null : d.umbrella(now);
        hum = d == null || !s.show("hum") ? null : d.hum;
        aqi = d == null || !s.show("air") || now - d.aqiTime > Air.KEEP ? null : d.aqi;
        v = new RemoteViews(c.getPackageName(), res(c, "layout", kind + "_" + s.ink() + (kind.equals("world") ? "" : "_" + s.face() + "_" + s.weight())));
        if (at >= 0) { row(at); taps(); return; }
        v.setInt(android.R.id.background, "setBackgroundResource", res(c, "drawable", s.bg().equals("none") ? "bg_none" : "bg_" + s.ink() + "_" + s.bg()));
        if (kind.equals("world")) { world(); return; }
        if (kind.equals("strip")) strip(); else if (kind.equals("compact")) compact(); else full(kind.equals("big"));
        taps();
    }

    // ==================== 5×3 完整版 ====================
    private String lunar = "", alarm = "";
    private void full(boolean big) {
        header(); extras();
        boolean strip = notice(t <= 1.1f || h >= 230);                    // 矮的工具把時間放大時，提示改寫在天氣旁邊
        String hint = strip ? "" : hint();
        float body = (big ? (h - 60) * 2.25f / 4.15f : h - 54) - (strip ? STRIP : 0);
        if (big) calendar((h - 60) * 1.9f / 4.15f);
        List<Weather.Day> days = d == null ? new ArrayList<>() : coming(d, now, zone);
        boolean week = body >= 112 && !days.isEmpty();
        float main = week ? tall(body, 1.25f / 2.25f, .66f, 50, w - 12, .57f, lunar.isEmpty() && alarm.isEmpty() ? 0 : lunar.isEmpty() || alarm.isEmpty() || t > 1.1f ? 1 : 2, 30 + 2 * 10.5f * bold.height) : body, fore = body - main;
        stack(main, big ? (h - 56) * 2.25f / 4.15f : h - 50);
        // 各欄可用寬度，對應 make_layouts.py 的比重與留白
        float share = clock(50, w - 12, main, .4f, .57f, true), nowW = w - 12 - share - 8, detailW = (nowW - 6) / 1.8f - 1, tempW = (nowW - 6) * .8f / 1.8f;

        // ----- 目前天氣：放不下時先省略氣壓，再省略風 -----
        String desc = d == null ? "尚無資料" : d.desc;
        float want = 16.5f * x * z, ok = Math.max(9.6f, 12 * one * z);
        String[] line = new String[4];                               // 體感＋濕度、空氣、氣壓、風；併不下時是體感、濕度、空氣、風
        if (d == null) line[0] = slot.tid == null && !foreign ? "請設定地點" : "請點更新";
        else {
            if (d.feel != null) line[0] = "體感 " + d.feel + "°";
            String both = d.feel == null || hum == null ? null : pick(txt, detailW, ok, "體感 " + d.feel + "°  濕度 " + hum + "%", "體感 " + d.feel + "° 濕" + hum + "%"), air = air(txt, detailW, ok);
            boolean one = hum == null || d.feel == null || txt.fit(both, detailW) >= ok;
            if (one) { line[0] = both != null ? both : hum != null ? "濕度 " + hum + "%" : line[0]; line[1] = air; } else { line[1] = "濕度 " + hum + "%"; line[2] = air; }
            if (d.press != null && line[2] == null) line[2] = pick(txt, detailW, ok, "氣壓 " + d.press + " hPa", d.press + " hPa");
            if (d.wind != null) line[3] = pick(txt, detailW, ok, (d.windDir.isEmpty() ? "風速" : d.windDir) + " " + d.wind + "km/h", "風速 " + d.wind + "km/h", "風 " + d.wind + "km/h");
        }
        float size;
        int[] drop = hint.isEmpty() ? new int[]{2, 3, 1} : new int[]{3, 1};
        boolean apart = line[1] != null && line[1].startsWith("濕度") && aqi != null;
        if (apart) drop = new int[]{3, 0};
        if (!hint.isEmpty()) line[apart ? 3 : 2] = hint;
        if (!hint.isEmpty() && apart) drop = new int[]{0, 1};
        for (int k = 0; ; k++) {
            int n = 0; float fit = want;
            for (String t : line) if (t != null) { n++; fit = Math.min(fit, txt.fit(t, detailW)); }
            size = Math.min(fit, (main - 5 - 3 * n) / (1.2f * bold.cjk[2] + n * txt.cjk[2]));
            if (size >= ok || k == drop.length) break;
            line[drop[k]] = null;
        }
        size = clamp(size, 9.5f, 28);
        int rows = 0; for (String t : line) if (t != null) rows++;     // 高度有剩就均分到行距
        lead = clamp((main - 7 - 3 * rows - size * (1.2f * bold.cjk[2] + rows * txt.cjk[2])) / (rows + 1), 0, size * .45f);
        line(R.id.now_desc, bold, Math.min(size * 1.2f, Math.max(Math.max(9.5f, size * .75f), bold.fit(desc, detailW))), desc);
        line(R.id.now_feel, txt, size, line[0]); line(R.id.now_hum, txt, size, line[1]); line(R.id.now_press, txt, size, line[2]); line(R.id.now_wind, txt, size, line[3]);
        lead = 0;
        String temp = d == null ? "" : d.temp + "°";
        line(R.id.now_temp, bold, clamp(Math.min(Math.min(32 * x * z, main * .36f), bold.fit(temp, tempW)), 14, 62), temp);
        icon(R.id.now_icon, d == null ? "cloud_sun" : d.icon);

        // ----- 預報：字放大時少顯示一天 -----
        v.setViewVisibility(R.id.forecast, week ? View.VISIBLE : View.GONE);
        if (!week) return;
        int n = Math.min(z > 1.1f ? 4 : 5, days.size());
        String slash = z > 1.1f ? "/" : " / ";
        float dayW = (w - 12) / n - 6, day = Math.min(15.5f * x * z, bold.fit("28°" + slash + "28°", dayW));
        for (int i = 0; i < n; i++) day = Math.min(day, bold.fit(range(days.get(i), slash), dayW));
        float two = bold.cjk[2] + bold.latin[2], full = Math.min((fore - 7) * .6f, fore - 7 - 24) / (two + .9f * txt.cjk[2]);   // 其餘的高度都給圖示
        boolean pop = full >= Math.min(day, 11.5f * one * z);
        day = clamp(Math.min(day, pop ? full : Math.min((fore - 7) * .56f, fore - 7 - 22) / two), 9.5f, 28);
        for (int i = 0; i < 5; i++) {
            v.setViewVisibility(DAY[i], i < n ? View.VISIBLE : View.GONE);
            if (i >= n) continue;
            Weather.Day t = days.get(i);
            day(i, t, slash, day);
            line(POP[i], txt, day * .9f, t.pop.isEmpty() ? "雨" : "雨 " + t.pop + "%");   // 較遠的日期沒有降雨機率，留白但保持對齊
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
            // 標籤最多放四個；地點更多時，跟著選到的標籤往後移
            int n = Math.min(TAB.length, slots.size()), from = (int) clamp(slots.indexOf(slot) - 2, 0, slots.size() - n);
            float tabW = (w - 12 - right) / n - 6, size = 14.5f * x * z;
            // 只有選到的標籤寫地區，畫面上的地區才會和天氣一致；目前位置沒選到時只寫「目前位置」
            String[] tag = new String[n];
            for (int i = 0; i < n; i++) {
                Store.Slot t = slots.get(from + i);
                if (t == slot) continue;
                tag[i] = t.gps() ? pick(bold, tabW, 11 * one, "目前位置", "定位") : t.name;
                size = Math.min(size, bold.fit(tag[i], tabW));
            }
            String area = area(slot);
            String own = slot.gps() || area.isEmpty() ? label(slot, "", tabW, 11) : pick(bold, tabW, Math.max(12 * one, clamp(size, 9.5f, 20) * .85f), slot.name + "・" + area, slot.name + "\n" + area);
            float wide = Math.min(14.5f * x * z, fit2(own, tabW));
            if (own.contains("\n")) wide = Math.min(wide, 33 / (1.8f * bold.height));
            size = clamp(size, 9.5f, 20);
            for (int i = 0; i < TAB.length; i++) {
                v.setViewVisibility(TAB[i], i < n ? View.VISIBLE : View.GONE);
                if (i >= n) continue;
                Store.Slot t = slots.get(from + i);
                boolean on = t == slot;
                v.setTextViewText(TAB[i], on ? own : tag[i]);
                size(on ? clamp(wide, 9.5f, 20) : size, TAB[i]);
                v.setInt(TAB[i], "setBackgroundResource", on ? res(c, "drawable", "tab_on_" + s.ink()) : R.drawable.tab_off);
                v.setContentDescription(TAB[i], (on ? "已選擇 " : "切換到 ") + spoken(t));
                v.setOnClickPendingIntent(TAB[i], switchTo(t));
            }
        } else {
            Geo.Town g = slot.tid == null ? null : Geo.byId(c, slot.tid);
            String place = foreign ? slot.name + (area(slot).isEmpty() ? "" : "・" + area(slot)) : g == null ? "點這裡設定地點" : slot.name.equals(g.name) ? g.label() : slot.name + "・" + g.name;
            v.setImageViewResource(R.id.place_icon, res(c, "drawable", "ui_" + slot.icon() + "_" + s.ink()));
            v.setTextViewText(R.id.place, place);
            size(clamp(Math.min(16 * x * z, bold.fit(place, w - 12 - right - 36)), 11, 24), R.id.place);
        }
        v.setOnClickPendingIntent(R.id.gear_box, settings());
        v.setOnClickPendingIntent(R.id.place_box, settings());
        v.setContentDescription(R.id.gear_box, "設定");
        v.setContentDescription(R.id.place_box, "地點。點一下開啟設定");
    }

    // ==================== 5×5 行事曆 ====================
    static final int[] EV = {R.id.ev0, R.id.ev1, R.id.ev2, R.id.ev3, R.id.ev4, R.id.ev5, R.id.ev6, R.id.ev7};
    static final int[] EV_BAR = {R.id.ev0_bar, R.id.ev1_bar, R.id.ev2_bar, R.id.ev3_bar, R.id.ev4_bar, R.id.ev5_bar, R.id.ev6_bar, R.id.ev7_bar};
    static final int[] EV_TEXT = {R.id.ev0_text, R.id.ev1_text, R.id.ev2_text, R.id.ev3_text, R.id.ev4_text, R.id.ev5_text, R.id.ev6_text, R.id.ev7_text};

    private void calendar(float high) {
        boolean ok = Agenda.allowed(c), grid = !s.calendar().equals("list"), h24 = DateFormat.is24HourFormat(c);
        long today = Agenda.midnight(now, 0);
        List<Agenda.Event> next = Agenda.query(c, now, today + Agenda.DAYS * 86400000L);
        float monthW = (w - 12) * 1.15f / 2.15f - 4, listW = grid ? (w - 12 - 8) / 2.15f : w - 20;
        v.setViewVisibility(R.id.month_box, grid ? View.VISIBLE : View.GONE);
        if (grid) {
            Calendar k = Calendar.getInstance(); k.setTimeInMillis(today); k.set(Calendar.DAY_OF_MONTH, 1);
            long from = k.getTimeInMillis(); k.add(Calendar.MONTH, 1);
            float dp = Math.min(3, c.getResources().getDisplayMetrics().density);
            v.setImageViewBitmap(R.id.month, Agenda.month(monthW, high, dp, 15 * x * z, s.ink().equals("light"), bold.p.getTypeface(), now, Agenda.query(c, from, k.getTimeInMillis())));
            v.setContentDescription(R.id.month_box, new SimpleDateFormat("yyyy年M月", Locale.TAIWAN).format(new Date(now)) + "月曆。點一下開啟行事曆");
        }
        float title = Math.min(clamp(14.5f * x * z, 11, 22), 32 / bold.height);
        size(title, R.id.agenda_title);
        v.setTextViewText(R.id.agenda_title, Store.abroad() ? "行程（手機時間）" : "行程");
        if (Store.abroad()) size(clamp(Math.min(title, bold.fit("行程（手機時間）", listW - 52)), 9.5f, 22), R.id.agenda_title);

        // 月曆旁邊較窄，時間與標題分兩行；只看行程時寫在同一行
        float size = clamp(14.5f * x * z, 11, 24), small = Math.max(9.5f, size * .86f);
        float row = grid ? small * txt.height + size * bold.height + 5 : size * bold.height + 7;
        int n = Math.max(1, Math.min(EV.length, (int) ((high - 35) / row)));
        for (int i = 0; i < EV.length; i++) {
            boolean show = i < n && (i < next.size() || i == 0);
            v.setViewVisibility(EV[i], show ? View.VISIBLE : View.GONE);
            if (!show) continue;
            v.setInt(EV_TEXT[i], "setMaxLines", grid ? 2 : 1);
            if (i >= next.size()) {                                    // 沒有行程，或還沒允許讀取
                String m = ok ? "近 " + Agenda.DAYS + " 天\n沒有行程" : "點這裡允許\n讀取行事曆";
                if (!grid) m = m.replace("\n", "");
                size(Math.min(size, txt.fit("點這裡允許", listW - 12)), EV_TEXT[i]);
                v.setTextViewText(EV_TEXT[i], m);
                v.setInt(EV_BAR[i], "setBackgroundColor", 0);
                v.setOnClickPendingIntent(EV[i], ok ? calendarApp() : open(6, new Intent(c, SettingsActivity.class).setAction(SettingsActivity.ASK_EVENTS).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
                continue;
            }
            Agenda.Event e = next.get(i);
            String when = Agenda.when(e, now, h24);
            SpannableString t = new SpannableString(when + (grid ? "\n" : "  ") + e.title);
            t.setSpan(new android.text.style.RelativeSizeSpan((grid ? Math.min(small, txt.fit(when, listW - 16)) : small) / size), 0, when.length(), 0);
            t.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), when.length(), t.length(), 0);
            size(size, EV_TEXT[i]);
            v.setTextViewText(EV_TEXT[i], t);
            v.setInt(EV_BAR[i], "setBackgroundColor", e.color);
            v.setContentDescription(EV[i], when + "，" + e.title);
            v.setOnClickPendingIntent(EV[i], open(7, new Intent(c, OpenActivity.class).setAction(OpenActivity.EVENT).setData(android.net.Uri.parse("wc://event/" + e.id + "/" + e.begin))
                    .putExtra("id", e.id).putExtra("begin", e.begin).putExtra("end", e.end)));
        }
        v.setOnClickPendingIntent(R.id.month_box, calendarApp());
        v.setOnClickPendingIntent(R.id.agenda_box, calendarApp());
        v.setOnClickPendingIntent(R.id.add_box, open(8, new Intent(c, OpenActivity.class).setAction(OpenActivity.ADD)));
        v.setContentDescription(R.id.agenda_box, "行程。點一下開啟行事曆");
        v.setContentDescription(R.id.add_box, "新增行程");
    }
    private PendingIntent calendarApp() { return open(5, new Intent(c, OpenActivity.class).setAction(OpenActivity.CALENDAR)); }

    // ==================== 5×1 簡易版 ====================
    private void strip() {
        zones(R.id.time, R.id.date, R.id.ampm);
        float high = h - 6, room = w - 12, unit = num.width("20:08", 1) / .96f;
        // 時間用整排的高度，字級依設定；地點與目前天氣至少留 150
        float digits = Math.min(Math.min(47 * x * t, high / num.height), (room - Math.min(165, room * .5f) - 9) / unit);
        float share = digits * unit + 9, rest = room - share;
        time(clamp(digits, 18, 130));
        split(share);
        // ----- 接下來兩小時：剩下的寬度夠才顯示 -----
        Weather.Hour[] next = {d == null ? null : d.after(now, 1), d == null ? null : d.after(now, 2)};
        int n = high < 50 || next[0] == null ? 0 : rest >= 208 * one && next[1] != null ? 2 : rest >= 178 * one ? 1 : 0;
        while (n > 0 && aqi != null && txt.fit("●空氣" + aqi, (88 * rest / (158 + 34 * n) - 7) * .58f - 1) < 9.7f) n--;   // 先讓濕度與空氣放得下
        float part = rest / (158 + 34 * n), hourW = 34 * part;
        SimpleDateFormat f = new SimpleDateFormat("H", Locale.US); f.setTimeZone(zone);
        int[][] id = {{R.id.hour1, R.id.hour1_name, R.id.hour1_icon, R.id.hour1_temp}, {R.id.hour2, R.id.hour2_name, R.id.hour2_icon, R.id.hour2_temp}};
        for (int i = 0; i < 2; i++) {
            v.setViewVisibility(id[i][0], i < n ? View.VISIBLE : View.GONE);
            if (i >= n) continue;
            String name = f.format(new Date(next[i].start)) + "時", temp = next[i].temp + "°";
            float size = clamp(Math.min(Math.min(15 * x * z, Math.min(txt.fit("23時", hourW - 5), bold.fit("-10°", hourW - 4))), high * .58f / (txt.cjk[2] + bold.latin[2])), 9.5f, 24);
            line(id[i][1], txt, size, name); line(id[i][3], bold, size, temp);
            icon(id[i][2], next[i].icon);
            v.setContentDescription(id[i][0], name + "，" + next[i].temp + " 度");
        }
        // ----- 地點、日期（12 小時制多一行上午／下午）-----
        boolean h24 = DateFormat.is24HourFormat(c);
        boolean many = slots.size() > 1;
        String area = area(slot);
        float placeW = 70 * part - 7, plain = (h24 ? 1 : 2) * txt.height + 1.08f * bold.height, rows = (high - 3) / plain;
        boolean both = !area.isEmpty() && (high - 3) / (plain + .87f * bold.height) >= 10;      // 自訂地點多一行寫行政區；太矮就只寫行政區
        if (both) rows = (high - 3) / (plain + .87f * bold.height);
        float date = clamp(Math.min(Math.min(15 * x * z, rows), txt.fit("12/28 週三", placeW)), 9.5f, 24);
        size(date, R.id.date, R.id.ampm);
        v.setViewVisibility(R.id.ampm, h24 ? View.GONE : View.VISIBLE);
        String tail = many ? " ›" : "", place = slot.tid == null && !many && !foreign ? "設定地點" : both ? slot.name + tail + "\n" + area : !area.isEmpty() ? area + tail : label(slot, tail, placeW, 10);
        size(clamp(Math.min(date * 1.08f, fit2(place, placeW)), 9.5f, 26), R.id.place);
        v.setTextViewText(R.id.place, place);
        placeTap(many);
        now((88 * part - 7) * .58f - 1, high, x);
        v.setContentDescription(R.id.clock_box, slot.name + "日期與時間。點一下開啟鬧鐘");
    }
    /** 空氣品質的寫法：圓點是官方分級的顏色，放得下再加上「良好、普通」等字 */
    private String air(Ruler r, float width, float ok) { return aqi == null ? null : pick(r, width, ok, "●空氣" + Air.WORD[Air.level(aqi)] + " " + aqi, "●空氣 " + aqi, "●空氣" + aqi); }
    /** 濕度與空氣：一行放得下就寫一行，否則最多 most 行 */
    private String[] wet(float width, float ok, int most) {
        String h = hum == null ? null : pick(txt, width, ok, "濕度 " + hum + "%", "濕" + hum + "%"), a = air(txt, width, 10.5f);
        if (most < 1 || (h == null && a == null)) return new String[0];
        if (h == null || a == null) return new String[]{h == null ? a : h};
        String one = pick(txt, width, Math.max(ok, 10.5f), "濕度 " + hum + "%  " + a, "濕" + hum + "% " + a, "濕" + hum + "% ●空氣" + aqi);
        return txt.fit(one, width) >= ok ? new String[]{one} : most > 1 ? new String[]{h, a} : new String[]{a};
    }

    /** 5×1 與多地點時鐘的目前天氣：圖示、氣溫、描述 */
    private void now(float textW, float high, float x) {
        boolean old = d == null || (s.failed(slot.tid) && now - d.time > 2 * 3600000L);
        String alert = alerts.isEmpty() ? "" : alerts.get(0), temp = d == null ? "" : d.temp + "°", desc = old ? d == null ? "點此更新" : "未更新" : d.desc;
        if (!old && !alert.isEmpty() && txt.fit(alert, textW) >= 10.5f) desc = alert;
        // 氣溫、天氣、濕度、空氣。放不下就省略天氣文字（圖示已經表達），特報與「未更新」不省略；再放不下才省略濕度與空氣
        boolean must = old || (!alerts.isEmpty() && desc.equals(alert));
        float top = Math.min(29 * x * z, bold.fit(temp, textW)), least = Math.min(top, Math.max(15, high * .27f)) * bold.latin[2], ok = 9.6f, small = 0;
        String[] line = null;
        for (int k = old ? 4 : 0; k < 5 && line == null; k++) {      // 0 全部、1 省略天氣文字、2 只加空氣、3 只有空氣、4 只有天氣文字
            if (must && (k == 1 || k == 3)) continue;
            String[] wet = k == 4 ? new String[0] : k < 2 ? wet(textW, ok, 2) : aqi == null ? new String[0] : new String[]{air(txt, textW, 10.5f)};
            if (k < 4 && wet.length == 0) continue;
            List<String> l = new ArrayList<>(Arrays.asList(wet));
            if (k % 2 == 0) l.add(0, desc);
            float f = Math.min(14 * x * z, (high - 3 - least - 1.5f * l.size()) / l.size() / txt.cjk[2]);
            for (String t : l) f = Math.min(f, txt.fit(t, textW));
            if (f >= ok || k == 4) { small = clamp(f, 9.5f, 24); if (k % 2 == 1) l.add(0, ""); line = l.toArray(new String[0]); }
        }
        int n = 0; for (String t : line) if (!t.isEmpty()) n++;
        lead = n > 1 ? 1.5f : Math.min(3, high * .05f);
        line(R.id.now_desc, txt, small, line[0]); line(R.id.now_hum, txt, small, line.length > 1 ? line[1] : ""); line(R.id.now_air, txt, small, line.length > 2 ? line[2] : ""); lead = 0;
        line(R.id.now_temp, bold, clamp(Math.min(top, (high - n * (small * txt.cjk[2] + 1.5f) - 3) / bold.latin[2]), 12, 54), temp);
        icon(R.id.now_icon, d == null ? "cloud_sun" : d.icon);
        refresh = old;
    }
    // ==================== 5×N 多地點時鐘 ====================
    static final int ROW = 44;                 // 一排最少要這麼高，字才看得清楚
    private void world() {
        int n = slots.size(), fit = Math.max(1, (int) ((h - 2) / ROW));
        if (fit < n) fit = Math.max(1, (int) ((h - 2 - 24) / ROW));
        fit = Math.min(fit, n);
        v.removeAllViews(R.id.rows);
        for (int i = 0; i < fit; i++) v.addView(R.id.rows, new Renderer(c, widget, w - 12, (h - 2 - (fit < n ? 24 : 0)) / fit - 4, "row", i).v);
        text(R.id.more, fit < n ? "還有 " + (n - fit) + " 個地點，把工具拉高就會顯示" : "");
        size(Math.min(13, bold.fit("還有 5 個地點，把工具拉高就會顯示", w - 16)), R.id.more);
        v.setOnClickPendingIntent(R.id.more, settings());
    }

    /** 一個地點一排：左邊地名與時差，中間時間，右邊天氣。w、h 是這一排的寬與高 */
    private void row(int at) {
        v.setInt(R.id.row, "setBackgroundResource", res(c, "drawable", "row_" + s.ink() + "_" + at % 6));
        zones(R.id.time, R.id.date);
        float dp = c.getResources().getDisplayMetrics().density, one = w / 333, left = 14, room = w - left, unit = num.width("20:08", 1) / .96f;
        // ----- 時間與日期 -----
        String longest = DateFormat.is24HourFormat(c) ? "12/28 週三" : "上午 12/28 週三";
        float word = (Math.max(txt.width("晴時多雲", 10), aqi == null ? 0 : txt.width("●空氣" + (aqi > 99 ? "199" : "99"), 9.8f)) / .96f + 5) / .58f + 6;       // 天氣欄至少放得下四個字，或空氣品質
        float max = Math.min(room * (t > 1.1f ? .46f : .42f), room - word - 82 * one) - 8, date = clamp(Math.min(Math.min(14 * one * z, high() * .27f / txt.height), txt.fit(longest, max)), 9.5f, 20);
        float digits = clamp(Math.min(Math.min(42 * one * t, max / unit), (high() - date * txt.height) / num.height), 16, 90);
        float share = Math.max(digits * unit, txt.width(longest, date) / .96f) + 8, placeW = Math.min((room - share) * .54f, room - share - word) - 4, nowW = room - share - placeW - 4;
        time(digits); size(date, R.id.date);
        v.setViewPadding(R.id.place_area, Math.round(left * dp), 0, Math.round((room - placeW) * dp), 0);
        v.setViewPadding(R.id.clock_area, Math.round((left + placeW + 4) * dp), 0, Math.round(nowW * dp), 0);
        v.setViewPadding(R.id.now_area, Math.round((w - nowW) * dp), 0, 0, 0);
        // ----- 地點：名稱最醒目，下面寫行政區與時差 -----
        String place = slot.tid == null && slot.gps() && !foreign ? "設定地點" : label(slot, "", placeW, 14), area = slot.gps() ? "目前位置" : area(slot), gap = gap(zone, now), both = area.isEmpty() || gap.isEmpty() ? area + gap : area + "・" + gap;
        if (slot.gps() && place.equals("目前位置")) { area = ""; both = gap; }
        float want = clamp(14 * one * z, 10, 20);
        boolean three = !area.isEmpty() && !gap.isEmpty() && txt.fit(both, placeW) < Math.min(want, 12.5f) && high() >= 2 * 11 * txt.height + 15 * bold.height;
        if (!three && txt.fit(both, placeW) < 10) both = gap.isEmpty() ? area : gap;
        String sub = three ? area : both, sub2 = three ? gap : "";
        int lines = sub.isEmpty() ? 0 : three ? 2 : 1;
        float small = clamp(Math.min(Math.min(want, high() * .6f / (lines + 1) / txt.height), Math.min(txt.fit(sub, placeW), txt.fit(sub2, placeW))), 9, 20);
        text(R.id.place, place); text(R.id.sub, sub); text(R.id.sub2, sub2);
        size(clamp(Math.min(Math.min(21 * one * z, bold.fit(place, placeW)), (high() - lines * small * txt.height) / bold.height), 10, 34), R.id.place);
        size(small, R.id.sub, R.id.sub2);
        v.setOnClickPendingIntent(R.id.place_box, settings());
        v.setContentDescription(R.id.place_box, spoken(slot) + (gap.isEmpty() ? "" : "，比手機時間" + gap) + "。點一下開啟設定");
        v.setContentDescription(R.id.clock_box, spoken(slot) + "日期與時間。點一下開啟鬧鐘");
        now((nowW - 4) * .58f - 4, high(), one);
    }
    private float high() { return h - 4; }

    /** 和手機時間差多少；相同時回傳空字串 */
    static String gap(TimeZone zone, long now) {
        int m = (zone.getOffset(now) - TimeZone.getDefault().getOffset(now)) / 60000, a = Math.abs(m);
        String way = m > 0 ? "快" : "慢";
        return m == 0 ? "" : a % 60 == 0 ? way + " " + a / 60 + " 小時" : a % 60 == 30 ? way + " " + a / 60 + ".5 小時" : way + a / 60 + "時" + a % 60 + "分";
    }

    private boolean refresh;                  // 5×1 沒有更新按鈕；資料太舊時，點天氣就是更新

    /** 目前位置的短地名：放得下就加上縣市（臺北中正區），外地人才知道在哪；放不下只寫行政區。自訂地點用使用者取的名稱 */
    private String label(Store.Slot t, String tail, float width, float ok) {
        Geo.Town g = t.gps() && t.tid != null ? Geo.byId(c, t.tid) : null;
        return g == null ? t.name + tail : pick(bold, width, ok, g.county.substring(0, g.county.length() - 1) + g.name + tail, g.name + tail);
    }

    /** 自訂地點所在的行政區或城市；名稱本來就是它，或查不到時回傳空字串 */
    private String area(Store.Slot t) {
        if (t.gps() || t.tid == null) return "";
        Geo.Town g = Geo.byId(c, t.tid);
        String a = g != null ? g.name : OpenMeteo.city(c, t.tid).replaceAll("（.*", "");
        return t.name.contains(a) ? "" : a;
    }
    private String spoken(Store.Slot t) {
        Geo.Town g = t.tid == null ? null : Geo.byId(c, t.tid);
        return (t.gps() ? "目前位置" : t.name) + (g != null ? "，" + g.label() : area(t).isEmpty() ? "" : "，" + area(t));
    }
    private float fit2(String t, float width) { float r = 1000; for (String l : t.split("\n")) r = Math.min(r, bold.fit(l, width)); return r; }

    /** 5×1、5×2 的地點按鈕：多個地點時輪流切換，只有一個時開設定 */
    private void placeTap(boolean many) {
        Store.Slot next = slots.get((slots.indexOf(slot) + 1) % slots.size());
        v.setOnClickPendingIntent(R.id.place_box, many ? switchTo(next) : settings());
        v.setContentDescription(R.id.place_box, spoken(slot) + (many ? "。點一下切換到 " + spoken(next) : "。點一下開啟設定"));
    }

    // ==================== 5×2 精簡版 ====================
    private void compact() {
        boolean strip = h >= (t > 1.1f ? 190 : 150) && notice(true);      // 時間放大時，提示改寫在天氣下方，不另外佔一條
        if (!strip) notice(false);
        List<Weather.Day> days = d == null ? new ArrayList<>() : coming(d, now, zone);
        Weather.Day today = !days.isEmpty() && name(days.get(0).date, now, zone).equals("今天") ? days.remove(0) : null;
        float body = h - 9 - (strip ? STRIP : 0);
        boolean week = body >= 113 && !days.isEmpty();
        float main = week ? tall(body, 1.9f / 2.9f, .73f, 47, w - 12 - 52, .64f, 0, 0) : body, fore = body - main;
        stack(main, h - 8);
        float share = clock(47, w - 12 - 52, main, .42f, .64f, false), textW = (w - 12 - 52 - share - 14) * .6f - 1;

        // ----- 目前天氣 -----
        float ok = Math.max(9.6f, 11 * one * Math.min(z, 1.16f));
        String temp = d == null ? "" : d.temp + "°", feel = d == null || d.feel == null ? "" : "體感" + d.feel + "°", desc = d == null ? slot.tid == null && !foreign ? "請設定地點" : "點更新" : d.desc;
        String brief = strip ? "" : pick(txt, textW, ok, alerts.isEmpty() ? hint() : alerts.get(0), hint());   // 太矮放不下提示條，就取代高低溫那一行
        String range = !brief.isEmpty() ? brief : today == null ? "" : today.pop.isEmpty() ? range(today, "/") : pick(txt, textW, ok, range(today, "/") + " 雨" + today.pop + "%", range(today, "/"));
        float big = clamp(Math.min(Math.min(30 * x * z, main * .36f), bold.fit(temp, textW)), 14, 56);
        float small = Math.min(14 * x * z, txt.fit(feel, textW - 5 - bold.width(temp, big)));
        if (small < Math.max(10, 10.5f * one * z)) {                  // 氣溫旁放不下，就接在天氣描述後面；再放不下就省略，不硬縮
            if (!feel.isEmpty() && bold.fit(desc + " " + feel, textW) >= 12 * one * z) desc += " " + feel;
            feel = ""; small = 12;
        }
        // 濕度與空氣：一行「濕61% ●空氣62」；放不下就分兩行，再不行只留空氣，最後才省略
        float room = main - 3 - big * bold.latin[2]; int rows = 1 + (range.isEmpty() ? 0 : 1);
        String[] wet = wet(textW, Math.max(9.6f, 10.5f * one), Math.min(2, (int) (room / Math.max(10, ok) / txt.cjk[2] - .15f) - rows));
        room -= wet.length * 1.5f;
        float tiny = 100; for (String l : wet) tiny = Math.min(tiny, txt.fit(l, textW));
        tiny = Math.min(Math.min(14 * x * z, tiny), room / (rows + wet.length + .15f) / txt.cjk[2]);
        line(R.id.now_hum, txt, tiny, wet.length > 0 ? wet[0] : ""); line(R.id.now_air, txt, tiny, wet.length > 1 ? wet[1] : "");
        if (wet.length > 0) room -= wet.length * tiny * txt.cjk[2];
        float info = Math.min(Math.min(16 * x * z, txt.fit(range, textW)), room / (1.15f * bold.cjk[2] + txt.cjk[2]));
        if (info < ok && brief.isEmpty() && room / (1.15f * bold.cjk[2]) > info) { range = ""; info = Math.min(16 * x * z, room / (1.15f * bold.cjk[2])); }
        info = clamp(info, 9.5f, 26);
        line(R.id.now_temp, bold, big, temp); line(R.id.now_feel, txt, small, feel);
        lead = clamp((room - 2 - info * (1.15f * bold.cjk[2] + (range.isEmpty() ? 0 : txt.cjk[2]))) / 3, 0, info * .35f);
        line(R.id.now_range, txt, info, range);
        line(R.id.now_desc, bold, clamp(Math.min(info * 1.15f, bold.fit(desc, textW)), 9.5f, 30), desc);
        lead = 0;
        icon(R.id.now_icon, d == null ? "cloud_sun" : d.icon);

        // ----- 明天起的預報 -----
        v.setViewVisibility(R.id.forecast, week ? View.VISIBLE : View.GONE);
        int n = Math.min(z > 1.1f ? 3 : 4, days.size());
        if (week) {
            float dayW = ((w - 12) / n - 6) * .6f - 1, day = Math.min(16.5f * x * z, bold.fit("28°/28°", dayW));
            for (int i = 0; i < n; i++) day = Math.min(day, bold.fit(range(days.get(i), "/"), dayW));
            day = clamp(Math.min(day, (fore - 2) / (bold.cjk[2] + bold.latin[2])), 9.5f, 28);
            for (int i = 0; i < 4; i++) {
                v.setViewVisibility(DAY[i], i < n ? View.VISIBLE : View.GONE);
                if (i < n) day(i, days.get(i), "/", day);
            }
        }

        // ----- 右側按鈕：多個地點時輪流切換，只有一個時開設定 -----
        boolean many = slots.size() > 1;
        float tag = clamp(Math.min(12.5f * Math.min(z, 1.16f), (main / 2 - 21) / bold.height), 9.5f, 14);
        String place = slot.tid == null && !many && !foreign ? "設定" : label(slot, many ? " ›" : "", 51, 9.8f), stamp = stamp();
        String area = area(slot);
        float own = Math.min(tag, bold.fit(place, 51));
        boolean bare = false;                                         // 兩行放不下時收起圖示
        if (!area.isEmpty()) {
            place = slot.name + (many ? " ›" : "") + "\n" + area;
            float want = Math.min(12.5f * Math.min(z, 1.16f), fit2(place, 51)), two = 1.8f * bold.height;
            bare = (main / 2 - 22) / two < Math.min(want, 10.5f);
            own = clamp(Math.min(want, (main / 2 - (bare ? 2 : 22)) / two), 9.5f, 14);
        }
        v.setViewVisibility(R.id.place_icon, bare ? View.GONE : View.VISIBLE);
        size(own, R.id.place); v.setTextViewText(R.id.place, place);
        size(Math.min(tag, bold.fit(stamp, 51)), R.id.updated); v.setTextViewText(R.id.updated, stamp);
        v.setImageViewResource(R.id.place_icon, res(c, "drawable", "ui_" + slot.icon() + "_" + s.ink()));
        placeTap(many);
    }

    // ==================== 共用 ====================
    /**
     * 日期、時間。時間的字級完全依設定（base 是「標準」的字級），時間區的寬度跟著時間走，右側天氣用剩下的寬度；
     * lo、hi 是時間區最少、最多佔幾成。extras：下方加農曆與下一個鬧鐘，放不下就併成一行，再放不下才省略。回傳時間區的寬度。
     */
    private float clock(float base, float room, float main, float lo, float hi, boolean extras) {
        zones(R.id.date, R.id.ampm, R.id.time);
        float unit = num.width("20:08", 1) / .96f, most = room * hi;
        float head = clamp(Math.min(16 * x * Math.min(z, 1.16f), main * .2f), 9.5f, 26);
        float left = main - head * txt.height - 2;
        float want = Math.min(Math.min(base * x * t, left / num.height), (most - 13) / unit);
        float share = Math.max(room * lo, want * unit + 13), width = share - 13;
        head = Math.max(9.5f, Math.min(head, txt.fit("12月28日 週三上午", width - 7)));
        float digits = want;
        if (extras) {
            // 農曆與鬧鐘：先試兩行，再試併成一行，再試小一點的兩行，最後才只留一項。放大的時間最多讓出 12%
            String both = lunar.replace("農曆", "") + " " + alarm.replace("鬧鐘 ", "鬧鐘");
            boolean two = !lunar.isEmpty() && !alarm.isEmpty();
            String[][] tries = two ? new String[][]{{lunar, alarm}, {both, ""}, {lunar, alarm}, {"", alarm}, {lunar, ""}} : new String[][]{{lunar, alarm}};
            float[] least = {two ? 11.5f * one : 9.5f, 9.5f, 9.5f, 9.5f, 9.5f};
            String[] use = {"", ""}; float line = 9.5f;
            for (int k = 0; k < tries.length; k++) {
                int n = (tries[k][0].isEmpty() ? 0 : 1) + (tries[k][1].isEmpty() ? 0 : 1);
                if (n == 0) break;
                float fit = Math.min(head, Math.min(txt.fit(tries[k][0], width), txt.fit(tries[k][1], width))), min = Math.max(9.5f, least[k]);
                if (fit < min || (left - n * (min * txt.height + 1)) / num.height < want * .88f) continue;
                line = clamp(((left - want * num.height) / n - 1) / txt.height, min, fit);
                digits = Math.min(want, (left - n * (line * txt.height + 1)) / num.height);
                use = tries[k]; break;
            }
            size(line, R.id.lunar, R.id.alarm); text(R.id.lunar, use[0]); text(R.id.alarm, use[1]);
        }
        size(head, R.id.date, R.id.ampm);
        time(clamp(digits, 18, 130));
        split(share);
        v.setContentDescription(R.id.clock_box, (Store.abroad() || foreign ? slot.name + "當地" : "") + "日期與時間。" + (lunar.isEmpty() ? "" : lunar + "。") + (alarm.isEmpty() ? "" : alarm + "。") + "點一下開啟鬧鐘");
        return share;
    }
    /** 上半要多高：平常照比例 lo，時間放大而高度不夠時最多給到 hi，由預報讓出空間，但預報至少留 least */
    private float tall(float body, float lo, float hi, float base, float room, float most, int lines, float least) {
        float digits = Math.min(base * x * t, (room * most - 13) / (num.width("20:08", 1) / .96f));
        return clamp((digits * num.height + Math.min(16 * x * Math.min(z, 1.16f), body * lo * .2f) * txt.height * (1 + .85f * lines) + 3) * 1.03f, body * lo, Math.max(body * lo, Math.min(body * hi, body - least)));
    }
    private void stack(float main, float frame) {
        float dp = c.getResources().getDisplayMetrics().density;
        v.setViewPadding(R.id.main_area, 0, 0, 0, Math.round(Math.max(0, frame - main) * dp));
        v.setViewPadding(R.id.lower_area, 0, Math.round(main * dp), 0, 0);
    }
    /** 時間跟著標籤的地點走 */
    private void zones(int... ids) { for (int id : ids) v.setString(id, "setTimeZone", slot.zone()); }
    /** 圖示旁的文字：設定內容與字級，並收掉行上下的空白，讓圖示能放大 */
    private float lead;                                              // 額外行距（dp）
    private void line(int id, Ruler r, float size, String t) {
        text(id, t);
        if (t == null || t.isEmpty()) return;
        float px = size * c.getResources().getDisplayMetrics().density;
        float[] e = t.codePoints().anyMatch(k -> k >= 0x2E80) ? r.cjk : r.latin;
        size(size, id);
        v.setViewPadding(id, 0, Math.round(lead * c.getResources().getDisplayMetrics().density) - (int) (e[0] * px), 0, -(int) (e[1] * px));
    }
    private void time(float size) {
        float px = size * c.getResources().getDisplayMetrics().density;
        size(size, R.id.time);
        v.setViewPadding(R.id.time, 0, -Math.round(num.above * px), 0, -Math.round(num.below * px));
    }
    /** 時間區佔 share 寬，其餘給右側 */
    private void split(float share) {
        float dp = c.getResources().getDisplayMetrics().density;
        v.setViewPadding(R.id.clock_area, 0, 0, Math.round((w - 12 - share) * dp), 0);
        v.setViewPadding(R.id.now_area, Math.round(share * dp), 0, 0, 0);
    }
    /** 農曆照該地日期；鬧鐘一律是手機的時間，和標籤的時區不同時註明 */
    private void extras() {
        if (s.show("lunar")) lunar = lunar(now + zone.getOffset(now) - Cwa.TAIPEI.getOffset(now));
        if (s.show("alarm")) alarm = alarm(c, now);
        int phone = TimeZone.getDefault().getOffset(now);
        if (zone.getOffset(now) != phone) alarm = alarm.replace("鬧鐘 ", phone == Cwa.TAIPEI.getOffset(now) ? "鬧鐘 臺灣" : "鬧鐘 手機時間");
    }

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
        v.setContentDescription(R.id.notice, (alerts.isEmpty() ? "" : "天氣特報：" + String.join("、", alerts) + "。") + (rain == null ? "" : umbrella(rain, false) + "，記得帶傘。") + (foreign ? "" : "點一下開啟中央氣象署 App"));
        return true;
    }

    /** 最短的提示：「低溫橙燈」或「15時雨60%」 */
    private String hint() { return !alerts.isEmpty() ? alerts.get(0).replace("色燈號", "燈").replace("特報", "") : rain != null ? umbrella(rain, true) : ""; }

    private String umbrella(Weather.Rain r, boolean brief) {
        if (r.start <= now) return brief ? "降雨" + r.pop + "%" : "帶傘！降雨 " + r.pop + "%";
        Calendar k = Calendar.getInstance(zone); int today = k.get(Calendar.DAY_OF_YEAR);
        k.setTimeInMillis(r.start);
        String t = k.get(Calendar.HOUR_OF_DAY) + "時";
        return brief ? t + "雨" + r.pop + "%" : (k.get(Calendar.DAY_OF_YEAR) == today ? "" : "明天 ") + t + "後降雨 " + r.pop + "%";
    }

    /** 平常顯示更新時間；抓不到新資料時明講，不讓人誤以為是最新的 */
    private String stamp() {
        if (d == null) return "更新";
        String at = new SimpleDateFormat(now - d.time > 12 * 3600000L ? "M/d" : "HH:mm", Locale.TAIWAN).format(new Date(d.time));
        return s.failed(slot.tid) ? "未更新" : !foreign && !d.source.isEmpty() ? "備援 " + at : at;      // 臺灣地點不是氣象署資料時要讓人知道
    }

    private void day(int i, Weather.Day t, String slash, float size) {
        String name = name(t.date, now, zone);
        line(NAME[i], bold, size, name);
        line(TEMP[i], bold, size, range(t, slash));
        icon(ICON[i], t.icon);
        v.setContentDescription(DAY[i], name + " " + t.desc + "，最高 " + t.hi + " 度，最低 " + t.lo + " 度" + (t.pop.isEmpty() ? "" : "，降雨機率 " + t.pop + "%"));
    }

    private void taps() {
        String app = refresh ? "更新" : foreign ? "開啟 Google 天氣" : "開啟中央氣象署 App";
        PendingIntent cwa = refresh ? open(4, new Intent(c, RefreshActivity.class)) : !foreign ? open(2, new Intent(c, OpenActivity.class).setAction(OpenActivity.WEATHER))
                : open(9, new Intent(c, OpenActivity.class).setAction(OpenActivity.ABROAD).setData(android.net.Uri.parse("wc://abroad/" + slot.key)).putExtra("name", slot.gps() ? "" : slot.name));
        v.setOnClickPendingIntent(R.id.hour1, cwa); v.setOnClickPendingIntent(R.id.hour2, cwa);
        v.setOnClickPendingIntent(R.id.clock_box, open(1, new Intent(c, OpenActivity.class).setAction(OpenActivity.CLOCK)));
        v.setOnClickPendingIntent(R.id.now_box, cwa);
        v.setOnClickPendingIntent(R.id.forecast, cwa);
        v.setOnClickPendingIntent(R.id.notice, cwa);
        v.setOnClickPendingIntent(R.id.refresh_box, open(4, new Intent(c, RefreshActivity.class)));
        v.setContentDescription(R.id.refresh_box, d == null ? "更新天氣" : "更新天氣。上次更新 " + new SimpleDateFormat("M月d日 HH:mm", Locale.TAIWAN).format(new Date(d.time)) + (d.source.isEmpty() ? "" : "，資料來自 Open-Meteo"));
        if (d != null) v.setContentDescription(R.id.now_box, slot.name + "目前天氣 " + d.desc + "，氣溫 " + d.temp + " 度" + (d.feel == null ? "" : "，體感 " + d.feel + " 度") + (hum == null ? "" : "，濕度 " + hum + "%") + (aqi == null ? "" : "，空氣品質 " + aqi + "，" + Air.FULL[Air.level(aqi)] + (d.aqiSite.isEmpty() ? "" : "，" + d.aqiSite + "測站")) + "。點一下" + app);
    }

    private PendingIntent settings() { return open(3, new Intent(c, SettingsActivity.class).setData(android.net.Uri.parse("wc://settings/" + widget)).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); }
    private PendingIntent switchTo(Store.Slot t) {
        return PendingIntent.getBroadcast(c, 0, WeatherWidget.tab(c, widget, t.key).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private PendingIntent open(int code, Intent i) {
        return PendingIntent.getActivity(c, code, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 量測字型實際的寬與高（各廠牌手機的字型不同），換算成放得下的字級。字型表與 make_layouts.py 的 fonts 相同 */
    static final class Ruler {
        final TextPaint p = new TextPaint();
        final float height, above, below;
        /** 中文行、純數字行：上方、下方的空白，與收掉空白後的行高 */
        final float[] cjk, latin;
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
            StaticLayout box = l.build();
            cjk = tight("週國體0("); latin = tight("0°/%-(");
            if (role > 0) { above = below = 0; height = box.getHeight() / 100f; return; }
            // 數字上下字型自帶的空白（手寫字型特別多）收掉，只留一點放陰影，省下的高度給時間和下方的農曆、鬧鐘
            Rect r = new Rect(); p.getTextBounds("0123456789:", 0, 11, r);
            float base = box.getLineBaseline(0);
            above = Math.max(0, (base + r.top) / 100 - .09f); below = Math.max(0, (box.getHeight() - base - r.bottom) / 100 - .09f);
            height = box.getHeight() / 100f - above - below;
        }
        private float[] tight(String t) {
            StaticLayout.Builder l = StaticLayout.Builder.obtain(t, 0, t.length(), p, 10000).setIncludePad(false);
            if (Build.VERSION.SDK_INT >= 28) l.setUseLineSpacingFromFallbacks(true);
            StaticLayout box = l.build(); Rect r = new Rect(); p.getTextBounds(t, 0, t.length(), r);
            float base = box.getLineBaseline(0), up = Math.max(0, (base + r.top) / 100 - .06f), down = Math.max(0, (box.getHeight() - base - r.bottom) / 100 - .06f);
            return new float[]{up, down, box.getHeight() / 100f - up - down};
        }
        float width(String t, float size) { return p.measureText(t) * size / 100; }
        float fit(String t, float width) { return t.isEmpty() ? 1000 : Math.max(0, width) * .96f / p.measureText(t) * 100; }
    }

    /** 由長到短挑第一個放得下的寫法；都放不下就用最短的 */
    private static String pick(Ruler r, float width, float ok, String... t) {
        for (String s : t) if (r.fit(s, width) >= ok) return s;
        return t[t.length - 1];
    }

    /** 過了當地午夜，昨天的預報就不再顯示 */
    static List<Weather.Day> coming(Weather d, long now, TimeZone zone) {
        String today = today(now, zone);
        List<Weather.Day> r = new ArrayList<>();
        for (Weather.Day x : d.days) if (x.date.compareTo(today) >= 0) r.add(x);
        return r;
    }
    private static String today(long now, TimeZone zone) { SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US); f.setTimeZone(zone); return f.format(new Date(now)); }

    static String name(String date, long now, TimeZone zone) {
        if (date.equals(today(now, zone))) return "今天";
        Calendar k = Calendar.getInstance(zone);
        k.set(Integer.parseInt(date.substring(0, 4)), Integer.parseInt(date.substring(5, 7)) - 1, Integer.parseInt(date.substring(8)), 12, 0);
        return "週" + "日一二三四五六".charAt(k.get(Calendar.DAY_OF_WEEK) - 1);
    }

    private static String range(Weather.Day t, String slash) { return t.hi + "°" + slash + t.lo + "°"; }
    private void icon(int id, String name) {
        String set = s.style().equals("pro") && s.ink().equals("dark") ? "prodark" : s.style();
        int r = name.isEmpty() ? 0 : res(c, "drawable", "ic_" + set + "_" + name);
        v.setImageViewResource(id, r == 0 ? android.R.color.transparent : r);
    }
    private void text(int id, String t) {
        CharSequence show = t == null ? "" : t;
        int at = t == null ? -1 : t.indexOf('●');
        if (at >= 0 && aqi != null) {                                  // 空氣品質的圓點著色
            SpannableString p = new SpannableString(t);
            p.setSpan(new android.text.style.ForegroundColorSpan((s.ink().equals("light") ? Air.LIGHT : Air.DARK)[Air.level(aqi)]), at, at + 1, 0);
            show = p;
        }
        v.setTextViewText(id, show); v.setViewVisibility(id, t == null || t.isEmpty() ? View.GONE : View.VISIBLE); }
    private void size(float dp, int... ids) { for (int id : ids) v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp); }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
    static int res(Context c, String type, String name) { return c.getResources().getIdentifier(name, type, "tw.weatherclock.widget"); }
}
