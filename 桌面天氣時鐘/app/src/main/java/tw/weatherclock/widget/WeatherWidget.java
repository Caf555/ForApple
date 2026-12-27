package tw.weatherclock.widget;

import android.app.job.JobScheduler;
import android.appwidget.*;
import android.content.Context;
import android.os.Bundle;

public class WeatherWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) Renderer.update(c, m, id);
        Updater.schedule(c);
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { Renderer.update(c, m, id); }
    @Override public void onDisabled(Context c) {
        if (Renderer.ids(c).length > 0) return;   // 另一款還在桌面上，繼續更新
        JobScheduler js = c.getSystemService(JobScheduler.class);
        js.cancel(Updater.PERIODIC); js.cancel(Updater.ONCE);
    }
}
