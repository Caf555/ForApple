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
    Weather sample() throws IOException { return Cwa.load(c, Geo.byId(c, "6300700"), WidgetTest::fake, NOW); }

    void shot(String name, int[] z, String ink, List<String> bad) throws IOException {
        float dp = c.getResources().getDisplayMetrics().density;
        org.robolectric.android.controller.ActivityController<Activity> k = Robolectric.buildActivity(Activity.class).setup();
        Activity a = k.get();
        FrameLayout box = new FrameLayout(a);
        View v = Renderer.draw(c, 1, z[0], z[1], z.length > 2).apply(a, box);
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
}
