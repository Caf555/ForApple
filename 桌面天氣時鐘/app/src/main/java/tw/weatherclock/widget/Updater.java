package tw.weatherclock.widget;

import android.app.job.*;
import android.content.*;
import android.location.Location;
import android.util.Log;
import java.io.IOException;

/** 定位 → 抓資料 → 重畫桌面工具 */
final class Updater {
    enum Result { OK, NO_PLACE, NO_NETWORK, OUTSIDE }
    static final int PERIODIC = 1, ONCE = 2;

    static synchronized Result run(Context c, long locateMs) {
        Store s = new Store(c);
        boolean outside = false;
        if (s.auto()) {
            Location l = Locator.find(c, locateMs);
            if (l != null) {
                Geo.Town t = Geo.find(c, l.getLatitude(), l.getLongitude());
                if (t != null) s.set("tid", t.tid); else outside = true;
            }
        }
        Geo.Town town = s.tid() == null ? null : Geo.byId(c, s.tid());
        Result r;
        if (town == null) r = outside ? Result.OUTSIDE : Result.NO_PLACE;
        else try {
            s.set("weather", Cwa.load(c, town, Cwa.HTTP, System.currentTimeMillis()).toJson());
            r = outside ? Result.OUTSIDE : Result.OK;
        } catch (IOException | RuntimeException e) { Log.w("WeatherClock", e); r = Result.NO_NETWORK; }
        s.set("failed", r == Result.NO_NETWORK);
        Renderer.updateAll(c);
        return r;
    }

    /** 每 30 分鐘更新一次；資料已經舊了就馬上補一次 */
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        ComponentName me = new ComponentName(c, UpdateJob.class);
        if (js.getPendingJob(PERIODIC) == null)
            js.schedule(new JobInfo.Builder(PERIODIC, me).setPeriodic(30 * 60000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
        Weather w = new Store(c).weather();
        if (w == null || System.currentTimeMillis() - w.time > 40 * 60000L)
            js.schedule(new JobInfo.Builder(ONCE, me).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setOverrideDeadline(15 * 60000L).build());
    }
}
