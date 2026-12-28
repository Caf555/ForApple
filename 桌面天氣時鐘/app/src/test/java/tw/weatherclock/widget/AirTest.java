package tw.weatherclock.widget;

import static org.junit.Assert.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import org.junit.Test;

/** 空氣品質：讀取、換測站、備援、過期，以及每一款工具都要看得到濕度與空氣 */
public class AirTest extends WidgetBase {
    static final String JSON = "[{\"id\":\"1\",\"txt\":\"萬華 30\"},{\"txt\":\"大同 159(二氧化氮)\"},{\"txt\":\"南投（鹿谷） 31\"}]";

    @Test public void load() throws Exception {
        long now = NOW; Geo.Town wan = Geo.byId(c, "6300700"); List<String> asked = new ArrayList<>();
        OpenMeteo.Net net = u -> { asked.add(u); return u.contains("2026122713") ? "<!DOCTYPE html>Oops" : JSON; };      // 這個整點還沒公布
        Weather w = new Weather(); Air.load(c, w, wan, net, null, now);
        assertEquals(30, (int) w.aqi); assertEquals("萬華", w.aqiSite); assertEquals(2, asked.size()); assertTrue(asked.get(1), asked.get(1).endsWith("Taiwan_2026122712.json"));
        assertEquals("大同", Air.site(c, wan, Set.of("大同", "臺東"))); assertNull(Air.site(c, wan, Set.of("臺東")));
        w.tid = "6300700"; w.place = ""; Weather back = Weather.fromJson(w.toJson()); assertEquals(w.aqi, back.aqi); assertEquals(w.aqiTime, back.aqiTime); assertEquals("萬華", back.aqiSite);
        Weather next = new Weather(); Air.load(c, next, wan, u -> { throw new IOException(); }, w, now + 3600000L); assertEquals(30, (int) next.aqi);      // 斷線沿用
        Weather far = new Weather(); far.tid = "om:35.7,139.7"; Air.load(c, far, null, u -> "{\"current\":{\"time\":1798344000,\"us_aqi\":62}}", null, now); assertEquals(62, (int) far.aqi); assertEquals("", far.aqiSite);
        for (int[] x : new int[][]{{0, 0}, {50, 0}, {51, 1}, {100, 1}, {101, 2}, {150, 2}, {151, 3}, {200, 3}, {201, 4}, {300, 4}, {301, 5}, {500, 5}}) assertEquals(x[1], Air.level(x[0]));
        for (Geo.Town t : Geo.towns(c)) { boolean has = false; for (String[] r : Geo.table(c, "air.tsv")) has |= r[0].equals(t.tid); assertTrue(t.label(), has); }
    }

    private String words(int[] z) { StringBuilder b = new StringBuilder(); words(Renderer.draw(c, 1, z[0], z[1], z[2]).apply(c, new FrameLayout(c)), b); return b.toString(); }
    private static void words(View v, StringBuilder b) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView && !(v instanceof TextClock)) b.append(((TextView) v).getText()).append('|');
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) words(((ViewGroup) v).getChildAt(i), b);
    }

    @Test public void shown() throws Exception {
        Store s = new Store(c); Weather w = sample(); w.alerts = List.of(); w.rain.clear();
        long h0 = System.currentTimeMillis() / HOUR * HOUR; w.hours.clear(); for (int i = 0; i < 9; i++) w.hours.add(new Weather.Hour(h0 + i * HOUR, 12, "rain"));
        for (int i = 0; i < w.days.size(); i++) w.days.get(i).date = Cwa.format("yyyy-MM-dd").format(new Date(System.currentTimeMillis() + i * DAY));
        s.weather(w); s.set("tid", w.tid);
        List<String> bad = new ArrayList<>(), miss = new ArrayList<>();
        for (String ink : new String[]{"light", "dark"}) for (int aqi : new int[]{42, 158}) for (String size : new String[]{"m", "xl"})
            for (int[] z : new int[][]{{345, 260, 3}, {411, 301, 3}, {300, 200, 3}, {345, 440, 5}, {345, 160, 2}, {300, 135, 2}, {411, 190, 2}, {345, 80, 1}, {411, 100, 1}, {345, 58, 1}, {345, 80, 10}, {411, 100, 10}}) {
                s.set("ink", ink); s.set("size", size); air(w, aqi); s.weather(w);
                String t = words(z), name = "air" + aqi + "_" + ink + "_" + size;
                if (ink.equals("light")) System.out.println("空氣 " + name + " " + z[0] + "x" + z[1] + " " + t);
                shot(name, z, ink, bad);
                if (size.equals("m") && (!t.contains("空氣") || !t.contains(aqi + "") || !t.contains(w.hum + "%"))) miss.add(z[0] + "x" + z[1] + " " + t);
                if (size.equals("xl") && !t.contains("空氣")) miss.add("特大 " + z[0] + "x" + z[1] + " " + t);
            }
        System.out.println("空氣缺漏 " + miss);
        s.set("size", "m"); s.set("show_air", false); s.set("show_hum", false);
        for (int[] z : new int[][]{{345, 260, 3}, {345, 160, 2}, {345, 80, 1}}) { String t = words(z); assertFalse(t, t.contains("空氣") || t.contains("濕")); }
        s.set("show_air", true); w.aqiTime -= 5 * HOUR; s.weather(w); assertFalse(words(new int[]{345, 260, 3}).contains("空氣"));                 // 太舊不顯示
        assertTrue(bad + " 缺：" + miss, bad.isEmpty() && miss.isEmpty());
    }
}
