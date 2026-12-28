package tw.weatherclock.widget;

import android.appwidget.AppWidgetManager;
import android.content.*;
import android.os.Build;

/** 5×N 多地點時鐘：每個地點一排，用顏色區分 */
public class WorldWidget extends WeatherWidget {
    /** 最多 5 格，再高有些桌面會放不下。地點數改變時，把「新放上桌面的預設高度」改成同樣的格數。已經在桌面上的，Android 只允許使用者自己拉 */
    static void fit(Context c) {
        if (Build.VERSION.SDK_INT < 28) return;
        Store s = new Store(c);
        int n = Math.min(5, s.slots().size());
        if (s.rows() == n) return;
        try {
            AppWidgetManager.getInstance(c).updateAppWidgetProviderInfo(new ComponentName(c, WorldWidget.class), "tw.weatherclock.widget.ROWS_" + n);
            s.rows(n);
        } catch (RuntimeException e) { android.util.Log.w("WeatherClock", e); }
    }
}
