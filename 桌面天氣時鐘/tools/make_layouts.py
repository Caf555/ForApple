"""產生桌面工具的版面。
用法：python3 make_layouts.py   （輸出到 app/src/main/res/layout/）
檔名：strip（5×1）、compact（5×2）、full（5×3）、big（5×5）＋ light 白字／dark 深字 ＋ 字型 ＋ 粗細，共 120 個，外加四個預覽。
多地點時鐘：world_light／world_dark 是外框，row_* 是其中一排（顏色 × 字型 × 粗細，30 個）。
時間區的寬度要跟著字體大小變，但桌面工具不能在執行時改比重，所以時間區與右側疊成兩層，由 Renderer.java 設定兩層的留白來分配寬度。
桌面工具執行時不能換字型，所以每種組合各做一個版面。字級、要不要顯示，由 Renderer.java 決定。
時間與日期用 TextClock，由系統自己走動，不耗電。"""
import glob, os
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/res/layout')
# (時間, 內文, 標題)，每個是（字型家族, 是否粗體）。Renderer.java 的 Ruler 有相同的表，要一起改
def fonts(f, w):
    fam = dict(pro='sans-serif', sans='sans-serif', serif='serif', hand='casual', mono='monospace')[f]
    thin = 'sans-serif-light' if fam == 'sans-serif' else fam
    if w == 'light': return ('sans-serif-thin' if f == 'pro' else thin, 0), (thin, 0), (fam, 0)
    if w == 'bold': return (fam, 1), (fam, 1), (fam, 1)
    return (thin if f == 'pro' else fam, 0), (fam, 0), (fam, 1)
INK = dict(light=('#FFFFFFFF', '#FFE3E9F2', 'android:shadowColor="#B3000000" android:shadowDx="0" android:shadowDy="1" android:shadowRadius="4"'),
           dark=('#FF1B2436', '#FF38445A', 'android:shadowColor="#99FFFFFF" android:shadowDx="0" android:shadowDy="0" android:shadowRadius="4"'))
DAYS = [('今天', 'cloud_sun', '14° / 9°', '10%'), ('週一', 'sun_cloud', '21° / 10°', '0%'), ('週二', 'cloud_sun', '24° / 14°', '20%'), ('週三', 'sun', '27° / 17°', '0%'), ('週四', 'sun_rain', '25° / 18°', '40%')]
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
DECOR = 'android:importantForAccessibility="no"'

def el(tag, w, h, attrs='', *kids):
    """一個元件。寬高用數字代表 dp，0 代表依比重分配"""
    f = lambda v: {'fill': 'match_parent', 'wrap': 'wrap_content'}.get(v, f'{v}dp')
    head = f'<{tag} android:layout_width="{f(w)}" android:layout_height="{f(h)}" {attrs}'
    return head + ('>\n' + '\n'.join(k for k in kids if k) + f'\n</{tag}>' if kids else '/>')
def box(w, h, attrs, *kids, down=False): return el('LinearLayout', w, h, f'android:orientation="{"vertical" if down else "horizontal"}" ' + attrs, *kids)
wt = lambda v: f'android:layout_weight="{v}"'
ID = lambda i: f'android:id="@+id/{i}"'
TWO = 'android:maxLines="2" android:lineSpacingMultiplier="0.8"'   # 自訂地點寫成兩行：名稱、行政區
TOUCH = 'android:background="@drawable/touch"'

def layers(clock, *rest):
    """上層是右側內容、下層是時間區；留白只是預設值，實際寬度由 Renderer.java 設定"""
    return el('FrameLayout', 'fill', 'fill', '', el('FrameLayout', 'fill', 'fill', f'{ID("clock_area")} android:paddingEnd="194dp"', clock),
              box('fill', 'fill', f'{ID("now_area")} android:paddingStart="140dp" android:baselineAligned="false"', *rest))

def halves(weight, main, rest, upper, *lower):
    """上半是時間與目前天氣，下半是提示條與預報；同樣用留白分配高度"""
    return el('FrameLayout', 'fill', 0, wt(weight), el('FrameLayout', 'fill', 'fill', f'{ID("main_area")} android:paddingBottom="{rest}dp"', upper),
              box('fill', 'fill', f'{ID("lower_area")} android:paddingTop="{main}dp"', *lower, down=True))

def build(kind, ink, font, weight, demo=False):
    c1, c2, sh = INK[ink]; num, txt, head = fonts(font, weight); say = lambda s: s if demo else None
    small, big = kind == 'compact', kind == 'big'
    def tv(i, size, f=txt, soft=False, w='wrap', tag='TextView', extra='', text=None):
        return el(tag, w, 'wrap', f'{ID(i)} android:maxLines="1" android:ellipsize="end" android:includeFontPadding="false" android:fontFamily="{f[0]}" '
                  f'android:textStyle="{"bold" if f[1] else "normal"}" android:textColor="{c2 if soft else c1}" android:textSize="{size}dp" {sh} {extra}' + (f' android:text="{text}"' if text else ''))
    def pic(i, w, h, extra='', src=None): return el('ImageView', w, h, f'{ID(i)} {DECOR} android:scaleType="fitCenter" {extra}' + (f' android:src="@drawable/{src}"' if src else ''))
    clock = lambda i, size, fmt12, fmt24, **k: tv(i, size, tag='TextClock', extra=f'android:format12Hour="{fmt12}" android:format24Hour="{fmt24}" ' + k.pop('extra', ''), **k)
    center = 'android:gravity="center"'
    # ----- 提示條：天氣特報、帶傘提醒；沒有內容時整條不佔位置 -----
    def pill(i, bg, color): return el('TextView', 'wrap', 'wrap', f'{ID(i)} android:background="@drawable/{bg}" android:textColor="{color}" android:textSize="13dp" android:textStyle="bold" android:maxLines="1" '
                                      'android:ellipsize="end" android:includeFontPadding="false" android:paddingHorizontal="9dp" android:paddingVertical="3dp" android:layout_marginEnd="6dp" android:visibility="gone"')
    notice = box('fill', 28, f'{ID("notice")} android:gravity="center_vertical" android:paddingHorizontal="4dp" android:visibility="gone"',
                 pill('notice_alert', 'pill_alert', '#FF3A2500'), pill('notice_rain', 'pill_rain', '#FF0B345E'))
    clockbox = lambda *more: box('fill', 'fill', f'{ID("clock_box")} android:gravity="center_vertical" android:paddingHorizontal="6dp" {TOUCH}',
        box('fill', 'wrap', 'android:baselineAligned="true"', clock('date', 14, 'M月d日 EEE', 'M月d日 EEE'), clock('ampm', 14, 'a', '&#160;', extra='android:layout_marginStart="6dp"')),
        clock('time', 46, 'h:mm', 'HH:mm', f=num, w='fill', extra='android:fontFeatureSettings="tnum"'), *more, down=True)
    if kind == 'row':
        pad = lambda i, *k: el('FrameLayout', 'fill', 'fill', ID(i), *k)       # 三層疊在一起，左右留白由 Renderer.row() 設定
        t = demo or ('萬華區', '目前位置', '13°', '多雲', 'cloud_sun', 0, '')
        demo = bool(demo)
        inner = lambda a, *k: pad(a, *k) if not demo else el('FrameLayout', 'fill', 'fill', f'{ID(a)} android:paddingStart="{dict(place_area=14, clock_area=112, now_area=246)[a]}dp" android:paddingEnd="{dict(place_area=210, clock_area=84, now_area=0)[a]}dp"', *k)
        tz = f' android:timeZone="{t[6]}"' if t[6] else ''
        return el('FrameLayout', 'fill', 0, f'{"" if demo else NS} {ID("row")} {wt(1)} android:layout_marginVertical="2dp" android:background="@drawable/row_{ink}_{t[5]}"',
            inner('place_area', box('fill', 'fill', f'{ID("place_box")} android:gravity="center_vertical" {TOUCH}', tv('place', 18, head, w='fill', text=say(t[0])), tv('sub', 13, w='fill', text=say(t[1])), tv('sub2', 13, w='fill', extra='' if demo else 'android:visibility="gone"'), down=True)),
            inner('clock_area', box('fill', 'fill', f'{ID("clock_box")} android:gravity="center_vertical" {TOUCH}', clock('time', 38, 'h:mm', 'HH:mm', f=num, w='fill', extra='android:fontFeatureSettings="tnum"' + tz), clock('date', 13, 'a M/d EEE', 'M/d EEE', w='fill', extra=tz), down=True)),
            inner('now_area', box('fill', 'fill', f'{ID("now_box")} android:gravity="center_vertical" android:paddingEnd="4dp" {TOUCH}',
                pic('now_icon', 0, 'fill', wt(.42)+' android:layout_marginVertical="2dp"', f'ic_pro_{t[4]}' if demo else None),
                box(0, 'wrap', wt(.58)+' android:layout_marginStart="3dp"', tv('now_temp', 20 if demo else 22, head, w='fill', text=say(t[2])), tv('now_desc', 10 if demo else 12, w='fill', text=say(t[3])), tv('now_hum', 10 if demo else 12, w='fill', text=say('濕61%')), tv('now_air', 10 if demo else 12, w='fill', text=say('@string/demo_air')), down=True)))) + '\n'
    if kind == 'world':
        rows = [build('row', ink, font, weight, x) for x in (('臺北萬華區', '目前位置', '13°', '多雲', 'cloud_sun', 0, 'Asia/Taipei'), ('東京', '快 1 小時', '9°', '晴', 'sun', 1, 'Asia/Tokyo'), ('蘇黎世', '慢 7 小時', '6°', '陰', 'overcast', 2, 'Europe/Zurich'))] if demo else []
        body = [box('fill', 0, f'{ID("rows")} {wt(1)}', *rows, down=True),
                tv('more', 13, head, w='fill', extra=f'{center} android:paddingVertical="3dp" android:visibility="gone"')]
        pad = 'android:paddingVertical="1dp"'
    elif kind == 'strip':
        def hour(i, h, ic, t): return box(0, 'fill', f'{ID(f"hour{i}")} {wt(34)} {center} {TOUCH}', tv(f'hour{i}_name', 13, w='fill', extra=center, text=say(h)),
                                          pic(f'hour{i}_icon', 'fill', 0, wt(1)+' android:layout_marginVertical="1dp"', f'ic_pro_{ic}' if demo else None), tv(f'hour{i}_temp', 14, head, w='fill', extra=center, text=say(t)), down=True)
        body = [layers(box('fill', 'fill', f'{ID("clock_box")} android:gravity="center_vertical" android:paddingHorizontal="4dp" {TOUCH}', clock('time', 46, 'h:mm', 'HH:mm', f=num, w='fill', extra='android:fontFeatureSettings="tnum"')),
                    box(0, 'fill', f'{ID("place_box")} {wt(70)} android:gravity="center_vertical" android:paddingHorizontal="3dp" {TOUCH}',
                        tv('place', 14, head, w='fill', text=say('萬華區')).replace('android:maxLines="1"', TWO), clock('date', 13, 'M/d EEE', 'M/d EEE', w='fill', extra='android:layout_marginTop="1dp"'), clock('ampm', 13, 'a', '&#160;', w='fill'), down=True),
                    box(0, 'fill', f'{ID("now_box")} {wt(88)} android:gravity="center_vertical" android:paddingHorizontal="2dp" {TOUCH}',
                        pic('now_icon', 0, 'fill', wt(.42)+' android:layout_marginVertical="2dp"', 'ic_pro_cloud_sun' if demo else None),
                        box(0, 'wrap', wt(.58)+' android:layout_marginStart="3dp"', tv('now_temp', 20 if demo else 24, head, w='fill', text=say('13°')), tv('now_desc', 10 if demo else 12, w='fill', text=say('多雲')), tv('now_hum', 10 if demo else 12, w='fill', text=say('濕61%')), tv('now_air', 10 if demo else 12, w='fill', text=say('@string/demo_air')), down=True)),
                    hour(1, '14時', 'cloud_sun', '14°'), None if demo else hour(2, '15時', 'sun_cloud', '13°'))]
        pad = 'android:paddingVertical="3dp"'
    elif small:
        def key(b, ic, i, label): return box('fill', 0, f'{ID(b)} {wt(1)} {center} {TOUCH}', pic(i+'_icon', 20, 20, src=f'ui_{ic}_{ink}'), tv(i, 12, head, w='fill', extra=center, text=say(label)).replace('android:maxLines="1"', TWO if i == 'place' else 'android:maxLines="1"'), down=True)
        days = [box(0, 'fill', f'{ID(f"day{i}")} {wt(1)} {center}',
                    pic(f'day{i}_icon', 0, 'fill', wt(.4)+' android:layout_marginVertical="1dp"', f'ic_pro_{ic}' if demo else None),
                    box(0, 'wrap', wt(.6)+' android:layout_marginStart="3dp" android:layout_marginEnd="3dp"', tv(f'day{i}_name', 13 if demo else 14, head, text=say(d)), tv(f'day{i}_temp', 12 if demo else 14, head, text=say(t.replace(' ', ''))), down=True))
                for i, (d, ic, t, p) in enumerate(DAYS[1:])]
        body = [halves(1, 99, 53, layers(clockbox(),
                    box(0, 'fill', f'{ID("now_box")} {wt(1)} android:gravity="center_vertical" android:paddingHorizontal="4dp" {TOUCH}',
                        pic('now_icon', 0, 'fill', wt(.4)+' android:layout_marginVertical="2dp"', 'ic_pro_cloud_sun' if demo else None),
                        box(0, 'wrap', wt(.6)+' android:layout_marginStart="6dp"',
                            box('fill', 'wrap', 'android:baselineAligned="true"', tv('now_temp', 28, head, text=say('13°')), tv('now_feel', 12, extra='android:layout_marginStart="4dp"', text=None)),
                            tv('now_desc', 15, head, text=say('多雲時陰')), tv('now_range', 12 if demo else 13, extra='android:layout_marginTop="2dp"', text=say('14°/9° 雨10%')), tv('now_hum', 10 if demo else 12, text=say('@string/demo_wet')), tv('now_air', 12), down=True)),
                    box(52, 'fill', '', key('place_box', 'pin', 'place', '萬華區'), key('refresh_box', 'refresh', 'updated', '13:10'), down=True)),
                notice, box('fill', 0, f'{ID("forecast")} {wt(1)} android:baselineAligned="false" {TOUCH}', *days))]
        pad = 'android:paddingVertical="4dp"'
    else:
        gap = 'android:layout_marginTop="3dp"'
        tabs = [el('TextView', 0, 'fill', f'{ID(f"tab{i}")} {wt(1)} {center} {TWO} android:ellipsize="end" android:includeFontPadding="false" android:fontFamily="{head[0]}" android:textStyle="bold" '
                   f'android:textColor="{c1}" android:textSize="14dp" android:layout_marginVertical="3dp" android:layout_marginEnd="4dp" {sh} android:background="@drawable/tab_off"') for i in range(4)]
        top = box('fill', 40, f'{ID("header")} android:gravity="center_vertical"',
                  box(0, 'fill', f'{ID("place_box")} {wt(1)} android:gravity="center_vertical" android:paddingHorizontal="6dp" {TOUCH}',
                      pic('place_icon', 18, 18, src=f'ui_pin_{ink}'), tv('place', 16, head, extra='android:layout_marginStart="4dp"', text=say('臺北市 萬華區'))),
                  box(0, 'fill', f'{ID("tabs")} {wt(1)} android:visibility="gone"', *tabs),
                  box('wrap', 'fill', f'{ID("refresh_box")} {center} android:minWidth="44dp" android:paddingHorizontal="6dp" {TOUCH}',
                      tv('updated', 13, soft=True, extra='android:layout_marginEnd="5dp"', text=say('13:10')), pic('refresh_icon', 20, 20, src=f'ui_refresh_{ink}')),
                  box(40, 'fill', f'{ID("gear_box")} {center} {TOUCH}', pic('gear_icon', 20, 20, src=f'ui_gear_{ink}')))
        days = [box(0, 'fill', f'{ID(f"day{i}")} {wt(1)} {center}', tv(f'day{i}_name', 14, head, w='fill', extra=center, text=say(d)),
                    pic(f'day{i}_icon', 'fill', 0, wt(1)+' android:layout_marginVertical="2dp"', f'ic_pro_{ic}' if demo else None),
                    tv(f'day{i}_temp', 14, head, w='fill', extra=center, text=say(t)), tv(f'day{i}_pop', 12, soft=True, w='fill', extra=center+' android:layout_marginTop="1dp"', text=say('雨 '+p)), down=True)
                for i, (d, ic, t, p) in enumerate(DAYS)]
        body = [top, halves(2.25, 116 if big else 114, 92 if big else 96, layers(
                    clockbox(tv('lunar', 13, w='fill', text=say('農曆十一月十九')), tv('alarm', 13, w='fill', extra='android:layout_marginTop="1dp"', text=say('鬧鐘 07:30'))),
                    box(0, 'fill', f'{ID("now_box")} {wt(1)} android:gravity="center_vertical" android:paddingHorizontal="4dp" {TOUCH}',
                        box(0, 'fill', f'{wt(.8)} {center}', pic('now_icon', 'fill', 0, wt(1)+' android:layout_marginVertical="3dp"', 'ic_pro_cloud_sun' if demo else None), tv('now_temp', 28, head, w='fill', extra=center, text=say('13°')), down=True),
                        box(0, 'wrap', wt(1)+' android:layout_marginStart="6dp"', tv('now_desc', 17, head, text=say('多雲時陰')), tv('now_feel', 13, extra=gap, text=say('體感 9° 濕54%')), tv('now_hum', 13, extra=gap, text=say('@string/demo_air_word')),
                            tv('now_press', 13, extra=gap, text=say('氣壓 1028 hPa')), tv('now_wind', 13, extra=gap, text=say('東風 14km/h')), down=True))),
                notice, box('fill', 0, f'{ID("forecast")} {wt(1)} android:layout_marginTop="4dp" android:baselineAligned="false" {TOUCH}', *days))]
        pad = 'android:paddingTop="2dp" android:paddingBottom="8dp"'
        if big:
            def event(i):
                t = [('今天 14:00', '專案會議'), ('明天 09:30', '看牙醫'), ('週三 全天', '家人生日')]
                return box('fill', 'wrap', f'{ID(f"ev{i}")} android:gravity="center_vertical" android:paddingVertical="2dp" android:visibility="{"visible" if demo and i < 3 else "gone"}" {TOUCH}',
                           pic(f'ev{i}_bar', 4, 'fill', 'android:background="#FF5E93F5"'), tv(f'ev{i}_text', 14, w='fill', extra='android:layout_marginStart="6dp"', text=say('\\n'.join(t[i % 3]))).replace('android:maxLines="1"', 'android:maxLines="2"'))
            month = pic('month', 'fill', 'fill', src='month_preview' if demo else None)
            body.append(box('fill', 0, f'{ID("calendar")} {wt(1.9)} android:layout_marginTop="6dp" android:baselineAligned="false"',
                            box(0, 'fill', f'{ID("month_box")} {wt(1.15)} {TOUCH}', month),
                            box(0, 'fill', f'{wt(1)} android:layout_marginStart="8dp"',
                                box('fill', 34, 'android:gravity="center_vertical"', box(0, 'fill', f'{ID("agenda_box")} {wt(1)} android:gravity="center_vertical" android:paddingStart="4dp" {TOUCH}', tv('agenda_title', 14, head, text=say('行程'))),
                                    box(44, 'fill', f'{ID("add_box")} {center} {TOUCH}', pic('add_icon', 20, 20, src=f'ui_plus_{ink}'))),
                                *[event(i) for i in range(8)], down=True)))
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- 由 tools/make_layouts.py 產生，請改產生器，不要直接改這裡 -->\n'
            + box('fill', 'fill', f'{NS} android:id="@android:id/background" android:paddingHorizontal="6dp" {pad} android:theme="@style/Widget{ink.capitalize()}"' + (' android:background="@drawable/bg_preview"' if demo else ''), *body, down=True) + '\n')

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for f in glob.glob(OUT + '/*.xml'): os.remove(f)
    for ink in INK: open(f'{OUT}/world_{ink}.xml', 'w').write(build('world', ink, 'pro', 'normal'))
    open(f'{OUT}/world_preview.xml', 'w').write(build('world', 'light', 'pro', 'normal', True))
    for ink in INK:
        for f in ('pro', 'sans', 'serif', 'hand', 'mono'):
            for w in ('light', 'normal', 'bold'): open(f'{OUT}/row_{ink}_{f}_{w}.xml', 'w').write(build('row', ink, f, w))
    for kind in ('strip', 'compact', 'full', 'big'):
        for ink in INK:
            for f in ('pro', 'sans', 'serif', 'hand', 'mono'):
                for w in ('light', 'normal', 'bold'): open(f'{OUT}/{kind}_{ink}_{f}_{w}.xml', 'w').write(build(kind, ink, f, w))
        open(f'{OUT}/{kind}_preview.xml', 'w').write(build(kind, 'light', 'pro', 'normal', True))
