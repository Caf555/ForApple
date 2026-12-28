package tw.weatherclock.widget;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

/** 點「更新」時的小卡片。畫面在前景時系統才允許定位，所以更新要經過這裡。 */
public class RefreshActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding((int) (24 * d), (int) (18 * d), (int) (28 * d), (int) (18 * d));
        box.setBackgroundResource(R.drawable.card);
        box.addView(new ProgressBar(this), (int) (32 * d), (int) (32 * d));
        TextView t = new TextView(this);
        t.setText(new Store(this).auto() && Locator.allowed(this) ? "正在定位並更新天氣…" : "正在更新天氣…");
        t.setTextSize(17); t.setTextColor(0xFF1B2436); t.setPadding((int) (16 * d), 0, 0, 0);
        box.addView(t);
        setContentView(box);
        new Thread(() -> {
            Updater.Result r = Updater.run(getApplicationContext(), 8000);
            runOnUiThread(() -> { if (!isDestroyed()) { Toast.makeText(this, message(r), Toast.LENGTH_SHORT).show(); finish(); } });
        }).start();
    }

    static String message(Updater.Result r) {
        switch (r) {
            case OK: return "天氣已更新";
            case NO_PLACE: return "還不知道您在哪裡：請到設定允許定位，或新增地點";
            case OUTSIDE: return "天氣已更新（不在臺灣，使用 Open-Meteo 天氣）";
            default: return "有地點更新失敗，請檢查網路後再試";
        }
    }
}
