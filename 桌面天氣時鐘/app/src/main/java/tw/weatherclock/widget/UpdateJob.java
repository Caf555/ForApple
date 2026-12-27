package tw.weatherclock.widget;

import android.app.job.*;

public class UpdateJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> { Updater.run(getApplicationContext(), 8000); jobFinished(p, false); }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return p.getJobId() == Updater.ONCE; }
}
