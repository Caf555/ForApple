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

public class LiveTest extends WidgetBase {
    /** 連到真正的氣象署網站，每個縣市抽一個鄉鎮；設定 WC_LIVE=1 才會執行 */
    @Test public void live() throws Exception {
        Assume.assumeNotNull(System.getenv("WC_LIVE"));
        Map<String, String> got = new HashMap<>(); OpenMeteo.Net air = u -> { if (!got.containsKey(u)) got.put(u, OpenMeteo.HTTP.get(u)); return got.get(u); };
        Weather tokyo = new Weather(); Air.model(tokyo, "om:35.7,139.7", OpenMeteo.HTTP); System.out.println("東京空氣 " + tokyo.aqi); assertNotNull(tokyo.aqi); assertTrue(System.currentTimeMillis() - tokyo.aqiTime < Air.KEEP);
        Set<String> seen = new HashSet<>();
        for (Geo.Town t : Geo.towns(c)) {
            if (!seen.add(t.cid)) continue;
            Weather w = Cwa.load(c, t, Cwa.HTTP, System.currentTimeMillis());
            Air.load(c, w, t, air, null, System.currentTimeMillis()); assertNotNull(t.label(), w.aqi); assertFalse(t.label(), w.aqiSite.isEmpty()); System.out.println(t.label() + " 空氣 " + w.aqi + " " + w.aqiSite);
            assertNotNull("逐時", w.after(System.currentTimeMillis(), 1)); assertNotNull("逐時", w.after(System.currentTimeMillis(), 2));
            assertNotNull("特報", w.alerts); assertTrue("降雨機率", w.rain.size() > 10);
            System.out.println(w.place + " " + w.activeAlerts(System.currentTimeMillis()) + " " + w.temp + "° 體感" + w.feel + " 濕" + w.hum + " " + w.press + "hPa " + w.windDir + w.wind + " " + w.desc + "/" + w.icon + " " + w.days.size() + "天");
            assertTrue(w.place, w.days.size() >= 6 && w.hum != null && w.feel != null && w.wind != null && !w.icon.isEmpty());
        }
        assertEquals(22, seen.size());
    }
}
