package tw.weatherclock.widget;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.provider.CalendarContract.*;
import android.text.TextPaint;
import java.util.*;

/** 讀手機行事曆（唯讀），以及畫月曆。行程只在手機裡顯示，不會存檔也不會上傳。 */
final class Agenda {
    static final class Event { long id, begin, end; boolean allDay; String title; int color; }
    static final int DAYS = 30;

    static boolean allowed(Context c) { return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED; }

    /** 這段時間內的行程，依開始時間排序。已婉拒、已取消，或在行事曆 App 裡隱藏的都不列 */
    static List<Event> query(Context c, long from, long to) {
        List<Event> r = new ArrayList<>();
        if (!allowed(c)) return r;
        Uri2 u = new Uri2(from - 86400000L, to + 86400000L);          // 全天行程以格林威治時間記錄，前後多抓一天再篩
        String[] col = {Instances.EVENT_ID, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.TITLE, Instances.DISPLAY_COLOR};
        String where = Instances.VISIBLE + "=1 AND (" + Instances.STATUS + " IS NULL OR " + Instances.STATUS + "!=" + Events.STATUS_CANCELED + ") AND ("
                + Instances.SELF_ATTENDEE_STATUS + " IS NULL OR " + Instances.SELF_ATTENDEE_STATUS + "!=" + Attendees.ATTENDEE_STATUS_DECLINED + ")";
        try (Cursor k = c.getContentResolver().query(u.uri, col, where, null, Instances.BEGIN)) {
            while (k != null && k.moveToNext()) {
                Event e = new Event();
                e.id = k.getLong(0); e.begin = k.getLong(1); e.end = k.getLong(2); e.allDay = k.getInt(3) == 1;
                String t = k.getString(4);
                e.title = t == null || t.trim().isEmpty() ? "（無標題）" : t.trim().replaceAll("\\s+", " ");
                e.color = k.getInt(5) | 0xFF000000;
                if (e.allDay) { e.begin = local(e.begin); e.end = local(e.end); }
                if (e.end <= e.begin) e.end = e.begin + 1;
                if (e.end > from && e.begin < to) r.add(e);
            }
        } catch (RuntimeException ignored) { }                       // 有些手機沒有行事曆資料庫
        r.sort(Comparator.<Event>comparingLong(e -> e.begin).thenComparing(e -> !e.allDay));
        return r;
    }
    private static final class Uri2 {
        final android.net.Uri uri;
        Uri2(long a, long b) { android.net.Uri.Builder k = Instances.CONTENT_URI.buildUpon(); ContentUris.appendId(k, a); ContentUris.appendId(k, b); uri = k.build(); }
    }

    /** 格林威治的零時 → 手機時區同一天的零時 */
    private static long local(long utc) {
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC")), l = Calendar.getInstance();
        u.setTimeInMillis(utc); l.clear(); l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH));
        return l.getTimeInMillis();
    }

    static long midnight(long t, int plus) {
        Calendar k = Calendar.getInstance(); k.setTimeInMillis(t);
        k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0); k.add(Calendar.DATE, plus);
        return k.getTimeInMillis();
    }

    /** 例如「今天 14:00」「明天 全天」「週三 09:30」「1/15 10:00」；進行中的寫到什麼時候 */
    static String when(Event e, long now, boolean h24) {
        long today = midnight(now, 0);
        if (e.begin < (e.allDay ? today : now + 1)) {
            if (!e.allDay) return e.end < midnight(now, 1) ? "進行中・到 " + text(e.end, h24 ? "HH:mm" : "ah:mm") : "進行中・到 " + text(e.end, "M/d");
            return e.end <= midnight(now, 1) ? "今天 全天" : "今天・到 " + text(e.end - 1, "M/d");
        }
        String d = e.begin < midnight(now, 1) ? "今天" : e.begin < midnight(now, 2) ? "明天" : text(e.begin, e.begin < midnight(now, 7) ? "EEE" : "M/d");
        return d + " " + (e.allDay ? "全天" : text(e.begin, h24 ? "HH:mm" : "ah:mm"));
    }
    private static String text(long t, String f) { return new java.text.SimpleDateFormat(f, Locale.TAIWAN).format(new Date(t)); }

    // ---------- 月曆 ----------
    /** 這個月要畫幾週 */
    static int weeks(long now) {
        Calendar k = first(now);
        return (k.get(Calendar.DAY_OF_WEEK) - 1 + k.getActualMaximum(Calendar.DAY_OF_MONTH) + 6) / 7;
    }
    private static Calendar first(long now) { Calendar k = Calendar.getInstance(); k.setTimeInMillis(midnight(now, 0)); k.set(Calendar.DAY_OF_MONTH, 1); return k; }

    /** 週日開始的月曆：今天用實心圓，有行程的日子下面有一點。size：數字字級上限（dp） */
    static Bitmap month(float w, float h, float dp, float size, boolean light, Typeface face, long now, List<Event> events) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w * dp)), Math.max(1, Math.round(h * dp)), Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b); g.scale(dp, dp);
        Calendar k = first(now);
        int rows = weeks(now), lead = k.get(Calendar.DAY_OF_WEEK) - 1, last = k.getActualMaximum(Calendar.DAY_OF_MONTH), today = day(now);
        float cw = w / 7, ch = h / (rows + 1), s = Math.min(size, Math.min(ch * .62f, cw * .62f));
        int ink = light ? 0xFFFFFFFF : 0xFF1B2436, red = light ? 0xFFFFC2B3 : 0xFFB4381F;
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG); p.setTypeface(face); p.setTextAlign(Paint.Align.CENTER);
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        int glow = light ? 0xB3000000 : 0x99FFFFFF;
        for (int i = 0; i < 7; i++) {
            p.setTextSize(s * .92f); p.setColor(i == 0 || i == 6 ? red : ink); p.setShadowLayer(2.5f, 0, light ? .7f : 0, glow);
            g.drawText("日一二三四五六".substring(i, i + 1), cw * (i + .5f), base(p, ch * .5f), p);
        }
        for (int d = 1; d <= last; d++) {
            int i = lead + d - 1; float x = cw * (i % 7 + .5f), y = ch * (i / 7 + 1.44f);
            k.set(Calendar.DAY_OF_MONTH, d);
            long a = k.getTimeInMillis(), z = midnight(a, 1);
            boolean now1 = d == today, any = false;
            for (Event e : events) if (e.begin < z && e.end > a) { any = true; break; }
            if (now1) { dot.setColor(light ? 0xFFFFD166 : 0xFF2A5BD7); g.drawCircle(x, y, Math.min(cw * .48f, ch * .46f), dot); p.clearShadowLayer(); }
            else p.setShadowLayer(2.5f, 0, light ? .7f : 0, glow);
            p.setTextSize(s); p.setColor(now1 ? light ? 0xFF1B2436 : 0xFFFFFFFF : i % 7 == 0 || i % 7 == 6 ? red : ink);
            g.drawText(String.valueOf(d), x, base(p, any ? y - ch * .05f : y), p);
            if (any) { dot.setColor(now1 ? p.getColor() : light ? 0xFF8FD0FF : 0xFF1F63C9); g.drawCircle(x, y + ch * .33f, Math.max(1.5f, ch * .065f), dot); }
        }
        return b;
    }
    private static float base(Paint p, float middle) { Rect r = new Rect(); p.getTextBounds("8", 0, 1, r); return middle - r.exactCenterY(); }
    private static int day(long t) { Calendar k = Calendar.getInstance(); k.setTimeInMillis(t); return k.get(Calendar.DAY_OF_MONTH); }
}
