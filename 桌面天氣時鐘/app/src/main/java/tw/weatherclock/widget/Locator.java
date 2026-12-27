package tw.weatherclock.widget;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import java.util.List;
import java.util.concurrent.*;

/** 用手機內建的定位服務取得位置（不需要 Google 服務）。不可在主執行緒呼叫。 */
final class Locator {
    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean allowedInBackground(Context c) {
        return allowed(c) && (Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED);
    }

    static boolean switchedOn(Context c) {
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null) return false;
        return Build.VERSION.SDK_INT >= 28 ? lm.isLocationEnabled()
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) || lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    static Location find(Context c, long waitMs) {
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null || !allowed(c)) return null;
        Location last = null;
        List<String> providers = lm.getProviders(true);
        for (String p : providers) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (last == null || l.getTime() > last.getTime())) last = l;
            } catch (SecurityException ignored) { }
        }
        if (last != null && age(last) < 10 * 60000L) return last;

        HandlerThread t = new HandlerThread("locate");
        t.start();
        BlockingQueue<Location> q = new LinkedBlockingQueue<>();
        LocationListener got = new LocationListener() {
            @Override public void onLocationChanged(Location l) { q.offer(l); }
            @Override public void onStatusChanged(String p, int s, Bundle b) { }   // 舊版 Android 一定要有這三個
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
        };
        try {
            for (String p : providers) {
                if (p.equals(LocationManager.PASSIVE_PROVIDER)) continue;
                try { lm.requestLocationUpdates(p, 0, 0, got, t.getLooper()); } catch (SecurityException | IllegalArgumentException ignored) { }
            }
            Location now = q.poll(waitMs, TimeUnit.MILLISECONDS);
            if (now != null) return now;
        } catch (InterruptedException ignored) {
        } finally { lm.removeUpdates(got); t.quit(); }
        return last != null && age(last) < 24 * 3600000L ? last : null;
    }

    private static long age(Location l) { return (SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1000000L; }
}
