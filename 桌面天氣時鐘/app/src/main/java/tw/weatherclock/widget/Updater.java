package tw.weatherclock.widget;

import android.app.job.*;
import android.content.*;
import android.location.Location;
import android.util.Log;
import java.io.IOException;
import java.util.*;

/** 定位 → 抓所有地點的資料 → 重畫桌面工具 */
final class Updater {
    enum Result { OK, NO_PLACE, NO_NETWORK, OUTSIDE }
    static final int PERIODIC = 1, ONCE = 2;
    static final long OLD = 40 * 60000L;

    static synchronized Result run(Context c, long locateMs) {
        Store s = new Store(c);
        String here = s.tid();
        boolean outside = false, gps = s.auto() || s.places().isEmpty(), failed = false;
        if (gps) {
            Location l = Locator.find(c, locateMs);
            if (l != null) {
                Geo.Town t = Geo.find(c, l.getLatitude(), l.getLongitude());
                if (t != null) here = t.tid; else outside = true;
            }
        }
        Set<String> want = new LinkedHashSet<>();
        if (gps && here != null) want.add(here);
        for (Store.Slot p : s.places()) want.add(p.tid);

        // 同縣市的地點共用檔案，不重複下載
        Map<String, String> got = new HashMap<>();
        Cwa.Net net = path -> { String t = got.get(path); if (t == null) got.put(path, t = Cwa.HTTP.get(path)); return t; };
        for (String tid : want) {
            Geo.Town town = Geo.byId(c, tid);
            if (town == null) continue;
            try {
                Weather w = Cwa.load(c, town, net, System.currentTimeMillis()), old = s.weather(tid);
                if (w.alerts == null && old != null) w.alerts = old.alerts;    // 特報沒抓到就沿用，過期會自動消失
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
        Renderer.updateAll(c);
        return failed ? Result.NO_NETWORK : outside ? Result.OUTSIDE : gps && here == null ? Result.NO_PLACE : Result.OK;
    }

    /** 每 30 分鐘更新一次；資料已經舊了就馬上補一次 */
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        ComponentName me = new ComponentName(c, UpdateJob.class);
        if (js.getPendingJob(PERIODIC) == null)
            js.schedule(new JobInfo.Builder(PERIODIC, me).setPeriodic(30 * 60000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
        Store s = new Store(c);
        for (Store.Slot p : s.slots()) {
            if (p.tid == null && Store.abroad()) continue;
            Weather w = s.weather(p.tid);
            if (w != null && System.currentTimeMillis() - w.time <= OLD) continue;
            js.schedule(new JobInfo.Builder(ONCE, me).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(15 * 60000L).build());
            return;
        }
    }
}
