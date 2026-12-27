package tw.weatherclock.widget;

import static org.junit.Assert.*;
import android.app.Activity;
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

/** 用真實的氣象署頁面（2026-12-27 13 時，存在 test/resources/cwa）檢查解析、定位、版面與連結。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rTW-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WidgetTest {
    static final long NOW = 1798348620000L; // 2026-12-27 13:17 臺北
    Context c;

    @Before public void setUp() { c = RuntimeEnvironment.getApplication(); }

    static String read(String n) throws IOException {
        try (InputStream in = WidgetTest.class.getResourceAsStream("/cwa/" + n)) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    }
    static String fake(String path) throws IOException {
        if (path.contains("Week")) return read("week.html");
        if (path.contains("3hr")) return read("3hr.html");
        if (path.contains("GT_T")) return read("gt63.js");
        if (path.contains("County/63")) return read("obs63.js");
        throw new IOException(path);
    }
    Weather sample() throws IOException { return Cwa.load(c, Geo.byId(c, "6300700"), WidgetTest::fake, NOW); }

    @Test public void parse() throws Exception {
        Weather w = Weather.fromJson(sample().toJson());
        assertEquals("臺北市 萬華區", w.place);
        assertEquals("陰", w.desc); assertEquals("overcast", w.icon);
        assertEquals(12, (int) w.temp); assertEquals(10, (int) w.feel); assertEquals(61, (int) w.hum);
        assertEquals(1027, (int) w.press);
        assertNotNull(w.wind); assertTrue(w.windDir, w.windDir.endsWith("風"));
        assertEquals(7, w.days.size());
        Weather.Day d = w.days.get(0), last = w.days.get(6);
        assertEquals("2026-12-27", d.date); assertEquals(13, (int) d.hi); assertEquals(11, (int) d.lo); assertEquals("20", d.pop);
        assertEquals("2027-01-02", last.date); assertEquals("", last.pop);
        assertEquals("今天", Renderer.name(d.date, NOW)); assertEquals("週六", Renderer.name(last.date, NOW));
        assertEquals("2026-12-28", Renderer.coming(w, NOW + 86400000L).get(0).date);
    }

    /** 連到真正的氣象署網站，每個縣市抽一個鄉鎮；設定 WC_LIVE=1 才會執行 */
    @Test public void live() throws Exception {
        Assume.assumeNotNull(System.getenv("WC_LIVE"));
        Set<String> seen = new HashSet<>();
        for (Geo.Town t : Geo.towns(c)) {
            if (!seen.add(t.cid)) continue;
            Weather w = Cwa.load(c, t, Cwa.HTTP, System.currentTimeMillis());
            System.out.println(w.place + " " + w.temp + "° 體感" + w.feel + " 濕" + w.hum + " " + w.press + "hPa " + w.windDir + w.wind + " " + w.desc + "/" + w.icon + " " + w.days.size() + "天");
            assertTrue(w.place, w.days.size() >= 6 && w.hum != null && w.feel != null && w.wind != null && !w.icon.isEmpty());
        }
        assertEquals(22, seen.size());
    }

    @Test public void brokenPage() {
        try { Cwa.load(c, Geo.byId(c, "6300700"), p -> "<html>維護中</html>", NOW); fail(); } catch (IOException expected) { }
    }

    @Test public void icons() {
        String[][] t = {{"晴", "sun"}, {"晴時多雲", "sun_cloud"}, {"多雲時晴", "cloud_sun"}, {"多雲時陰", "cloud_sun"}, {"陰時多雲", "overcast"}, {"陰短暫雨", "rain"},
                {"多雲午後短暫雷陣雨", "thunder"}, {"晴午後短暫陣雨", "sun_rain"}, {"多雲有霧", "fog"}, {"陰有雨或雪", "snow"}};
        for (String[] x : t) assertEquals(x[0], x[1], Weather.iconFor(x[0], false));
        for (String s : new String[]{"cute", "pro", "prodark", "classic", "retro", "paper"}) for (boolean night : new boolean[]{true, false}) for (String[] x : t)
            assertNotEquals(0, Renderer.res(c, "drawable", "ic_" + s + "_" + Weather.iconFor(x[0], night)));
    }

    @Test public void locate() {
        Object[][] t = {{25.0375, 121.4997, "臺北市 萬華區"}, {25.0340, 121.5645, "臺北市 信義區"}, {23.4700, 120.9573, null}, {22.6273, 120.3014, null},
                {24.4367, 118.3186, "金門縣 金城鎮"}, {26.1577, 119.9518, "連江縣 南竿鄉"}, {23.5655, 119.5663, "澎湖縣 馬公市"}, {22.0438, 121.5484, "臺東縣 蘭嶼鄉"},
                {23.9871, 121.6015, "花蓮縣 花蓮市"}, {24.1425, 120.6795, "臺中市 中區"}};
        for (Object[] x : t) {
            Geo.Town g = Geo.find(c, (double) x[0], (double) x[1]);
            assertNotNull(g); System.out.println(x[0] + "," + x[1] + " " + g.label());
            if (x[2] != null) assertEquals(x[2], g.label());
        }
        assertNull(Geo.find(c, 35.68, 139.76));                 // 東京
        assertNull(Geo.find(c, 23.6, 123.5));                   // 外海
        assertEquals(368, Geo.towns(c).size());
    }

    @Test public void openApps() {
        ShadowApplication app = Shadows.shadowOf(RuntimeEnvironment.getApplication());
        Robolectric.buildActivity(OpenActivity.class, new Intent(OpenActivity.CLOCK)).create();
        assertEquals("android.intent.action.SHOW_ALARMS", app.getNextStartedActivity().getAction());
        Robolectric.buildActivity(OpenActivity.class, new Intent(OpenActivity.WEATHER)).create();
        assertEquals("market://details?id=org.cwb", app.getNextStartedActivity().getDataString());
        ComponentName n = new ComponentName("org.cwb", "org.cwb.Main");
        IntentFilter f = new IntentFilter(Intent.ACTION_MAIN); f.addCategory(Intent.CATEGORY_LAUNCHER);
        Shadows.shadowOf(c.getPackageManager()).addActivityIfNotPresent(n);
        try { Shadows.shadowOf(c.getPackageManager()).addIntentFilterForActivity(n, f); } catch (Exception e) { throw new AssertionError(e); }
        Robolectric.buildActivity(OpenActivity.class, new Intent(OpenActivity.WEATHER)).create();
        assertEquals("org.cwb", app.getNextStartedActivity().getComponent().getPackageName());
    }

    /** 從桌面新增：離開設定畫面後，工具要畫好、排好更新，並回報成功 */
    @Test public void adding() throws Exception {
        Store s = new Store(c); Weather w = sample(); w.time = System.currentTimeMillis();
        s.set("weather", w.toJson()); s.set("tid", "6300700"); s.set("auto", false); s.set("style", "retro");
        android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(c);
        int id = Shadows.shadowOf(m).createWidget(CompactWidget.class, R.layout.compact_light_pro);
        android.appwidget.AppWidgetProviderInfo info = new android.appwidget.AppWidgetProviderInfo();
        info.provider = new ComponentName(c, CompactWidget.class);
        Shadows.shadowOf(m).addBoundWidget(id, info);
        c.getSystemService(android.app.job.JobScheduler.class).cancelAll();
        org.robolectric.android.controller.ActivityController<SettingsActivity> k = Robolectric.buildActivity(SettingsActivity.class,
                new Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup();
        k.pause();
        assertEquals(Activity.RESULT_OK, Shadows.shadowOf(k.get()).getResultCode());
        assertNotNull(c.getSystemService(android.app.job.JobScheduler.class).getPendingJob(Updater.PERIODIC));
        View v = Shadows.shadowOf(m).getViewFor(id);
        assertEquals("萬華區", ((TextView) v.findViewById(R.id.place)).getText().toString());
        assertTrue(v.findViewById(R.id.clock_box).hasOnClickListeners() && v.findViewById(R.id.now_box).hasOnClickListeners()
                && v.findViewById(R.id.forecast).hasOnClickListeners() && v.findViewById(R.id.refresh_box).hasOnClickListeners());
        k.stop().destroy();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    /** 每種風格、大小都不能有被裁切的字；設定 WC_SHOTS=資料夾 會另外存圖 */
    @Test public void layouts() throws Exception {
        Weather w = sample();
        long shift = System.currentTimeMillis() - NOW; w.time += shift;
        for (int i = 0; i < w.days.size(); i++) w.days.get(i).date = Cwa.format("yyyy-MM-dd").format(new Date(System.currentTimeMillis() + i * 86400000L));
        List<String> bad = new ArrayList<>();
        Store s = new Store(c);
        for (String ink : new String[]{"light", "dark"}) {      // 剪紙風格（樣稿階段，尚未放進設定選單）
            s.set("ink", ink); s.set("style", "paper"); s.set("bg", "none"); s.set("weather", w.toJson());
            shot("paper_" + ink, new int[]{345, 260}, ink, bad); shot("paper_" + ink, new int[]{345, 160, 2}, ink, bad);
        }
        int[][] sizes = {{345, 260}, {300, 200}, {390, 300}, {345, 340}, {260, 190}, {600, 200}, {345, 130},
                {345, 160, 2}, {345, 140, 2}, {300, 135, 2}, {390, 190, 2}, {345, 220, 2}, {260, 130, 2}, {600, 112, 2}, {345, 165}};
        for (int[] z : sizes) for (String ink : new String[]{"light", "dark"}) for (String st : Store.STYLES) {
            s.set("ink", ink); s.set("style", st); s.set("bg", "none"); s.set("weather", w.toJson());
            shot(st + "_" + ink, z, ink, bad);
        }
        View p = LayoutInflater.from(c).inflate(R.layout.widget_preview, new FrameLayout(c), false);
        float q = c.getResources().getDisplayMetrics().density;
        p.measure(View.MeasureSpec.makeMeasureSpec((int) (345 * q), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((int) (260 * q), View.MeasureSpec.EXACTLY));
        p.layout(0, 0, p.getMeasuredWidth(), p.getMeasuredHeight());
        save(p, "preview", new int[]{0, 0});
        p = LayoutInflater.from(c).inflate(R.layout.compact_preview, new FrameLayout(c), false);
        p.measure(View.MeasureSpec.makeMeasureSpec((int) (345 * q), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((int) (160 * q), View.MeasureSpec.EXACTLY));
        p.layout(0, 0, p.getMeasuredWidth(), p.getMeasuredHeight());
        check(p, "preview", bad); save(p, "preview2", new int[]{0, 0});
        s.set("style", "classic"); s.set("ink", "light"); s.set("bg", "soft"); shot("soft", sizes[0], "light", bad);
        s.set("bg", "none"); w.place = "高雄市 那瑪夏區"; w.temp = -10; w.feel = -12; w.hum = 100; w.windDir = "東北東風"; w.wind = 108; w.desc = "多雲時陰短暫陣雨或雷雨";
        for (Weather.Day d : w.days) { d.hi = -10; d.lo = -12; d.pop = "100"; }
        s.set("weather", w.toJson()); s.set("failed", true); shot("long", sizes[0], "light", bad); shot("long", sizes[7], "light", bad); shot("long", sizes[9], "light", bad);
        s.set("weather", (String) null); s.set("failed", false); shot("empty", sizes[0], "light", bad); shot("empty", sizes[7], "light", bad);
        System.out.println("裁切：" + bad);
        assertTrue(bad.toString(), bad.isEmpty());
    }

    void shot(String name, int[] z, String ink, List<String> bad) throws IOException {
        float dp = c.getResources().getDisplayMetrics().density;
        org.robolectric.android.controller.ActivityController<Activity> k = Robolectric.buildActivity(Activity.class).setup();
        Activity a = k.get();
        FrameLayout box = new FrameLayout(a);
        View v = Renderer.draw(c, z[0], z[1], z.length > 2).apply(a, box);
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
            if (cut && where.startsWith("long") && t.getId() == R.id.now_desc) cut = false;   // 特別長的天氣描述允許省略
            if (cut || v.getTop() < 0 || v.getBottom() > p.getHeight() + 1 || v.getRight() > p.getWidth() + 1 || t.getLayout().getHeight() > v.getHeight() + 1)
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

    @Test public void settings() throws Exception {
        Store s = new Store(c);
        Weather w = sample(); w.time = System.currentTimeMillis(); s.set("weather", w.toJson()); s.set("tid", "6300700"); s.set("auto", false);
        org.robolectric.android.controller.ActivityController<SettingsActivity> k = Robolectric.buildActivity(SettingsActivity.class).setup();
        Activity a = k.get();
        View root = a.getWindow().getDecorView();
        save(root, "settings", new int[]{0xFFE9EEF6, 0xFFE9EEF6});
        ArrayList<View> f = new ArrayList<>();
        root.findViewsWithText(f, "復古", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        f.get(0).performClick();
        assertEquals("retro", s.style()); assertTrue(f.get(0).isSelected());
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); save(root, "settings_retro", new int[]{0xFFE9EEF6, 0xFFE9EEF6});
        f.clear(); root.findViewsWithText(f, "預覽5×2 精簡", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        f.get(0).performClick(); assertTrue(f.get(0).isSelected());
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); save(root, "settings_compact", new int[]{0xFFE9EEF6, 0xFFE9EEF6});
        ScrollView sv = null; for (ViewGroup g = (ViewGroup) ((ViewGroup) root.findViewById(android.R.id.content)).getChildAt(0); sv == null; ) for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i) instanceof ScrollView) sv = (ScrollView) g.getChildAt(i);
        sv.scrollTo(0, 99999); save(root, "settings2", new int[]{0xFFE9EEF6, 0xFFE9EEF6});
        k.pause().stop().destroy();
    }
}
