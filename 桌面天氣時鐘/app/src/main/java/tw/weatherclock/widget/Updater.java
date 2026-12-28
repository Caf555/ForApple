package tw.weatherclock.widget;

import android.app.*;
import android.app.job.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.location.Location;
import android.provider.CalendarContract;
import android.util.Log;
import java.io.IOException;
import java.util.*;

/** 定位 → 抓所有地點的資料 → 重畫桌面工具 */
final class Updater {
    enum Result { OK, NO_PLACE, NO_NETWORK, OUTSIDE }
    static final int PERIODIC = 1, ONCE = 2, EVENTS = 3;
    static final long OLD = 40 * 60000L;

    static synchronized Result run(Context c, long locateMs) {
        Store s = new Store(c);
        String here = s.tid();
        boolean outside = false, gps = s.auto() || s.places().isEmpty(), failed = false;
        if (gps) {
            Location l = Locator.find(c, locateMs);
            if (l != null) {
                Geo.Town t = Geo.find(c, l.getLatitude(), l.getLongitude());
                outside = t == null;
                here = t != null ? t.tid : OpenMeteo.id(l.getLatitude(), l.getLongitude());   // 不在臺灣，改用備援天氣
            }
        }
        Set<String> want = new LinkedHashSet<>();
        if (gps && here != null) want.add(here);
        for (Store.Slot p : s.places()) want.add(p.tid);

        // 同縣市的地點共用檔案，不重複下載
        Map<String, String> got = new HashMap<>();
        Cwa.Net net = path -> { String t = got.get(path); if (t == null) got.put(path, t = Cwa.HTTP.get(path)); return t; };
        OpenMeteo.Net air = url -> { String t = got.get(url); if (t == null) got.put(url, t = OpenMeteo.HTTP.get(url)); return t; };
        for (String tid : want) {
            Geo.Town town = Geo.byId(c, tid);
            if (town == null && !OpenMeteo.is(tid)) continue;
            Weather old = s.weather(tid);
            try {
                Weather w = town == null ? OpenMeteo.load(tid, OpenMeteo.HTTP, System.currentTimeMillis()) : taiwan(c, town, net, old);
                if (w.alerts == null && old != null) w.alerts = old.alerts;    // 特報沒抓到就沿用，過期會自動消失
                Air.load(c, w, town, air, old, System.currentTimeMillis());
                s.weather(w);
                s.failed(tid, false);
                if (gps && tid.equals(here)) s.set("tid", here);               // 換了地方，資料到手才切換
            } catch (IOException | RuntimeException e) {
                Log.w("WeatherClock", e);
                failed = true;
                s.failed(tid, true);
                if (gps && tid.equals(here) && s.tid() != null) s.failed(s.tid(), true);
            }
        }
        s.tidy();
        WorldWidget.fit(c);
        Renderer.updateAll(c);
        return failed ? Result.NO_NETWORK : outside ? Result.OUTSIDE : gps && here == null ? Result.NO_PLACE : Result.OK;
    }

    /** 氣象署優先。讀不到，而且手上的資料超過一小時，才改用備援 */
    private static Weather taiwan(Context c, Geo.Town town, Cwa.Net net, Weather old) throws IOException {
        long now = System.currentTimeMillis();
        try { return Cwa.load(c, town, net, now); }
        catch (IOException e) {
            if (old != null && old.source.isEmpty() && now - old.time < 3600000L) throw e;
            Weather w = OpenMeteo.load(OpenMeteo.id(town.lat, town.lon), OpenMeteo.HTTP, now);
            w.tid = town.tid; w.place = town.label(); w.alerts = null;
            return w;
        }
    }

    /** 每 30 分鐘更新一次；資料已經舊了就馬上補一次 */
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        ComponentName me = new ComponentName(c, UpdateJob.class);
        if (js.getPendingJob(PERIODIC) == null)
            js.schedule(new JobInfo.Builder(PERIODIC, me).setPeriodic(30 * 60000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
        AlarmManager am = c.getSystemService(AlarmManager.class);      // 過了午夜就重畫，日期相關的內容才不會停在昨天
        am.set(AlarmManager.RTC, Agenda.midnight(System.currentTimeMillis(), 1) + 5000, PendingIntent.getBroadcast(c, 0,
                new Intent(c, WeatherWidget.class).setAction(WeatherWidget.REDRAW), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        if (Agenda.allowed(c) && js.getPendingJob(EVENTS) == null && AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, CalendarWidget.class)).length > 0)
            js.schedule(new JobInfo.Builder(EVENTS, me).addTriggerContentUri(new JobInfo.TriggerContentUri(CalendarContract.CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                    .setTriggerContentUpdateDelay(2000).setTriggerContentMaxDelay(15000).build());
        Store s = new Store(c);
        for (Store.Slot p : s.slots()) {
            Weather w = s.weather(p.tid);
            if (w != null && System.currentTimeMillis() - w.time <= OLD) continue;
            js.schedule(new JobInfo.Builder(ONCE, me).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(15 * 60000L).build());
            return;
        }
    }
}
