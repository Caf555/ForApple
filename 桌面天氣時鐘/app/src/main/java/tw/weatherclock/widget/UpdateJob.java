package tw.weatherclock.widget;

import android.app.job.*;

public class UpdateJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        if (p.getJobId() == Updater.EVENTS) {                        // 行事曆有變動：重畫，並重新開始監看
            new Thread(() -> { Renderer.updateAll(getApplicationContext()); jobFinished(p, false); Updater.schedule(getApplicationContext()); }).start();
            return true;
        }
        new Thread(() -> { Updater.run(getApplicationContext(), 8000); jobFinished(p, false); }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return p.getJobId() == Updater.ONCE; }
}
