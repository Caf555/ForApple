"""產生桌面工具的版面（5×3 與 5×2 各有白字／深字 × 四種風格字型 = 8 個版面，外加新增工具時的預覽）。
用法：python3 make_layouts.py   （輸出到 app/src/main/res/layout/）
時間與日期用 TextClock，由系統自己走動，不耗電。字級由 Renderer.java 依實際大小調整。"""
import os
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/res/layout')
FONT = dict(cute=('casual', 'casual'), pro=('sans-serif-light', 'sans-serif'), classic=('sans-serif', 'sans-serif'), retro=('serif', 'serif'), paper=('serif', 'serif'))
INK = dict(light=('#FFFFFFFF', '#FFE3E9F2', 'android:shadowColor="#B3000000" android:shadowDx="0" android:shadowDy="1" android:shadowRadius="4"'),
           dark=('#FF1B2436', '#FF38445A', 'android:shadowColor="#99FFFFFF" android:shadowDx="0" android:shadowDy="0" android:shadowRadius="4"'))
DEMO = dict(place='臺北市 萬華區', updated='更新', temp='13°', desc='多雲時陰', feel='體感 9°', hum='濕度 54%', press='氣壓 1028 hPa', wind='東風 14km/h')
DAYS = [('今天', 'cloud_sun', '14° / 9°', '10%'), ('週一', 'sun_cloud', '21° / 10°', '0%'), ('週二', 'cloud_sun', '24° / 14°', '20%'), ('週三', 'sun', '27° / 17°', '0%'), ('週四', 'sun_rain', '25° / 18°', '40%')]

def compact(style, ink, demo=False):
    """5×2：精簡版。上排時間、目前天氣、兩個按鈕；下排明天起四天，圖示與文字並排"""
    return build(style, ink, demo, True)

def build(style, ink, demo=False, small=False):
    c1, c2, sh = INK[ink]; num, txt = FONT[style]
    pre = 'prodark' if style == 'pro' and ink == 'dark' else style
    ui = 'dark' if ink == 'dark' else 'light'
    def tv(i, size, bold=False, soft=False, w='wrap_content', tag='TextView', extra='', text=None, font=None):
        t = f' android:text="{text}"' if text else ''
        return (f'<{tag} android:id="@+id/{i}" android:layout_width="{w}" android:layout_height="wrap_content" android:maxLines="1" android:ellipsize="end" '
                f'android:includeFontPadding="false" android:fontFamily="{font or txt}" android:textStyle="{"bold" if bold else "normal"}" '
                f'android:textColor="{c2 if soft else c1}" android:textSize="{size}dp" {sh} {extra}{t}/>')
    T = lambda k: DEMO[k] if demo else None
    fore = ''
    for i, (d, ic, t, p) in enumerate(DAYS):
        g = 'android:gravity="center"'
        fore += (f'<LinearLayout android:id="@+id/day{i}" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1" android:orientation="vertical" android:gravity="center">'
                 + tv(f'day{i}_name', 14, True, w='match_parent', extra=g, text=d if demo else None)
                 + f'<ImageView android:id="@+id/day{i}_icon" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:layout_marginVertical="2dp" android:scaleType="fitCenter" android:importantForAccessibility="no"' + (f' android:src="@drawable/ic_{pre}_{ic}"' if demo else '') + '/>'
                 + tv(f'day{i}_temp', 14, True, w='match_parent', extra=g, text=t if demo else None)
                 + tv(f'day{i}_pop', 12, soft=True, w='match_parent', extra=g + f' android:layout_marginTop="1dp"', text='雨 '+p if demo else None) + '</LinearLayout>')
    if small:
        days = ''
        for i, (d, ic, t, p) in enumerate(DAYS[1:]):
            days += (f'<LinearLayout android:id="@+id/day{i}" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1" android:orientation="horizontal" android:gravity="center">'
                     f'<ImageView android:id="@+id/day{i}_icon" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="0.38" android:layout_marginVertical="3dp" android:scaleType="fitCenter" android:importantForAccessibility="no"' + (f' android:src="@drawable/ic_{pre}_{ic}"' if demo else '') + '/>'
                     '<LinearLayout android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="0.62" android:layout_marginStart="3dp" android:orientation="vertical">'
                     + tv(f'day{i}_name', 14, True, text=d if demo else None) + tv(f'day{i}_temp', 14, True, text=t.replace(' ', '') if demo else None) + '</LinearLayout></LinearLayout>')
        def key(box, icon, label, text):
            return (f'<LinearLayout android:id="@+id/{box}" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:orientation="vertical" android:gravity="center" android:background="@drawable/touch">'
                    f'<ImageView android:layout_width="20dp" android:layout_height="20dp" android:src="@drawable/ui_{icon}_{ui}" android:importantForAccessibility="no"/>'
                    + tv(label, 12, True, w='match_parent', extra='android:gravity="center"', text=text if demo else None) + '</LinearLayout>')
        return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- 由 tools/make_layouts.py 產生，請改產生器，不要直接改這裡 -->
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" android:id="@android:id/background" android:layout_width="match_parent" android:layout_height="match_parent"
    android:orientation="vertical" android:paddingHorizontal="6dp" android:paddingVertical="4dp" android:theme="@style/Widget{ui.capitalize()}">
  <LinearLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1.9" android:orientation="horizontal" android:baselineAligned="false">
    <LinearLayout android:id="@+id/clock_box" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1.2" android:orientation="vertical" android:gravity="center_vertical" android:paddingHorizontal="6dp" android:background="@drawable/touch">
      <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:baselineAligned="true">
        {tv('date', 13, tag='TextClock', extra='android:format12Hour="M月d日 EEE" android:format24Hour="M月d日 EEE"')}
        {tv('ampm', 13, tag='TextClock', extra='android:layout_marginStart="6dp" android:format12Hour="a" android:format24Hour="&#160;"')}
      </LinearLayout>
      {tv('time', 44, tag='TextClock', w='match_parent', font=num, extra='android:format12Hour="h:mm" android:format24Hour="HH:mm" android:fontFeatureSettings="tnum"')}
    </LinearLayout>
    <LinearLayout android:id="@+id/now_box" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1.45" android:orientation="horizontal" android:gravity="center_vertical" android:paddingHorizontal="4dp" android:background="@drawable/touch">
      <ImageView android:id="@+id/now_icon" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="0.38" android:layout_marginVertical="4dp" android:scaleType="fitCenter" android:importantForAccessibility="no"{f' android:src="@drawable/ic_{pre}_cloud_sun"' if demo else ''}/>
      <LinearLayout android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="0.62" android:orientation="vertical" android:layout_marginStart="6dp">
        <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:baselineAligned="true">
          {tv('now_temp', 28, True, text=DEMO['temp'] if demo else None)}
          {tv('now_feel', 12, extra='android:layout_marginStart="4dp"', text=DEMO['feel'].replace(' ', '') if demo else None)}
        </LinearLayout>
        {tv('now_desc', 15, True, text=DEMO['desc'] if demo else None)}
        {tv('now_range', 13, extra='android:layout_marginTop="2dp"', text='14°/9° 雨10%' if demo else None)}
      </LinearLayout>
    </LinearLayout>
    <LinearLayout android:layout_width="52dp" android:layout_height="match_parent" android:orientation="vertical">
      {key('place_box', 'pin', 'place', '萬華區')}
      {key('refresh_box', 'refresh', 'updated', '13:10')}
    </LinearLayout>
  </LinearLayout>
  <LinearLayout android:id="@+id/forecast" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:orientation="horizontal" android:baselineAligned="false" android:background="@drawable/touch">
    {days}
  </LinearLayout>
</LinearLayout>
'''.replace('><', '>\n<')
    gap = 'android:layout_marginTop="3dp"'
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- 由 tools/make_layouts.py 產生，請改產生器，不要直接改這裡 -->
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" android:id="@android:id/background" android:layout_width="match_parent" android:layout_height="match_parent"
    android:orientation="vertical" android:paddingHorizontal="6dp" android:paddingTop="2dp" android:paddingBottom="8dp" android:theme="@style/Widget{ui.capitalize()}">
  <LinearLayout android:id="@+id/header" android:layout_width="match_parent" android:layout_height="40dp" android:orientation="horizontal" android:gravity="center_vertical">
    <LinearLayout android:id="@+id/place_box" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1" android:gravity="center_vertical" android:paddingHorizontal="6dp" android:background="@drawable/touch">
      <ImageView android:layout_width="18dp" android:layout_height="18dp" android:src="@drawable/ui_pin_{ui}" android:importantForAccessibility="no"/>
      {tv('place', 16, True, extra='android:layout_marginStart="4dp"', text=T('place'))}
    </LinearLayout>
    <LinearLayout android:id="@+id/refresh_box" android:layout_width="wrap_content" android:layout_height="match_parent" android:minWidth="48dp" android:gravity="center" android:paddingHorizontal="8dp" android:background="@drawable/touch">
      {tv('updated', 13, soft=True, extra='android:layout_marginEnd="6dp"', text=T('updated'))}
      <ImageView android:layout_width="20dp" android:layout_height="20dp" android:src="@drawable/ui_refresh_{ui}" android:importantForAccessibility="no"/>
    </LinearLayout>
  </LinearLayout>
  <LinearLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1.25" android:orientation="horizontal" android:baselineAligned="false">
    <LinearLayout android:id="@+id/clock_box" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1.4" android:orientation="vertical" android:gravity="center_vertical" android:paddingHorizontal="6dp" android:background="@drawable/touch">
      <LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:baselineAligned="true">
        {tv('date', 14, tag='TextClock', extra='android:format12Hour="M月d日 EEE" android:format24Hour="M月d日 EEE"')}
        {tv('ampm', 14, tag='TextClock', extra='android:layout_marginStart="6dp" android:format12Hour="a" android:format24Hour="&#160;"')}
      </LinearLayout>
      {tv('time', 46, tag='TextClock', w='match_parent', font=num, extra='android:format12Hour="h:mm" android:format24Hour="HH:mm" android:fontFeatureSettings="tnum"')}
    </LinearLayout>
    <LinearLayout android:id="@+id/now_box" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="2" android:orientation="horizontal" android:gravity="center_vertical" android:paddingHorizontal="4dp" android:background="@drawable/touch">
      <LinearLayout android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="0.7" android:orientation="vertical" android:gravity="center">
        <ImageView android:id="@+id/now_icon" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:scaleType="fitCenter" android:importantForAccessibility="no"{f' android:src="@drawable/ic_{pre}_cloud_sun"' if demo else ''}/>
        {tv('now_temp', 28, True, w='match_parent', extra='android:gravity="center"', text=T('temp'))}
      </LinearLayout>
      <LinearLayout android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:orientation="vertical" android:layout_marginStart="8dp">
        {tv('now_desc', 17, True, text=T('desc'))}
        {tv('now_feel', 13, extra=gap, text=T('feel'))}
        {tv('now_hum', 13, extra=gap, text=T('hum'))}
        {tv('now_press', 13, extra=gap, text=T('press'))}
        {tv('now_wind', 13, extra=gap, text=T('wind'))}
      </LinearLayout>
    </LinearLayout>
  </LinearLayout>
  <LinearLayout android:id="@+id/forecast" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:layout_marginTop="4dp" android:orientation="horizontal" android:baselineAligned="false" android:background="@drawable/touch">
    {fore}
  </LinearLayout>
</LinearLayout>
'''.replace('><', '>\n<')

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for ink in INK:
        for st in FONT: open(f'{OUT}/compact_{ink}_{st}.xml', 'w').write(compact(st, ink))
        for st in FONT: open(f'{OUT}/widget_{ink}_{st}.xml', 'w').write(build(st, ink))
    for name, f in (('widget', build), ('compact', compact)):
        open(f'{OUT}/{name}_preview.xml', 'w').write(f('pro', 'light', True).replace('android:paddingHorizontal="6dp"', 'android:background="@drawable/bg_preview" android:paddingHorizontal="6dp"', 1))
