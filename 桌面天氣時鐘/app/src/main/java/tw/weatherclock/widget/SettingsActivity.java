package tw.weatherclock.widget;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

/** 設定畫面：上方即時預覽，下方選圖示、文字、背景、地點。所有選項點了立刻生效。 */
public class SettingsActivity extends Activity {
    private static final int ASK_LOCATION = 1, ASK_BACKGROUND = 2;
    private static final String[] STYLE_NAME = {"可愛", "專業", "經典", "復古"};
    private Store store;
    private float dp;
    private LinearLayout page, placeArea;
    private FrameLayout preview;
    private TextView status;
    private boolean two;                       // 預覽 5×2
    private final List<Runnable> marks = new ArrayList<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        dp = getResources().getDisplayMetrics().density;
        // 從桌面新增工具時，按「完成」或返回鍵都算設定完成
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        if (id != 0) setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        android.appwidget.AppWidgetProviderInfo info = id == 0 ? null : AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
        two = b != null ? b.getBoolean("two") : info != null && info.provider.getClassName().equals(CompactWidget.class.getName());
        build(id != 0);
        if (store.auto() && !Locator.allowed(this) && b == null) askLocation(); else refresh();
    }

    @Override protected void onResume() { super.onResume(); showPlace(); }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putBoolean("two", two); }

    /** 經過設定畫面新增的工具，系統不會再通知更新，所以離開時自己畫一次並排定更新 */
    @Override protected void onPause() {
        super.onPause();
        Renderer.updateAll(this);
        if (Renderer.ids(this).length > 0) Updater.schedule(this);
    }

    // ---------- 畫面 ----------
    private void build(boolean adding) {
        LinearLayout root = column();
        preview = new FrameLayout(this);
        preview.setPadding(px(6), px(8), px(6), px(6));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, px(272));
        pl.setMargins(px(10), px(8), px(10), px(4));
        root.addView(preview, pl);

        page = column();
        page.setPadding(px(10), 0, px(10), px(16));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        if (!adding) {
            LinearLayout size = card("預覽大小"), pick = new LinearLayout(this);
            String[] names = {"5×3 完整", "5×2 精簡"};
            for (int i = 0; i < 2; i++) {
                boolean small = i == 1;
                TextView t = chip(names[i]);
                t.setContentDescription("預覽" + names[i]);
                t.setOnClickListener(v -> { two = small; redraw(); });
                marks.add(() -> t.setSelected(two == small));
                pick.addView(t, weight(i));
            }
            size.addView(pick);
        }

        LinearLayout c = card("圖示風格");
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < 4; i++) {
            String s = Store.STYLES[i];
            LinearLayout one = column();
            one.setGravity(Gravity.CENTER);
            one.setPadding(0, px(8), 0, px(8));
            ImageView im = new ImageView(this);
            im.setImageResource(Renderer.res(this, "drawable", "ic_" + (s.equals("pro") ? "prodark" : s) + "_sun_cloud"));
            one.addView(im, px(54), px(54));
            TextView name = text(STYLE_NAME[i], 16, true);
            name.setGravity(Gravity.CENTER);
            one.addView(name);
            option(one, STYLE_NAME[i], "style", s, store::style);
            row.addView(one, weight(i));
        }
        c.addView(row);

        choices(card("文字顏色"), "ink", store::ink, new String[]{"白字（深色桌布）", "深字（淺色桌布）"}, new String[]{"light", "dark"});
        choices(card("背景"), "bg", store::bg, new String[]{"全透明", "半透明", "較不透明"}, new String[]{"none", "soft", "strong"});

        placeArea = card("地點");
        status = text("", 15, false);

        if (!adding && Build.VERSION.SDK_INT >= 26 && AppWidgetManager.getInstance(this).isRequestPinAppWidgetSupported()) {
            LinearLayout add = card("放到桌面");
            add.addView(text("按下按鈕後選「新增」。也可以長按桌面空白處 → 小工具 → 天氣時鐘。放好後長按工具可拉動邊框調整大小。", 15, false));
            add.addView(button("放 5×3 完整版到桌面", false, v -> AppWidgetManager.getInstance(this).requestPinAppWidget(new ComponentName(this, WeatherWidget.class), null, null)), top(10));
            add.addView(button("放 5×2 精簡版到桌面", false, v -> AppWidgetManager.getInstance(this).requestPinAppWidget(new ComponentName(this, CompactWidget.class), null, null)), top(8));
        }
        TextView src = text("天氣資料來源：交通部中央氣象署。這是個人製作的工具，並非官方 App。定位只在手機內比對鄉鎮，不會上傳座標。", 13, false);
        src.setTextColor(0xFF5A667A);
        src.setPadding(px(8), px(14), px(8), 0);
        page.addView(src);

        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, px(52));
        bl.setMargins(px(16), px(8), px(16), px(12));
        root.addView(button("完成", true, v -> finish()), bl);
        setContentView(root);
        showPlace(); redraw();
    }

    private void showPlace() {
        if (placeArea == null) return;
        while (placeArea.getChildCount() > 1) placeArea.removeViewAt(1);
        boolean auto = store.auto();
        LinearLayout row = new LinearLayout(this);
        String[] names = {"自動定位", "自選鄉鎮"};
        for (int i = 0; i < 2; i++) {
            boolean a = i == 0;
            TextView t = chip(names[i]);
            t.setSelected(auto == a);
            t.setOnClickListener(v -> {
                store.set("auto", a); showPlace();
                if (a && !Locator.allowed(this)) askLocation(); else if (a) refresh();
            });
            row.addView(t, weight(i));
        }
        placeArea.addView(row);
        placeArea.addView(status, top(10));
        if (!auto) { townPicker(); return; }
        if (!Locator.allowed(this)) {
            status.setText("需要您允許定位，才能知道目前在哪個鄉鎮。若系統不再詢問，請到手機設定開啟權限。");
            placeArea.addView(button("允許定位", false, v -> askLocation()), top(10));
            placeArea.addView(button("到手機設定開啟", false, v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))), top(8));
        } else if (!Locator.switchedOn(this)) {
            status.setText("手機的定位功能目前是關閉的。");
            placeArea.addView(button("開啟定位功能", false, v -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))), top(10));
        } else {
            placeArea.addView(button("重新定位並更新", false, v -> refresh()), top(10));
            if (!Locator.allowedInBackground(this)) {
                placeArea.addView(text("想讓地點自己跟著您移動嗎？請把定位權限改成「一律允許」。不改也可以用，換地方時點一下工具右上角的更新就好。", 15, false), top(12));
                placeArea.addView(button("設定為一律允許（選用）", false, v -> requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, ASK_BACKGROUND)), top(8));
            }
        }
    }

    /** 縣市 → 鄉鎮兩層選單 */
    private void townPicker() {
        List<Geo.Town> all = Geo.towns(this);
        List<String> counties = new ArrayList<>(new LinkedHashSet<>(map(all)));
        Geo.Town now = store.tid() == null ? null : Geo.byId(this, store.tid());
        status.setText("請選擇縣市與鄉鎮市區。");
        Spinner county = spinner("縣市", counties), town = spinner("鄉鎮市區", Collections.emptyList());
        LinearLayout row = new LinearLayout(this);
        row.addView(county, weight(0)); row.addView(town, weight(1));
        placeArea.addView(row, top(8));
        county.setSelection(now == null ? 1 : counties.indexOf(now.county));
        List<Geo.Town> list = new ArrayList<>();
        county.setOnItemSelectedListener(new Picked(i -> {
            list.clear();
            List<String> n = new ArrayList<>();
            int at = 0;
            for (Geo.Town t : all) if (t.county.equals(counties.get(i))) { if (t.tid.equals(store.tid())) at = n.size(); list.add(t); n.add(t.name); }
            town.setAdapter(adapter(n));
            town.setSelection(at);
        }));
        town.setOnItemSelectedListener(new Picked(i -> {
            String tid = list.get(i).tid;
            Weather w = store.weather();
            if (tid.equals(store.tid()) && w != null && tid.equals(w.tid)) return;
            store.set("tid", tid); refresh();
        }));
    }

    private static List<String> map(List<Geo.Town> l) { List<String> r = new ArrayList<>(); for (Geo.Town t : l) r.add(t.county); return r; }

    private void redraw() {
        boolean light = store.ink().equals("light");
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, light ? new int[]{0xFF1E2A4D, 0xFF4C6699} : new int[]{0xFFF4EBDD, 0xFFC9DDEE});
        g.setCornerRadius(px(24));
        preview.setBackground(g);
        preview.removeAllViews();
        int high = two ? 166 : 258;
        preview.getLayoutParams().height = px(high + 14);
        preview.requestLayout();
        float w = getResources().getConfiguration().screenWidthDp - 32;
        View v = Renderer.draw(this, w, high, two).apply(this, preview);
        preview.addView(v, new FrameLayout.LayoutParams(-1, -1));
        for (Runnable r : marks) r.run();
    }

    // ---------- 動作 ----------
    private void refresh() {
        status.setText(store.auto() ? "正在定位並更新天氣…" : "正在更新天氣…");
        new Thread(() -> {
            Updater.Result r = Updater.run(getApplicationContext(), 10000);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                Weather w = store.weather();
                status.setText(r == Updater.Result.OK && w != null ? "目前地點：" + w.place
                        : r == Updater.Result.NO_PLACE && store.auto() && Locator.allowed(this) ? "暫時定位不到，請到窗邊再試，或改用自選鄉鎮。" : RefreshActivity.message(r));
                redraw();
            });
        }).start();
    }

    private void askLocation() { requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}, ASK_LOCATION); }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        showPlace();
        if (code == ASK_LOCATION && Locator.allowed(this)) refresh();
    }

    // ---------- 小零件 ----------
    private interface Get { String get(); }
    private interface At { void at(int i); }
    private static final class Picked implements AdapterView.OnItemSelectedListener {
        final At f; Picked(At f) { this.f = f; }
        @Override public void onItemSelected(AdapterView<?> a, View v, int i, long l) { f.at(i); }
        @Override public void onNothingSelected(AdapterView<?> a) { }
    }

    private void option(View v, String label, String key, String value, Get now) {
        v.setBackgroundResource(R.drawable.choice);
        v.setContentDescription(label);
        v.setOnClickListener(x -> { store.set(key, value); redraw(); Renderer.updateAll(this); });
        marks.add(() -> v.setSelected(now.get().equals(value)));
    }
    private void choices(LinearLayout card, String key, Get now, String[] names, String[] values) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < names.length; i++) { TextView t = chip(names[i]); option(t, names[i], key, values[i], now); row.addView(t, weight(i)); }
        card.addView(row);
    }
    private TextView chip(String s) {
        TextView t = text(s, 15, true);
        t.setGravity(Gravity.CENTER); t.setMinHeight(px(52)); t.setPadding(px(4), px(6), px(4), px(6));
        t.setBackgroundResource(R.drawable.choice);
        return t;
    }
    private LinearLayout card(String title) {
        LinearLayout c = column();
        c.setBackgroundResource(R.drawable.card);
        c.setPadding(px(14), px(12), px(14), px(14));
        TextView t = text(title, 17, true); t.setPadding(px(2), 0, 0, px(8));
        c.addView(t);
        page.addView(c, top(8));
        return c;
    }
    private Button button(String s, boolean main, View.OnClickListener f) {
        Button b = new Button(this);
        b.setText(s); b.setTextSize(17); b.setAllCaps(false); b.setStateListAnimator(null); b.setMinHeight(px(50));
        b.setBackgroundResource(main ? R.drawable.button : R.drawable.button_soft);
        b.setTextColor(main ? 0xFFFFFFFF : 0xFF1E48B0);
        b.setOnClickListener(f);
        return b;
    }
    private Spinner spinner(String label, List<String> l) {
        Spinner s = new Spinner(this); s.setMinimumHeight(px(52)); s.setContentDescription(label); s.setAdapter(adapter(l)); return s;
    }
    private ArrayAdapter<String> adapter(List<String> l) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, l);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return a;
    }
    private TextView text(String s, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(0xFF1B2436); t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout.LayoutParams top(int m) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = px(m); return p; }
    private LinearLayout.LayoutParams weight(int i) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); if (i > 0) p.leftMargin = px(8); return p; }
    private int px(float v) { return Math.round(v * dp); }
}
