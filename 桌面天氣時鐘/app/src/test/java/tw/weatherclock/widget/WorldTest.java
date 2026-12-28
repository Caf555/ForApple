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

public class WorldTest extends WidgetBase {
    List<Store.Slot> all;
    Store data() throws Exception {
        Store s = new Store(c); Weather w = sample(); s.weather(w); s.set("tid", w.tid);
        long now = System.currentTimeMillis();
        String zrh = OpenMeteo.builtin(c, "蘇黎世").get(0).tid, oka = OpenMeteo.builtin(c, "沖繩").get(0).tid;
        all = List.of(new Store.Slot("p1", "蘇黎世", zrh, "Europe/Zurich"), new Store.Slot("p2", "沖繩", oka, "Asia/Tokyo"), new Store.Slot("p3", "上班", "6300200"),
                new Store.Slot("p4", "出差客戶那", "om:28.6,77.2", "Asia/Kolkata"), new Store.Slot("p5", "加德滿都", "om:27.7,85.3", "Asia/Kathmandu"));
        for (Store.Slot p : all) { Weather x = p.tid.startsWith("om") ? OpenMeteo.parse(p.tid, openMeteo(now), now) : sample(); x.tid = p.tid; if (p.key.equals("p1")) { x.temp = -12; } air(x, new int[]{42, 88, 137, 168, 245}[p.key.charAt(1) - '1']); s.weather(x); }
        return s;
    }

    /** 多地點時鐘：每個地點一排、各有各的時區；放不下時說明還有幾個 */
    void matrix(String ink) throws Exception {
        Store s = data();
        List<String> bad = new ArrayList<>();
        for (boolean h24 : new boolean[]{false, true}) {
            android.provider.Settings.System.putString(c.getContentResolver(), "time_12_24", h24 ? "24" : "12");
            for (int n : new int[]{0, 1, 3, 5}) for (String font : new String[]{"auto", "hand", "mono"}) for (String size : new String[]{"m", "xl"}) {
                if (h24 && !font.equals("auto")) continue;
                s.places(all.subList(0, n)); s.set("ink", ink); s.set("font", font); s.set("size", size); s.set("weight", font.equals("mono") ? "bold" : "normal");
                for (int width : new int[]{280, 345, 411}) for (int row : new int[]{50, 80, 100})
                    shot("world" + (n + 1) + "_" + ink + "_" + font + "_" + size + (h24 ? "_24" : ""), new int[]{width, row * (n + 1), Renderer.WORLD}, ink, bad);
            }
        }
        android.provider.Settings.System.putString(c.getContentResolver(), "time_12_24", "12");
        assertTrue(bad.toString(), bad.isEmpty());
    }

    @Test public void world() throws Exception {
        List<String> bad = new ArrayList<>(); Store s = data(); long now = System.currentTimeMillis();
        s.places(all); s.set("ink", "light"); s.set("font", "auto"); s.set("size", "m"); s.set("weight", "normal");
        shot("world_short", new int[]{345, 160, Renderer.WORLD}, "light", bad);
        View v = Renderer.draw(c, 1, 345, 160, Renderer.WORLD).apply(c, new FrameLayout(c));
        ViewGroup rows = v.findViewById(R.id.rows);
        assertEquals(3, rows.getChildCount()); assertTrue(((TextView) v.findViewById(R.id.more)).getText().toString().contains("還有 3 個"));
        v = Renderer.draw(c, 1, 345, 480, Renderer.WORLD).apply(c, new FrameLayout(c)); rows = v.findViewById(R.id.rows);
        String[] zone = {"Asia/Taipei", "Europe/Zurich", "Asia/Tokyo", "Asia/Taipei", "Asia/Kolkata", "Asia/Kathmandu"};
        for (int i = 0; i < 6; i++) assertEquals(zone[i], ((TextClock) rows.getChildAt(i).findViewById(R.id.time)).getTimeZone());
        assertEquals("慢 2.5 小時", Renderer.gap(TimeZone.getTimeZone("Asia/Kolkata"), now)); assertEquals("慢2時15分", Renderer.gap(TimeZone.getTimeZone("Asia/Kathmandu"), now));
        Renderer.draw(c, 1, 345, 480, Renderer.WORLD).reapply(c, v); assertEquals(6, rows.getChildCount());    // 重畫不會越疊越多
        for (String t : new String[]{"gps", "p2", "p3", "p5"}) { s.tab(1, t); shot("six_" + t, new int[]{345, 260, 3}, "light", bad); }    // 超過四個地點的標籤
        assertTrue(bad.toString(), bad.isEmpty());
    }

    @Test public void light() throws Exception { matrix("light"); }
}
