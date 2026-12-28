package tw.weatherclock.widget;

import android.app.AlarmManager;
import android.app.job.JobScheduler;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;

public class WeatherWidget extends AppWidgetProvider {
    static final String TAB = "tw.weatherclock.widget.TAB", REDRAW = "tw.weatherclock.widget.REDRAW";

    /** 切換地點標籤。網址帶著工具編號與地點，各標籤的動作才不會互相覆蓋 */
    static Intent tab(Context c, int widget, String key) {
        return new Intent(c, WeatherWidget.class).setAction(TAB).setData(Uri.parse("wc://tab/" + widget + "/" + key));
    }

    @Override public void onReceive(Context c, Intent i) {
        if (TAB.equals(i.getAction()) && i.getData() != null && i.getData().getPathSegments().size() == 2) {
            try {
                int id = Integer.parseInt(i.getData().getPathSegments().get(0));
                new Store(c).tab(id, i.getData().getPathSegments().get(1));
                Renderer.update(c, AppWidgetManager.getInstance(c), id);
                Updater.schedule(c);
            } catch (NumberFormatException ignored) { }
        } else if (REDRAW.equals(i.getAction()) || Intent.ACTION_PROVIDER_CHANGED.equals(i.getAction()) || Intent.ACTION_TIMEZONE_CHANGED.equals(i.getAction())) {
            if (Renderer.ids(c).length == 0) return;
            Renderer.updateAll(c);
            Updater.schedule(c);
        } else if (AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED.equals(i.getAction()) || Intent.ACTION_TIME_CHANGED.equals(i.getAction())) {
            Renderer.updateAll(c);
        } else super.onReceive(c, i);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        WorldWidget.fit(c);
        for (int id : ids) Renderer.update(c, m, id);
        Updater.schedule(c);
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { Renderer.update(c, m, id); }
    @Override public void onDeleted(Context c, int[] ids) { Store s = new Store(c); for (int id : ids) s.remove("tab_" + id); }
    @Override public void onDisabled(Context c) {
        if (Renderer.ids(c).length > 0) return;   // 另一款還在桌面上，繼續更新
        JobScheduler js = c.getSystemService(JobScheduler.class);
        js.cancel(Updater.PERIODIC); js.cancel(Updater.ONCE); js.cancel(Updater.EVENTS);
    }
}
