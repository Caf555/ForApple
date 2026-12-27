package tw.weatherclock.widget;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.widget.Toast;

/** 看不見的中繼站：幫桌面工具開啟鬧鐘或中央氣象署 App，開不了就找替代方式。 */
public class OpenActivity extends Activity {
    static final String CLOCK = "clock", WEATHER = "weather", CWA_APP = "org.cwb";
    private static final String[] CLOCKS = {"com.sec.android.app.clockpackage", "com.google.android.deskclock", "com.asus.deskclock",
            "com.android.deskclock", "com.oneplus.deskclock", "com.coloros.alarmclock", "com.sonyericsson.organizer"};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (CLOCK.equals(getIntent().getAction())) clock(); else weather();
        finish();
    }

    private void clock() {
        if (go(new Intent(AlarmClock.ACTION_SHOW_ALARMS))) return;
        for (String p : CLOCKS) if (go(getPackageManager().getLaunchIntentForPackage(p))) return;
        Toast.makeText(this, "找不到鬧鐘 App", Toast.LENGTH_LONG).show();
    }

    private void weather() {
        if (go(getPackageManager().getLaunchIntentForPackage(CWA_APP))) return;
        Toast.makeText(this, "尚未安裝中央氣象署 App，為您開啟下載頁面", Toast.LENGTH_LONG).show();
        if (go(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + CWA_APP)))) return;
        go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + CWA_APP)));
    }

    private boolean go(Intent i) {
        if (i == null) return false;
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (ActivityNotFoundException | SecurityException e) { return false; }
    }
}
