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

/** 用真實的氣象署頁面（2026-12-27 13 時，存在 test/resources/cwa）檢查解析、定位、版面與連結。 */
public class WidgetTest extends WidgetBase {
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
        assertEquals("今天", Renderer.name(d.date, NOW, Cwa.TAIPEI)); assertEquals("週六", Renderer.name(last.date, NOW, Cwa.TAIPEI));
        assertEquals(List.of("低溫橙色燈號"), w.activeAlerts(NOW + 4 * 3600000L));
        assertEquals(List.of(), w.activeAlerts(NOW + 24 * 3600000L));      // 特報到 28 日 12 時為止
        assertTrue(w.rain.size() > 10);
        assertEquals(NOW / HOUR * HOUR + HOUR, w.after(NOW, 1).start); assertEquals(NOW / HOUR * HOUR + 2 * HOUR, w.after(NOW, 2).start);   // 13:17 → 14 時、15 時
        assertEquals("overcast", w.after(NOW, 1).icon); assertEquals("", w.source);
        assertEquals("2026-12-28", Renderer.coming(w, NOW + 86400000L, Cwa.TAIPEI).get(0).date);
    }

    @Test public void brokenPage() {
        try { Cwa.load(c, Geo.byId(c, "6300700"), p -> "<html>維護中</html>", NOW); fail(); } catch (IOException expected) { }
    }

    @Test public void icons() {
        String[][] t = {{"晴", "sun"}, {"晴時多雲", "sun_cloud"}, {"多雲時晴", "cloud_sun"}, {"多雲時陰", "cloud_sun"}, {"陰時多雲", "overcast"}, {"陰短暫雨", "rain"},
                {"多雲午後短暫雷陣雨", "thunder"}, {"晴午後短暫陣雨", "sun_rain"}, {"多雲有霧", "fog"}, {"陰有雨或雪", "snow"}};
        for (String[] x : t) assertEquals(x[0], x[1], Weather.iconFor(x[0], false));
        for (String s : new String[]{"cute", "pro", "prodark", "classic", "paper"}) for (boolean night : new boolean[]{true, false}) for (String[] x : t)
            assertNotEquals(0, Renderer.res(c, "drawable", "ic_" + s + "_" + Weather.iconFor(x[0], night)));
    }

    @Test public void locate() {
        Object[][] t = {{25.0478, 121.5170, "臺北市 中正區"}, {25.0375, 121.4997, "臺北市 萬華區"}, {25.0340, 121.5645, "臺北市 信義區"}, {23.4700, 120.9573, null}, {22.6273, 120.3014, null},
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
        s.weather(w); s.set("tid", "6300700"); s.set("style", "paper");
        s.places(List.of(new Store.Slot("p1", "住家", "6300700"))); s.set("auto", false);
        android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(c);
        int id = Shadows.shadowOf(m).createWidget(CompactWidget.class, R.layout.compact_light_pro_normal);
        android.appwidget.AppWidgetProviderInfo info = new android.appwidget.AppWidgetProviderInfo();
        info.provider = new ComponentName(c, CompactWidget.class);
        Shadows.shadowOf(m).addBoundWidget(id, info);
        c.getSystemService(android.app.job.JobScheduler.class).cancelAll();
        org.robolectric.android.controller.ActivityController<SettingsActivity> k = Robolectric.buildActivity(SettingsActivity.class,
                new Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup(); opened.add(k);
        k.pause();
        assertEquals(Activity.RESULT_OK, Shadows.shadowOf(k.get()).getResultCode());
        assertNotNull(c.getSystemService(android.app.job.JobScheduler.class).getPendingJob(Updater.PERIODIC));
        View v = Shadows.shadowOf(m).getViewFor(id);
        assertEquals("住家\n" + Geo.byId(c, "6300700").name, ((TextView) v.findViewById(R.id.place)).getText().toString());
        assertTrue(v.findViewById(R.id.clock_box).hasOnClickListeners() && v.findViewById(R.id.now_box).hasOnClickListeners()
                && v.findViewById(R.id.forecast).hasOnClickListeners() && v.findViewById(R.id.refresh_box).hasOnClickListeners());
        k.stop().destroy();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    /** 從 1.1 升級：復古變剪紙，自選鄉鎮變成預存地點，天氣留著 */
    @Test public void upgrade() throws Exception {
        c.getSharedPreferences("weatherclock", 0).edit().putString("style", "retro").putBoolean("auto", false).putString("tid", "6300700").putString("weather", sample().toJson()).commit();
        Store s = new Store(c);
        assertEquals("paper", s.style());
        assertEquals(1, s.slots().size()); assertEquals("萬華區", s.slots().get(0).name); assertFalse(s.slots().get(0).gps());
        assertNotNull(s.weather("6300700"));
        assertEquals(1, new Store(c).places().size());
    }

    @Test public void almanac() throws Exception {
        java.text.SimpleDateFormat f = Cwa.format("yyyy-MM-dd HH:mm");
        for (String line : read("almanac.tsv").split("\n")) {
            String[] x = line.split("\t", -1);
            for (String h : new String[]{" 00:05", " 23:55"}) {
                long t = f.parse(x[0] + h).getTime();
                assertEquals(x[0], x[1], Almanac.lunar(t)); assertEquals(x[0], x[2], Almanac.term(t));
            }
        }
    }

    @Test public void umbrella() {
        Weather w = new Weather();
        long h = 3600000L;
        w.rain.add(new Weather.Rain(NOW - h, 30)); w.rain.add(new Weather.Rain(NOW + 2 * h, 60)); w.rain.add(new Weather.Rain(NOW + 5 * h, 90));
        assertEquals(60, w.umbrella(NOW).pop);
        assertEquals(90, w.umbrella(NOW + 6 * h).pop);              // 已經在下雨的時段
        assertNull(w.umbrella(NOW + 9 * h));                         // 都過了
        assertNull(w.umbrella(NOW - 12 * h));                        // 還太早
    }

    /** 標籤切換：內容換地點，時間換成該地點的時區 */
    @Test public void tabs() throws Exception {
        Store s = new Store(c);
        Weather w = sample(); s.weather(w); w.tid = "6300300"; w.temp = 5; s.weather(w);
        s.set("tid", "6300700"); s.places(List.of(new Store.Slot("p1", "上班", "6300300")));
        View v = Renderer.draw(c, 7, 345, 260, 3).apply(c, new FrameLayout(c));
        assertEquals("12°", ((TextView) v.findViewById(R.id.now_temp)).getText().toString());
        for (int i = 0; i < 4; i++) assertEquals(i < 2, v.findViewById(Renderer.TAB[i]).getVisibility() == View.VISIBLE);
        android.appwidget.AppWidgetProviderInfo info = new android.appwidget.AppWidgetProviderInfo();
        info.provider = new ComponentName(c, WeatherWidget.class); info.initialLayout = R.layout.full_light_pro_normal;
        Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(c)).addBoundWidget(7, info);
        new WeatherWidget().onReceive(c, WeatherWidget.tab(c, 7, "p1"));
        assertEquals(1, s.tab(7)); assertEquals(0, s.tab(8));        // 每個工具各自記住
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        v = Renderer.draw(c, 7, 345, 260, 3).apply(c, new FrameLayout(c));
        assertEquals("5°", ((TextView) v.findViewById(R.id.now_temp)).getText().toString());
        assertEquals("Asia/Taipei", ((TextClock) v.findViewById(R.id.time)).getTimeZone());
        s.tab(7, Store.GPS);
        for (boolean two : new boolean[]{false, true}) {
            v = Renderer.draw(c, 7, 345, two ? 160 : 260, two ? 2 : 3).apply(c, new FrameLayout(c));
            for (int id : new int[]{R.id.time, R.id.date}) assertEquals("America/New_York", ((TextClock) v.findViewById(id)).getTimeZone());
            assertNotEquals("12°", ((TextView) v.findViewById(R.id.now_temp)).getText().toString());      // 人在國外，不能再顯示臺灣的天氣
        }
        List<String> bad = new ArrayList<>();
        s.tab(1, Store.GPS); for (int[] z : new int[][]{{345, 260}, {345, 160, 2}, {345, 80, 1}, {345, 440, 5}}) shot("abroad", z, "light", bad);
        assertTrue(bad.toString(), bad.isEmpty());
        TimeZone.setDefault(Cwa.TAIPEI);
        v = Renderer.draw(c, 7, 345, 260, 3).apply(c, new FrameLayout(c));
        assertEquals("12°", ((TextView) v.findViewById(R.id.now_temp)).getText().toString());   // 回國後恢復
    }

    /** 備援天氣：格式、當地日期、存檔 */
    @Test public void openMeteoData() throws Exception {
        Weather w = Weather.fromJson(OpenMeteo.parse("om:35.7,139.7", openMeteo(NOW), NOW).toJson());
        assertEquals("om", w.source); assertEquals(10, (int) w.temp); assertEquals(6, (int) w.feel); assertEquals(1018, (int) w.press); assertEquals(13, (int) w.wind);
        assertEquals("北風", w.windDir); assertEquals("晴時多雲", w.desc); assertEquals("sun_cloud", w.icon);
        assertEquals(7, w.days.size()); assertEquals("2026-12-27", w.days.get(0).date); assertEquals(12, (int) w.days.get(0).hi); assertEquals(-1, (int) w.days.get(0).lo); assertEquals("", w.days.get(2).pop);
        assertEquals("今天", Renderer.name("2026-12-27", NOW, TimeZone.getTimeZone("Asia/Tokyo")));
        assertNotNull(w.after(NOW, 1)); assertNotNull(w.after(NOW, 2));
        for (int code : new int[]{0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99})
            for (boolean night : new boolean[]{true, false}) assertNotEquals(0, Renderer.res(c, "drawable", "ic_paper_" + Weather.iconFor(OpenMeteo.desc(code), night)));
        for (String broken : new String[]{"", "{}", "{\"error\":true}"}) try { OpenMeteo.parse("om:1,1", broken, NOW); fail(); } catch (IOException expected) { }
        assertEquals("om:-33.9,151.2", OpenMeteo.id(-33.8688, 151.2093));
    }

    /** 內建城市：臺灣慣用譯名找得到、時區手機都認得、沒有臺灣的地點 */
    @Test public void cities() throws Exception {
        List<OpenMeteo.City> all = OpenMeteo.builtin(c, "");
        assertTrue(all.size() > 150);
        for (OpenMeteo.City x : all) assertEquals(x.zone, TimeZone.getTimeZone(x.zone).getID());
        assertEquals("Australia/Sydney", OpenMeteo.builtin(c, "雪梨").get(0).zone); assertEquals("America/New_York", OpenMeteo.builtin(c, "紐約").get(0).zone);
        assertTrue(OpenMeteo.builtin(c, "日本").size() > 10); assertTrue(OpenMeteo.builtin(c, "不存在").isEmpty());
        String json = "{\"results\":[{\"name\":\"Taipei\",\"country_code\":\"TW\",\"timezone\":\"Asia/Taipei\",\"latitude\":25,\"longitude\":121},{\"name\":\"Kyiv\",\"country_code\":\"UA\",\"timezone\":\"Europe/Kyiv\",\"latitude\":50.45,\"longitude\":30.52}]}";
        List<OpenMeteo.City> l = OpenMeteo.search("x", u -> json);
        assertEquals(1, l.size()); assertEquals("Europe/Kiev", l.get(0).zone); assertEquals("om:50.5,30.5", l.get(0).tid);
    }

    /** 國外標籤：當地時間、備援天氣、點了開 Google */
    @Test public void foreignTab() throws Exception {
        long now = System.currentTimeMillis();
        Store s = new Store(c); Weather t = sample(); s.weather(t); s.set("tid", "6300700");
        s.places(List.of(new Store.Slot("p1", "東京", "om:35.7,139.7", "Asia/Tokyo")));
        assertEquals("Asia/Tokyo", s.places().get(0).zone);
        s.weather(OpenMeteo.parse("om:35.7,139.7", openMeteo(now), now)); s.tidy();
        assertNotNull(s.weather("om:35.7,139.7"));
        s.tab(1, "p1"); events(now);
        List<String> bad = new ArrayList<>();
        for (int[] z : new int[][]{{345, 260, 3}, {345, 160, 2}, {345, 80, 1}, {345, 440, 5}}) {
            shot("tokyo", z, "light", bad);
            View v = Renderer.draw(c, 1, z[0], z[1], z[2]).apply(c, new FrameLayout(c));
            assertEquals("Asia/Tokyo", ((TextClock) v.findViewById(R.id.time)).getTimeZone());
            assertEquals("10°", ((TextView) v.findViewById(R.id.now_temp)).getText().toString());
        }
        assertTrue(bad.toString(), bad.isEmpty());
        Robolectric.buildActivity(OpenActivity.class, new Intent(OpenActivity.ABROAD).putExtra("name", "東京")).create();
        assertTrue(Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity().getDataString().startsWith("https://www.google.com/search?q="));
    }

    /** 設定畫面沒關的話，延後的重畫會跑進下一個測試 */
    private final List<org.robolectric.android.controller.ActivityController<SettingsActivity>> opened = new ArrayList<>();
    @org.junit.After public void close() { for (org.robolectric.android.controller.ActivityController<SettingsActivity> k : opened) if (!k.get().isDestroyed()) k.destroy(); }

    private String place(int[] z, int... ids) {
        View v = Renderer.draw(c, 1, z[0], z[1], z[2]).apply(c, new FrameLayout(c));
        StringBuilder b = new StringBuilder();
        for (int id : ids) if (v.findViewById(id).getVisibility() == View.VISIBLE) b.append(((TextView) v.findViewById(id)).getText()).append('|');
        return b.toString();
    }

    /** 選了自訂標籤，畫面上只能出現那個地點的地區，不能留著定位的地區 */
    @Test public void areas() throws Exception {
        Store s = new Store(c); Weather w = sample(); s.weather(w); s.set("tid", w.tid);
        long now = System.currentTimeMillis();
        w = sample(); w.tid = "6300200"; s.weather(w);
        s.weather(OpenMeteo.parse("om:35.7,139.7", openMeteo(now), now));
        List<Store.Slot> all = List.of(new Store.Slot("p1", "上班", "6300200"), new Store.Slot("p2", "出差", "om:35.7,139.7", "Asia/Tokyo"), new Store.Slot("p3", "上班地點", "6300200"));
        String home = Geo.byId(c, "6300700").name, work = Geo.byId(c, "6300200").name;
        List<String> bad = new ArrayList<>(), wrong = new ArrayList<>();
        for (boolean auto : new boolean[]{true, false}) for (String size : new String[]{"m", "xl"}) {     // 沒設標籤：一定顯示定位的地區
            s.places(List.of()); s.set("auto", auto); s.set("size", size);
            for (int[] z : new int[][]{{411, 301, 3}, {345, 260, 3}, {300, 200, 3}, {345, 440, 5}, {345, 160, 2}, {300, 135, 2}, {345, 80, 1}, {345, 58, 1}}) {
                String t = place(z, R.id.place);
                System.out.println("地區 none_" + auto + "_" + size + " " + z[0] + "x" + z[1] + " " + t);
                if (!t.contains(home)) wrong.add("none" + z[0] + "x" + z[1] + " " + t);
                shot("area0_" + size, z, "light", bad);
            }
        }
        s.set("auto", true);
        for (int n : new int[]{1, 3}) for (String font : new String[]{"auto", "hand"}) for (String size : new String[]{"m", "xl"}) for (String tab : new String[]{"gps", "p1", "p2", "p3"}) {
            if (n == 1 && (tab.equals("p2") || tab.equals("p3"))) continue;
            s.places(all.subList(0, n)); s.tab(1, tab); s.set("font", font); s.set("size", size);
            String want = tab.equals("gps") ? home : tab.equals("p2") ? "東京" : work;
            for (int[] z : new int[][]{{411, 301, 3}, {345, 260, 3}, {300, 200, 3}, {345, 440, 5}, {345, 160, 2}, {300, 135, 2}, {345, 80, 1}, {345, 58, 1}}) {
                String t = z[2] == 1 || z[2] == 2 ? place(z, R.id.place) : place(z, Renderer.TAB), name = "area" + n + "_" + tab + "_" + font + "_" + size;
                System.out.println("地區 " + name + " " + z[0] + "x" + z[1] + " " + t.replace("\n", "/"));
                for (String x : new String[]{home, work, "東京"}) if (t.contains(x) != x.equals(want)) wrong.add(name + z[0] + "x" + z[1] + " " + t);
                shot(name, z, "light", bad);
            }
        }
        assertTrue(wrong + " " + bad, wrong.isEmpty() && bad.isEmpty());
    }

    /** 名實不符的地點會修正；每個工具各選各的；換城市時名稱跟著換 */
    @Test public void separate() throws Exception {
        String zrh = OpenMeteo.builtin(c, "蘇黎世").get(0).tid, oka = OpenMeteo.builtin(c, "沖繩").get(0).tid;
        c.getSharedPreferences("weatherclock", 0).edit().putInt("version", 2).putBoolean("auto", true).putString("tid", "6300700").putString("places",
                "[{\"key\":\"a\",\"name\":\"沖繩\",\"tid\":\"" + zrh + "\",\"zone\":\"Europe/Zurich\"},{\"key\":\"b\",\"name\":\"出差\",\"tid\":\"" + zrh + "\",\"zone\":\"Europe/Zurich\"},{\"key\":\"c\",\"name\":\"沖繩\",\"tid\":\"" + oka + "\",\"zone\":\"Asia/Tokyo\"}]").commit();
        Store s = new Store(c);
        assertEquals("蘇黎世", s.places().get(0).name); assertEquals("出差", s.places().get(1).name); assertEquals("沖繩", s.places().get(2).name);
        long now = System.currentTimeMillis(); s.weather(OpenMeteo.parse(zrh, openMeteo(now), now)); s.weather(OpenMeteo.parse(oka, openMeteo(now), now));
        s.places(s.places().subList(2, 3)); s.tab(7, "c"); s.tab(8, "c");
        org.robolectric.android.controller.ActivityController<SettingsActivity> k = Robolectric.buildActivity(SettingsActivity.class, new Intent().setData(android.net.Uri.parse("wc://settings/8"))).setup(); opened.add(k);
        View root = k.get().getWindow().getDecorView(); idle();
        find(root, "＋ 新增地點").performClick(); idle();                            // 在 8 號工具新增蘇黎世
        AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog(); View dv = d.getWindow().getDecorView();
        find(dv, "國外城市").performClick(); ((EditText) find(dv, "搜尋國外城市")).setText("蘇黎世"); idle();
        d.getButton(DialogInterface.BUTTON_POSITIVE).performClick(); idle();
        assertEquals("蘇黎世", s.places().get(1).name);
        assertEquals("Asia/Tokyo", s.slots().get(s.tab(7)).zone()); assertEquals("Europe/Zurich", s.slots().get(s.tab(8)).zone());
        save(root, "settings_pick", new int[]{0xFFE9EEF6, 0xFFE9EEF6});
        find(root, "這個工具顯示目前位置").performClick(); idle();
        assertEquals(0, s.tab(8)); assertEquals("沖繩", s.slots().get(s.tab(7)).name);
        find(root, "修改沖繩").performClick(); idle();                               // 沖繩改成東京，名稱跟著換
        d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog(); dv = d.getWindow().getDecorView(); save(dv, "settings_edit", new int[]{0xFFE9EEF6, 0xFFE9EEF6});
        ((EditText) find(dv, "搜尋國外城市")).setText("東京"); idle(); d.getButton(DialogInterface.BUTTON_POSITIVE).performClick(); idle();
        assertEquals("東京", s.places().get(0).name);
    }

    /** 上網搜尋來的城市，只改名稱時不能換成清單第一個城市 */
    @Test public void keepCity() throws Exception {
        Store s = new Store(c); s.places(List.of(new Store.Slot("d", "亞丁", "om:12.3,45.6", "Asia/Aden")));
        org.robolectric.android.controller.ActivityController<SettingsActivity> k = Robolectric.buildActivity(SettingsActivity.class).setup(); opened.add(k);
        View root = k.get().getWindow().getDecorView(); idle();
        find(root, "預覽5×N").performClick(); idle(); save(root, "settings_world", new int[]{0xFFE9EEF6, 0xFFE9EEF6});
        find(root, "修改亞丁").performClick(); idle();
        AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        ((EditText) find(d.getWindow().getDecorView(), "地點名稱")).setText("客戶"); d.getButton(DialogInterface.BUTTON_POSITIVE).performClick(); idle();
        assertEquals("om:12.3,45.6", s.places().get(0).tid); assertEquals("Asia/Aden", s.places().get(0).zone); assertEquals("客戶", s.places().get(0).name);
    }

    private String extras(int[] z) {
        View v = Renderer.draw(c, 1, z[0], z[1], z[2]).apply(c, new FrameLayout(c));
        StringBuilder b = new StringBuilder();
        for (int id : new int[]{R.id.lunar, R.id.alarm}) if (v.findViewById(id).getVisibility() == View.VISIBLE) b.append(((TextView) v.findViewById(id)).getText()).append('|');
        return b.toString();
    }

    /** 農曆與下一個鬧鐘：時間放到特大、切到國外標籤時都要看得到 */
    @Test public void extras() throws Exception {
        Store s = new Store(c); Weather w = sample(); s.weather(w); s.set("tid", w.tid);
        long now = System.currentTimeMillis();
        s.places(List.of(new Store.Slot("p1", "東京", "om:35.7,139.7", "Asia/Tokyo")));
        s.weather(OpenMeteo.parse("om:35.7,139.7", openMeteo(now), now)); s.tidy();
        c.getSystemService(android.app.AlarmManager.class).setAlarmClock(new android.app.AlarmManager.AlarmClockInfo(Agenda.midnight(now, 3) - 120000L, null), android.app.PendingIntent.getActivity(c, 9, new Intent(), android.app.PendingIntent.FLAG_IMMUTABLE));   // 下午11:58，最長的寫法
        List<String> bad = new ArrayList<>(), miss = new ArrayList<>();
        for (String tab : new String[]{"gps", "p1"}) for (String font : new String[]{"auto", "hand"}) for (String key : new String[]{"size", "time"}) for (String v : new String[]{"m", "l", "xl"}) {
            s.tab(1, tab); s.set("font", font); s.set(key, v);
            for (int[] z : new int[][]{{345, 260, 3}, {390, 300, 3}, {411, 301, 3}, {345, 440, 5}}) {
                String t = extras(z), name = "extra_" + tab + "_" + font + "_" + key + "_" + v;
                System.out.println("附加 " + name + " " + z[0] + "x" + z[1] + " " + t);
                if (!t.contains("月") || !t.contains("鬧鐘") || tab.equals("p1") != t.contains("臺灣")) miss.add(name + z[0] + "x" + z[1] + " " + t);
                shot(name, z, "light", bad);
            }
            s.set(key, key.equals("size") ? "m" : "auto");
        }
        assertTrue(miss + " " + bad, miss.isEmpty() && bad.isEmpty());
    }

    /** 時間的字級一定要跟著設定變大，四種版面都要 */
    @Test public void clockSize() throws Exception {
        Store s = new Store(c); Weather w = sample(); s.weather(w); s.set("tid", w.tid);
        List<String> bad = new ArrayList<>();
        for (int[] z : new int[][]{{345, 260, 3}, {345, 160, 2}, {345, 90, 1}, {345, 440, 5}, {390, 300, 3}, {300, 200, 3}}) for (String key : new String[]{"size", "time"}) {
            float last = 0; StringBuilder b = new StringBuilder();
            for (String v : new String[]{"s", "m", "l", "xl"}) {
                if (key.equals("time") && v.equals("s")) continue;
                s.set(key, v);
                float px = ((TextView) Renderer.draw(c, 1, z[0], z[1], z[2]).apply(c, new FrameLayout(c)).findViewById(R.id.time)).getTextSize() / c.getResources().getDisplayMetrics().density;
                b.append(Math.round(px)).append(' ');
                assertTrue(Arrays.toString(z) + key + b, px > last * (z[1] == 200 && !v.equals("l") ? .99f : 1.08f)); last = px;   // 特別矮的工具，放大到極限就停
                shot("clock_" + key + "_" + v, z, "light", bad);
            }
            System.out.println("時間字級 " + Arrays.toString(z) + key + " " + b);
            s.set(key, key.equals("size") ? "m" : "auto");
        }
        assertTrue(bad.toString(), bad.isEmpty());
    }

    @Test public void agenda() throws Exception {
        assertTrue(Agenda.query(c, NOW, NOW + 30 * DAY).isEmpty());            // 還沒允許
        events(NOW);
        List<Agenda.Event> l = Agenda.query(c, NOW, NOW + 30 * DAY);
        StringBuilder b = new StringBuilder();
        for (Agenda.Event e : l) b.append(Agenda.when(e, NOW, true)).append(' ').append(e.title).append('|');
        assertEquals("進行中・到 13:47 英文課|今天 15:17 專案進度會議與下季規劃討論|明天 09:00 看牙醫|週二 全天 媽媽生日|週五 全天 花蓮旅行|1/8 14:00 （無標題）|", b.toString());
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));         // 全天行程不能因為時區跑到前一天
        long ny = NOW; events(ny);
        for (Agenda.Event e : Agenda.query(c, ny, ny + 30 * DAY)) if (e.title.equals("媽媽生日")) assertEquals(Agenda.midnight(ny, 2), e.begin);
        TimeZone.setDefault(Cwa.TAIPEI);
        assertEquals(5, Agenda.weeks(NOW)); assertEquals(6, Agenda.weeks(1785600000000L)); // 2026 年 8 月要 6 週
        Bitmap m = Agenda.month(180, 170, 2.6f, 15, true, Typeface.DEFAULT_BOLD, NOW, l);
        ImageView i = new ImageView(c); i.setImageBitmap(m); i.layout(0, 0, m.getWidth(), m.getHeight()); save(i, "month_preview", new int[]{0, 0});
        ShadowApplication app = Shadows.shadowOf(RuntimeEnvironment.getApplication());
        Robolectric.buildActivity(OpenActivity.class, new Intent(OpenActivity.EVENT).putExtra("id", 2L)).create();
        assertEquals("content://com.android.calendar/events/2", app.getNextStartedActivity().getDataString());
        Robolectric.buildActivity(OpenActivity.class, new Intent(OpenActivity.ADD)).create();
        assertEquals(Intent.ACTION_INSERT, app.getNextStartedActivity().getAction());
    }

    static View find(View root, String label) {
        ArrayList<View> f = new ArrayList<>();
        root.findViewsWithText(f, label, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        if (f.isEmpty()) root.findViewsWithText(f, label, View.FIND_VIEWS_WITH_TEXT);
        assertFalse(label, f.isEmpty());
        return f.get(0);
    }
    static void idle() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }

    @Test public void settings() throws Exception {
        Store s = new Store(c); int[] bg = {0xFFE9EEF6, 0xFFE9EEF6};
        Weather w = sample(); w.time = System.currentTimeMillis(); s.weather(w); s.set("auto", false);
        s.places(List.of(new Store.Slot("p1", "住家", "6300700")));
        org.robolectric.android.controller.ActivityController<SettingsActivity> k = Robolectric.buildActivity(SettingsActivity.class).setup(); opened.add(k);
        Activity a = k.get();
        View root = a.getWindow().getDecorView();
        View paper = find(root, "剪紙"); paper.performClick();
        assertEquals("paper", s.style()); assertTrue(paper.isSelected());
        View big = find(root, "特大"); big.performClick(); assertEquals("xl", s.size()); assertTrue(big.isSelected());
        find(root, "明體").performClick(); assertEquals("serif", s.font());
        find(root, "粗").performClick();
        find(root, "農曆與節氣").performClick(); assertFalse(s.show("lunar"));
        idle(); save(root, "settings", bg);
        find(root, "預覽5×5").performClick(); idle(); save(root, "settings_big", bg);
        find(root, "預覽5×2").performClick();
        ScrollView sv = null; for (ViewGroup g = (ViewGroup) ((ViewGroup) root.findViewById(android.R.id.content)).getChildAt(0); sv == null; ) for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i) instanceof ScrollView) sv = (ScrollView) g.getChildAt(i);
        idle(); sv.scrollTo(0, (int) (420 * a.getResources().getDisplayMetrics().density)); save(root, "settings_mid", bg);
        // 新增地點 → 修改 → 刪除
        find(root, "＋ 新增地點").performClick(); idle();
        AlertDialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        View dv = d.getWindow().getDecorView(); save(dv, "settings_dialog", bg);
        assertEquals("上班", ((EditText) find(dv, "地點名稱")).getText().toString());
        d.getButton(DialogInterface.BUTTON_POSITIVE).performClick(); idle();
        assertEquals(2, s.places().size()); assertEquals("上班", s.places().get(1).name); assertEquals(8 - 1, s.places().get(1).tid.length());
        find(root, "修改上班").performClick(); idle();
        d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        ((EditText) find(d.getWindow().getDecorView(), "地點名稱")).setText("公司");
        d.getButton(DialogInterface.BUTTON_POSITIVE).performClick(); idle();
        assertEquals("公司", s.places().get(1).name);
        for (String n : new String[]{"公司", "住家"}) {
            find(root, "修改" + n).performClick(); idle();
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_NEUTRAL).performClick(); idle();
        }
        find(root, "＋ 新增地點").performClick(); idle();                // 國外城市
        d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog(); dv = d.getWindow().getDecorView();
        find(dv, "國外城市").performClick(); ((EditText) find(dv, "搜尋國外城市")).setText("雪梨"); idle(); save(dv, "settings_abroad", bg);
        d.getButton(DialogInterface.BUTTON_POSITIVE).performClick(); idle();
        assertEquals("om:-33.9,151.2", s.places().get(0).tid); assertEquals("Australia/Sydney", s.places().get(0).zone); assertEquals("雪梨", s.places().get(0).name);
        find(root, "修改雪梨").performClick(); idle();
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_NEUTRAL).performClick(); idle();
        assertEquals(0, s.places().size()); assertTrue(s.auto());    // 全刪掉就回到目前位置
        idle(); sv.scrollTo(0, 99999); save(root, "settings2", bg);
        k.pause().stop().destroy();
    }
}
