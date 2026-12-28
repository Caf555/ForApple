package tw.weatherclock.widget;

import static org.junit.Assert.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowApplication;

/** 測試共用：假的氣象署網站、截圖與裁切檢查 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rTW-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class WidgetBase {
    static final long NOW = 1798348620000L; // 2026-12-27 13:17 臺北
    Context c;

    @Before public void setUp() { c = RuntimeEnvironment.getApplication(); TimeZone.setDefault(Cwa.TAIPEI); }

    static String read(String n) throws IOException {
        try (InputStream in = WidgetTest.class.getResourceAsStream("/cwa/" + n)) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    }
    static String fake(String path) throws IOException {
        if (path.contains("Week")) return read("week.html");
        if (path.contains("3hr")) return read("3hr.html");
        if (path.contains("GT_T")) return read("gt63.js");
        if (path.contains("County/63")) return read("obs63.js");
        if (path.contains("Warning_63")) return read("warn63.js");
        if (path.contains("Warning_Content")) return read("warn.js");
        throw new IOException(path);
    }
    Weather sample() throws IOException { return air(Cwa.load(c, Geo.byId(c, "6300700"), WidgetTest::fake, NOW), 62); }
    static Weather air(Weather w, int aqi) { w.aqi = aqi; w.aqiTime = System.currentTimeMillis(); w.aqiSite = "萬華"; return w; }

    /** 假的手機行事曆：開會、看牙醫、全天生日、進行中的課、跨日旅行 */
    public static class Events extends ContentProvider {
        static List<Object[]> rows = new ArrayList<>();
        @Override public boolean onCreate() { return true; }
        @Override public android.database.Cursor query(android.net.Uri u, String[] col, String w, String[] a, String o) {
            android.database.MatrixCursor k = new android.database.MatrixCursor(col);
            List<String> p = u.getPathSegments(); long from = Long.parseLong(p.get(p.size() - 2)), to = Long.parseLong(p.get(p.size() - 1));
            for (Object[] r : rows) if ((long) r[2] >= from && (long) r[1] <= to) k.addRow(r);
            return k;
        }
        @Override public String getType(android.net.Uri u) { return null; }
        @Override public android.net.Uri insert(android.net.Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
        @Override public int delete(android.net.Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
        @Override public int update(android.net.Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    }
    static final long HOUR = 3600000L, DAY = 24 * HOUR;
    void events(long now) {
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_CALENDAR);
        Robolectric.buildContentProvider(Events.class).create("com.android.calendar");
        long day = Agenda.midnight(now, 0), utc = day + TimeZone.getDefault().getOffset(day);
        Events.rows = List.of(new Object[]{1L, now + 2 * HOUR, now + 3 * HOUR, 0, "專案進度會議與下季規劃討論", 0xFF3F7DE8}, new Object[]{2L, day + DAY + 9 * HOUR, day + DAY + 10 * HOUR, 0, "看牙醫", 0xFFE5674C},
                new Object[]{3L, utc + 2 * DAY, utc + 3 * DAY, 1, "媽媽生日", 0xFF37A667}, new Object[]{4L, now - HOUR, now + HOUR / 2, 0, "英文課", 0xFFB06BE0},
                new Object[]{5L, utc + 5 * DAY, utc + 8 * DAY, 1, "花蓮旅行", 0xFFE0A030}, new Object[]{6L, now - 3 * HOUR, now - 2 * HOUR, 0, "已經結束", 0}, new Object[]{7L, day + 12 * DAY + 14 * HOUR, day + 12 * DAY + 15 * HOUR, 0, "", 0},
                new Object[]{8L, utc - DAY, utc, 1, "昨天的全天行程", 0});
    }

    /** 假的 Open-Meteo 回應（依官方文件的格式）：東京，2026-12-27 14:17 */
    static String openMeteo(long now) {
        long h0 = (now + 9 * HOUR) / DAY * DAY - 9 * HOUR;
        StringBuilder ht = new StringBuilder(), t = new StringBuilder(), z = new StringBuilder(), p = new StringBuilder(), y = new StringBuilder(), dt = new StringBuilder(), hi = new StringBuilder(), lo = new StringBuilder(), dc = new StringBuilder();
        for (int i = 0; i < 168; i++) { String q = i == 0 ? "" : ","; ht.append(q).append((h0 + i * HOUR) / 1000); t.append(q).append(5 + i % 24 / 3.0); z.append(q).append(i % 5 == 0 ? 61 : 2); p.append(q).append(i == 166 ? "null" : i % 100); y.append(q).append(i % 24 > 6 && i % 24 < 17 ? 1 : 0); }
        for (int i = 0; i < 7; i++) { String q = i == 0 ? "" : ","; dt.append(q).append((h0 + i * DAY) / 1000); hi.append(q).append(11.6 + i); lo.append(q).append(-1.4 + i); dc.append(q).append(new int[]{0, 1, 2, 3, 63, 73, 95}[i]); }
        return "{\"latitude\":35.7,\"longitude\":139.7,\"utc_offset_seconds\":32400,\"timezone\":\"Asia/Tokyo\",\"current\":{\"time\":" + now / 1000 + ",\"interval\":900,\"temperature_2m\":9.6,\"apparent_temperature\":6.2,\"relative_humidity_2m\":41,\"weather_code\":1,\"is_day\":1,\"pressure_msl\":1018.4,\"wind_speed_10m\":12.7,\"wind_direction_10m\":354},"
                + "\"hourly\":{\"time\":[" + ht + "],\"temperature_2m\":[" + t + "],\"weather_code\":[" + z + "],\"precipitation_probability\":[" + p + "],\"is_day\":[" + y + "]},"
                + "\"daily\":{\"time\":[" + dt + "],\"weather_code\":[" + dc + "],\"temperature_2m_max\":[" + hi + "],\"temperature_2m_min\":[" + lo + "],\"precipitation_probability_max\":[10,20,null,30,80,90,100]}}";
    }

    void shot(String name, int[] z, String ink, List<String> bad) throws IOException {
        float dp = c.getResources().getDisplayMetrics().density;
        org.robolectric.android.controller.ActivityController<Activity> k = Robolectric.buildActivity(Activity.class).setup();
        Activity a = k.get();
        FrameLayout box = new FrameLayout(a);
        View v = Renderer.draw(c, 1, z[0], z[1], z.length > 2 ? z[2] : 3).apply(a, box);
        box.addView(v, -1, -1);
        a.setContentView(box);
        int W = (int) (z[0] * dp), H = (int) (z[1] * dp);
        box.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        box.layout(0, 0, W, H);
        check(v, name + z[0] + "x" + z[1], bad);
        save(box, name + "_" + z[0] + "x" + z[1], ink.equals("light") ? new int[]{0xFF1E2A4D, 0xFF4C6699} : new int[]{0xFFF4EBDD, 0xFFC9DDEE});
        k.pause().stop().destroy();
    }

    void check(View v, String where, List<String> bad) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) check(g.getChildAt(i), where, bad); }
        View p = (View) v.getParent();
        if (v instanceof TextView && ((TextView) v).getText().length() > 0) {
            TextView t = (TextView) v;
            boolean cut = t.getLayout().getEllipsisCount(0) > 0;
            if (java.util.Arrays.stream(Renderer.EV_TEXT).anyMatch(i -> i == t.getId())) {
                cut = false;                                          // 行程標題太長可以省略，但時間要完整、標題要從第二行開始
                int br = t.getText().toString().indexOf('\n');
                if (br > 0 && t.getLayout().getLineEnd(0) != br + 1) bad.add(where + ":行程換行 " + t.getText());
            }
            if (cut && where.startsWith("long") && t.getId() == R.id.now_desc) cut = false;   // 特別長的天氣描述允許省略
            if (cut || v.getTop() < 0 || v.getBottom() > p.getHeight() + 1 || v.getRight() > p.getWidth() + 1 || t.getLayout().getHeight() + Math.min(0, t.getPaddingTop()) + Math.min(0, t.getPaddingBottom()) > v.getHeight() + 1)
                bad.add(where + ":" + t.getText());
        }
        if (v instanceof ImageView && v.getHeight() < 14 * c.getResources().getDisplayMetrics().density) bad.add(where + ":圖示太小");
    }

    static void save(View v, String name, int[] bg) throws IOException {
        String dir = System.getProperty("shots", "");
        if (dir.isEmpty()) return;
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(b);
        Paint p = new Paint(); p.setShader(new LinearGradient(0, 0, v.getWidth(), v.getHeight(), bg, null, Shader.TileMode.CLAMP));
        k.drawPaint(p); v.draw(k);
        try (OutputStream o = Files.newOutputStream(Paths.get(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
