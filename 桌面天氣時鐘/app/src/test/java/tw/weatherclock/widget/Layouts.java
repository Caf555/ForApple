package tw.weatherclock.widget;

import static org.junit.Assert.*;
import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** 版面檢查的共用部分。busy：0 平常、1 所有功能同時出現；分成兩個類別，可以平行跑 */
abstract class Layouts extends WidgetBase {
    /** 每種風格、大小都不能有被裁切的字；設定 WC_SHOTS=資料夾 會另外存圖 */
    void run(int busy) throws Exception {
        Weather w = sample();
        long shift = System.currentTimeMillis() - NOW; w.time += shift;
        for (int i = 0; i < w.days.size(); i++) w.days.get(i).date = Cwa.format("yyyy-MM-dd").format(new Date(System.currentTimeMillis() + i * 86400000L));
        List<String> bad = new ArrayList<>();
        events(System.currentTimeMillis());
        w.hours.clear(); for (int i = 0; i < 9; i++) w.hours.add(new Weather.Hour(System.currentTimeMillis() / HOUR * HOUR + i * HOUR, 12 - i, i % 2 == 0 ? "cloud_sun" : "rain"));
        Store s = new Store(c);
        s.weather(w); s.set("tid", w.tid); s.set("bg", "none");
        int[][] sizes = {{345, 260}, {300, 200}, {390, 300}, {345, 340}, {260, 190}, {600, 200}, {345, 130},
                {345, 160, 2}, {345, 140, 2}, {300, 135, 2}, {390, 190, 2}, {345, 220, 2}, {260, 130, 2}, {600, 112, 2}, {345, 165},
                {345, 440, 5}, {300, 380, 5}, {390, 520, 5}, {600, 345, 5}, {345, 80, 1}, {345, 58, 1}, {300, 70, 1}, {390, 100, 1}, {260, 64, 1}, {600, 60, 1}, {345, 118, 1}};
        String[] inks = {"light", "dark"};
        List<Store.Slot> three = List.of(new Store.Slot("p1", "住家", w.tid), new Store.Slot("p2", "上班地點", w.tid), new Store.Slot("p3", "學校", w.tid));
        AlarmManager am = c.getSystemService(AlarmManager.class);
        {
            if (busy == 1) {
                s.places(three);
                w.alerts = List.of(new Weather.Alert("低溫橙色燈號", Long.MAX_VALUE), new Weather.Alert("陸上強風特報", Long.MAX_VALUE));
                w.rain.clear(); w.rain.add(new Weather.Rain(System.currentTimeMillis() + 3 * 3600000L, 60)); s.weather(w);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 30 * 3600000L, null), PendingIntent.getActivity(c, 9, new Intent(), PendingIntent.FLAG_IMMUTABLE));
            } else { w.alerts = List.of(); w.rain.clear(); s.weather(w); }
            String tag = busy == 1 ? "busy_" : "";
            for (int[] z : sizes) for (String st : Store.STYLES) for (String ink : inks) {
                s.set("ink", ink); s.set("style", st);
                shot(tag + st + "_" + ink, z, ink, bad);
            }
            s.set("ink", "light"); s.set("style", "paper");
            for (int[] z : new int[][]{sizes[0], sizes[1], sizes[7], sizes[9], sizes[15], sizes[19], sizes[21]}) for (String size : new String[]{"s", "m", "l", "xl"})
                for (String font : new String[]{"sans", "serif", "hand", "mono"}) for (String wt : new String[]{"light", "bold"}) {
                    s.set("size", size); s.set("font", font); s.set("weight", wt);
                    shot(tag + "font_" + size + "_" + font + "_" + wt, z, "light", bad);
                }
            s.set("size", "m"); s.set("font", "auto"); s.set("weight", "normal");
            for (String ink : inks) { s.set("ink", ink); s.set("calendar", "list"); shot(tag + "list_" + ink, sizes[15], ink, bad); s.set("calendar", "both"); }
        }
        if (busy == 1) { done(bad); return; }
        float q = c.getResources().getDisplayMetrics().density;
        Object[][] previews = {{R.layout.strip_preview, 80}, {R.layout.compact_preview, 160}, {R.layout.full_preview, 260}, {R.layout.big_preview, 440}, {R.layout.world_preview, 240}};
        for (Object[] x : previews) {
            View p = LayoutInflater.from(c).inflate((int) x[0], new FrameLayout(c), false);
            p.measure(View.MeasureSpec.makeMeasureSpec((int) (345 * q), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((int) ((int) x[1] * q), View.MeasureSpec.EXACTLY));
            p.layout(0, 0, p.getMeasuredWidth(), p.getMeasuredHeight());
            check(p, "preview", bad); save(p, "preview" + x[1], new int[]{0, 0});
        }
        s.set("style", "classic"); s.set("ink", "light"); s.set("bg", "soft"); shot("soft", sizes[0], "light", bad);
        s.set("bg", "none"); w.place = "高雄市 那瑪夏區"; w.temp = -10; w.feel = -12; w.hum = 100; w.aqi = 312; w.windDir = "東北東風"; w.wind = 108; w.desc = "多雲時陰短暫陣雨或雷雨";
        for (Weather.Day d : w.days) { d.hi = -10; d.lo = -12; d.pop = "100"; }
        s.weather(w); s.failed(w.tid, true); shot("long", sizes[0], "light", bad); shot("long", sizes[7], "light", bad); shot("long", sizes[9], "light", bad); shot("long", sizes[15], "light", bad); shot("long", sizes[19], "light", bad);
        s.remove("weather_" + w.tid); s.failed(w.tid, false); shot("empty", sizes[0], "light", bad); shot("empty", sizes[7], "light", bad);
        s.places(List.of()); s.remove("tid"); shot("noplace", sizes[0], "light", bad); shot("noplace", sizes[7], "light", bad); shot("noplace", sizes[19], "light", bad);
        done(bad);
    }

    static void done(List<String> bad) {
        System.out.println("裁切：" + bad.size() + " " + bad.subList(0, Math.min(40, bad.size())));
        assertTrue(bad.toString(), bad.isEmpty());
    }
}
