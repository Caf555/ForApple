package tw.weatherclock.widget;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.*;
import android.widget.Toast;

/** 看不見的中繼站：幫桌面工具開啟鬧鐘或中央氣象署 App，開不了就找替代方式。 */
public class OpenActivity extends Activity {
    static final String CLOCK = "clock", WEATHER = "weather", ABROAD = "abroad", CALENDAR = "calendar", EVENT = "event", ADD = "add", CWA_APP = "org.cwb";
    private static final String[] CLOCKS = {"com.sec.android.app.clockpackage", "com.google.android.deskclock", "com.asus.deskclock",
            "com.android.deskclock", "com.oneplus.deskclock", "com.coloros.alarmclock", "com.sonyericsson.organizer"};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String a = String.valueOf(getIntent().getAction());
        switch (a) {
            case CLOCK: clock(); break;
            case ABROAD: abroad(getIntent().getStringExtra("name")); break;
            case CALENDAR: case EVENT: case ADD: calendar(a); break;
            default: weather();
        }
        finish();
    }

    private void clock() {
        if (go(new Intent(AlarmClock.ACTION_SHOW_ALARMS))) return;
        for (String p : CLOCKS) if (go(getPackageManager().getLaunchIntentForPackage(p))) return;
        Toast.makeText(this, "找不到鬧鐘 App", Toast.LENGTH_LONG).show();
    }

    /** 國外沒有氣象署 App 可看，改開 Google 的天氣搜尋結果 */
    private void abroad(String name) {
        go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode((name == null ? "" : name + " ") + "天氣"))));
    }

    private void calendar(String a) {
        Intent i = getIntent();
        if (a.equals(ADD) && go(new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))) return;
        if (a.equals(EVENT) && go(new Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, i.getLongExtra("id", 0)))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, i.getLongExtra("begin", 0)).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, i.getLongExtra("end", 0)))) return;
        if (go(new Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(String.valueOf(System.currentTimeMillis())).build()))) return;
        if (go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))) return;
        Toast.makeText(this, "找不到行事曆 App", Toast.LENGTH_LONG).show();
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
