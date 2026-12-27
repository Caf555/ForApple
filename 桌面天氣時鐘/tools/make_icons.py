"""產生四種風格的天氣圖示（Android 向量圖，背景全透明）。
用法：python3 make_icons.py   （輸出到 app/src/main/res/drawable/）
風格：cute 可愛、pro 專業（另有 prodark 給淺色桌布用）、classic 經典、retro 復古"""
import math, os, random
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/res/drawable')
KINDS = ['sun', 'moon', 'sun_cloud', 'moon_cloud', 'cloud_sun', 'cloud_moon', 'overcast',
         'rain', 'sun_rain', 'moon_rain', 'thunder', 'fog', 'snow']
n = lambda v: f'{v:.2f}'.rstrip('0').rstrip('.')

# ---------- 基本形狀 ----------
def circle(x, y, r): return f'M{n(x-r)},{n(y)}a{n(r)},{n(r)} 0 1,1 {n(2*r)},0a{n(r)},{n(r)} 0 1,1 {n(-2*r)},0z'
def line(x1, y1, x2, y2): return f'M{n(x1)},{n(y1)}L{n(x2)},{n(y2)}'
def meet(a, b):
    """兩圓交點中較高的那一個"""
    (x0, y0, r0), (x1, y1, r1) = a, b
    d = math.hypot(x1-x0, y1-y0); k = (r0*r0-r1*r1+d*d)/(2*d); h = math.sqrt(r0*r0-k*k)
    mx, my = x0+k*(x1-x0)/d, y0+k*(y1-y0)/d
    return min([(mx+h*(y1-y0)/d, my-h*(x1-x0)/d), (mx-h*(y1-y0)/d, my+h*(x1-x0)/d)], key=lambda p: p[1])
def cloud(x, y, s=1, grow=0):
    """雲：左下角在 (x,y)、原寸寬 72 高 50"""
    g = grow
    a, b, c = [(x+px*s, y+py*s, r*s+g) for px, py, r in ((17, -17, 17), (37, -27, 23), (57, -15, 15))]
    p, q = meet(a, b), meet(b, c)
    return (f'M{n(a[0])},{n(y+g)}A{n(a[2])},{n(a[2])} 0 0,1 {n(p[0])},{n(p[1])}'
            f'A{n(b[2])},{n(b[2])} 0 0,1 {n(q[0])},{n(q[1])}A{n(c[2])},{n(c[2])} 0 0,1 {n(c[0])},{n(y+g)}z')
def moon(x, y, r):
    a = r*.98
    return (f'M{n(x+r*.18)},{n(y-a)}A{n(r)},{n(r)} 0 1,0 {n(x+a)},{n(y+r*.18)}'
            f'A{n(r*.78)},{n(r*.78)} 0 0,1 {n(x+r*.18)},{n(y-a)}z')
def rays(x, y, r1, r2, k=8, off=0):
    return ''.join(line(x+r1*math.cos(t), y+r1*math.sin(t), x+r2*math.cos(t), y+r2*math.sin(t))
                   for t in (off+i*2*math.pi/k for i in range(k)))
def spikes(x, y, r1, r2, k, w, off=0):
    d = ''
    for i in range(k):
        t = off+i*2*math.pi/k
        d += 'M' + 'L'.join(f'{n(x+r*math.cos(t+a))},{n(y+r*math.sin(t+a))}' for r, a in ((r1, -w), (r2, 0), (r1, w))) + 'z'
    return d
def drop(x, y, s): return f'M{n(x)},{n(y)}C{n(x+s*.3)},{n(y+s*.6)} {n(x+s*.62)},{n(y+s*.85)} {n(x+s*.62)},{n(y+s*1.25)}a{n(s*.62)},{n(s*.62)} 0 1,1 {n(-s*1.24)},0C{n(x-s*.62)},{n(y+s*.85)} {n(x-s*.3)},{n(y+s*.6)} {n(x)},{n(y)}z'
def bolt(x, y, s=1): return 'M' + 'L'.join(f'{n(x+a*s)},{n(y+b*s)}' for a, b in ((6, 0), (-7, 15), (0, 15), (-5, 28), (10, 10), (2, 10), (6, 0))) + 'z'
def flake(x, y, r): return ''.join(line(x-r*math.cos(t), y-r*math.sin(t), x+r*math.cos(t), y+r*math.sin(t)) for t in (math.pi/2, math.pi/6, -math.pi/6))

# ---------- 輸出 ----------
def P(d, fill=None, stroke=None, w=0, grad=None, alpha=None):
    a = f'android:pathData="{d}"'
    if fill and not grad: a += f' android:fillColor="{fill}"'
    if stroke: a += f' android:strokeColor="{stroke}" android:strokeWidth="{n(w)}" android:strokeLineCap="round" android:strokeLineJoin="round"'
    if alpha: a += f' android:fillAlpha="{alpha}" android:strokeAlpha="{alpha}"'
    if not grad: return f'<path {a}/>'
    y0, y1, c0, c1 = grad
    return (f'<path {a}><aapt:attr name="android:fillColor"><gradient android:type="linear" android:startX="0" android:endX="0" '
            f'android:startY="{n(y0)}" android:endY="{n(y1)}" android:startColor="{c0}" android:endColor="{c1}"/></aapt:attr></path>')
def clip(d, *body): return f'<group><clip-path android:pathData="{d}"/>' + ''.join(body) + '</group>'
def outside(d, *body):
    """只畫在形狀 d 的外面（線條風格的遮擋效果）；外框逆時針，雲順時針，相減成洞"""
    return clip('M0,0L0,96L96,96L96,0z' + d, *body)

class Cute:
    INK = '#5A4A72'
    def face(s, x, y, k, sleepy=False):
        e = (f'M{n(x-9*k)},{n(y)}q{n(2.5*k)},{n(3*k)} {n(5*k)},0M{n(x+4*k)},{n(y)}q{n(2.5*k)},{n(3*k)} {n(5*k)},0' if sleepy else None)
        eyes = P(e, stroke=s.INK, w=2.2*k) if sleepy else P(circle(x-6.5*k, y, 2.3*k)+circle(x+6.5*k, y, 2.3*k), s.INK)
        return (P(circle(x-12.5*k, y+5*k, 3.2*k)+circle(x+12.5*k, y+5*k, 3.2*k), '#FF9FB0') + eyes
                + P(f'M{n(x-3.4*k)},{n(y+3.5*k)}q{n(3.4*k)},{n(4.6*k)} {n(6.8*k)},0', stroke=s.INK, w=2.2*k))
    def sun(s, x, y, r, face=False, **_):
        return P(rays(x, y, r*1.36, r*1.6), stroke=s.INK, w=r*.32+4) + P(rays(x, y, r*1.36, r*1.6), stroke='#FFB347', w=r*.32) \
            + P(circle(x, y, r), '#FFD75E', s.INK, 3) + (s.face(x, y-1, r/20) if face else '')
    def moon(s, x, y, r, face=False, **_):
        return P(moon(x, y, r), '#FFE994', s.INK, 3) + (s.face(x-r*.3, y+r*.36, r/46, True) if face else '')
    def cloud(s, x, y, k, tone=0, front=True):
        return P(cloud(x, y, k), ['#FFFFFF', '#D9DDF2'][tone], s.INK, 3) + (s.face(x+37*k, y-20*k, 1.1*k) if front else '')
    def drops(s, pts): return ''.join(P(drop(x, y, 8), '#7FD0FF', s.INK, 2.4) for x, y in pts)
    def bolt(s, x, y): return P(bolt(x, y-3, 1.12), '#FFD23F', s.INK, 2.4)
    def flakes(s, pts): return ''.join(P(circle(x, y+5, 5), '#FFFFFF', '#7FB6E8', 2.8) for x, y in pts)
    def fog(s, ls): return ''.join(P(line(*l), stroke=s.INK, w=8.5)+P(line(*l), stroke='#CFC8F0', w=4) for l in ls)

class Classic:
    def sun(s, x, y, r, **_):
        return P(spikes(x, y, r*1.18, r*1.72, 12, .17), '#FFB01F') + P(circle(x, y, r), stroke='#F39A12', w=1.4, grad=(y-r, y+r, '#FFE873', '#FFAA1D'))
    def moon(s, x, y, r, **_): return P(moon(x, y, r), stroke='#D9A93C', w=1.4, grad=(y-r, y+r, '#FFF6CF', '#F5CB5C'))
    def cloud(s, x, y, k, tone=0, front=True):
        g = [('#FFFFFF', '#BFD2E8', '#7F9CBD'), ('#C3CFDD', '#8296AE', '#647A94')][tone]
        return P(cloud(x, y, k), stroke=g[2], w=1.6, grad=(y-50*k, y, g[0], g[1]))
    def drops(s, pts): return ''.join(P(drop(x, y, 7.5), stroke='#1F74C4', w=1.2, grad=(y, y+14, '#8FD3FF', '#2F8FE3')) for x, y in pts)
    def bolt(s, x, y): return P(bolt(x, y), stroke='#D98A00', w=1.4, grad=(y, y+28, '#FFE95C', '#FFB300'))
    def flakes(s, pts): return ''.join(P(flake(x, y+5, 6), stroke='#4E93CC', w=4.2)+P(flake(x, y+5, 6), stroke='#F4FBFF', w=2.2) for x, y in pts)
    def fog(s, ls): return ''.join(P(line(*l), stroke='#647A94', w=6)+P(line(*l), stroke='#DCE6F0', w=4) for l in ls)

class Retro:
    INK, CREAM, GOLD, RUST, TEAL = '#3A2A20', '#F7E8C9', '#EDAE2E', '#D4562C', '#2F8C85'
    def sun(s, x, y, r, **_):
        d = circle(x, y, r); st = [(.12, .24), (.44, .22), (.74, .2)]
        bands = ''.join(P(f'M{n(x-r)},{n(y+r*a)}h{n(2*r)}v{n(r*h)}h{n(-2*r)}z', s.RUST) for a, h in st)
        return P(spikes(x, y, r*1.2, r*1.75, 16, .13, math.pi/16), s.RUST, s.INK, 1.2) + clip(d, P(d, s.GOLD), bands) + P(d, stroke=s.INK, w=2.4)
    def moon(s, x, y, r, **_):
        d = moon(x, y, r)
        return P(moon(x+2.5, y+2.5, r), s.INK) + clip(d, P(d, s.CREAM), P(f'M{n(x-r)},{n(y+r*.3)}h{n(2*r)}v{n(r*.2)}h{n(-2*r)}zM{n(x-r)},{n(y+r*.64)}h{n(2*r)}v{n(r*.2)}h{n(-2*r)}z', s.GOLD)) + P(d, stroke=s.INK, w=2.4)
    def cloud(s, x, y, k, tone=0, front=True):
        d = cloud(x, y, k); b = lambda a, h, c: P(f'M{n(x-2)},{n(y-a*k)}h{n(76*k)}v{n(h*k)}h{n(-76*k)}z', c)
        body = [s.CREAM, '#B9A88A'][tone]
        return P(cloud(x+3, y+3, k), s.INK) + clip(d, P(d, body), b(18, 5, s.TEAL), b(9.5, 5, s.GOLD if not tone else s.RUST)) + P(d, stroke=s.INK, w=2.4)
    def drops(s, pts): return ''.join(P(drop(x, y, 8), '#5FC2B8', s.INK, 2) for x, y in pts)
    def bolt(s, x, y): return P(bolt(x+2.2, y+2.2), s.INK) + P(bolt(x, y), s.GOLD, s.INK, 2.2)
    def flakes(s, pts): return ''.join(P(flake(x, y+5, 6), stroke=s.INK, w=5.4)+P(flake(x, y+5, 6), stroke=s.CREAM, w=2.6) for x, y in pts)
    def fog(s, ls): return ''.join(P(line(*l), stroke=s.INK, w=7.5)+P(line(*l), stroke=c, w=4) for l, c in zip(ls, (s.CREAM, s.GOLD, s.TEAL)))

class Paper:
    """剪紙：柔和紙感。每一層是一張色紙：淡淡的影子、受光的紙邊、略帶手剪稜角的輪廓"""
    CREAM, WHITE, CORAL, GOLD, SUN, MIST, BLUE, DUSK = '#FBF1DE', '#FFFDF6', '#EE7F66', '#EDB23C', '#F9D274', '#A9C6D8', '#5E93B5', '#8195AC'
    @staticmethod
    def arc(x, y, r, a, b, step=4.2):
        k = max(2, round(abs(b-a)*r/step)); return [(x+r*math.cos(a+(b-a)*i/k), y+r*math.sin(a+(b-a)*i/k)) for i in range(k+1)]
    def snip(s, pts, amt=.42):
        """手剪感：每個轉折微微偏移，用固定亂數，重新產生時結果相同"""
        r = random.Random(round(sum(x*3+y*7 for x, y in pts)*10))
        return 'M' + 'L'.join(f'{n(x+r.uniform(-amt, amt))},{n(y+r.uniform(-amt, amt))}' for x, y in pts) + 'z'
    def sheet(s, d, color, lift=1.0, edge='#FFFFFF'):
        sh = ''.join(f'<group android:translateX="{n(dx*lift)}" android:translateY="{n(dy*lift)}">' + P(d, '#1D2A3C', '#1D2A3C', w*lift, alpha=a) + '</group>'
                     for dx, dy, w, a in ((1.1, 2.0, 3.0, '.07'), (.9, 1.6, 1.6, '.10'), (.6, 1.1, .4, '.14')))
        return sh + '<group android:translateX="-0.45" android:translateY="-0.55">' + P(d, edge, alpha='.75') + '</group>' + P(d, color)
    def disc(s, x, y, r): return s.snip(s.arc(x, y, r, 0, 2*math.pi)[:-1])
    def cloudpts(s, x, y, k, g=0):
        a, b, c = [(x+px*k, y+py*k, r*k+g) for px, py, r in ((17, -17, 17), (37, -27, 23), (57, -15, 15))]
        p, q = meet(a, b), meet(b, c); at = lambda o, t: math.atan2(t[1]-o[1], t[0]-o[0])
        return s.arc(*a, math.pi/2, at(a, p)+2*math.pi) + s.arc(*b, at(b, p), at(b, q))[1:] + s.arc(*c, at(c, q), math.pi/2)[1:]
    def sun(s, x, y, r, **_):
        k = 12; pts = []
        for i in range(k):                                          # 外圈：一張剪成光芒的珊瑚色紙
            t = i*2*math.pi/k - math.pi/2
            pts += [(x+q*math.cos(t+o), y+q*math.sin(t+o)) for q, o in ((r*1.24, -.25), (r*1.74, -.055), (r*1.74, .055), (r*1.24, .25))]
        cuts = ''.join('M' + 'L'.join(f'{n(x+q*math.cos(t+o))},{n(y+q*math.sin(t+o))}' for q, o in ((r*.9, 0), (r*.73, .11), (r*.52, 0), (r*.73, -.11))) + 'z'
                       for t in (i*2*math.pi/8 for i in range(8)))  # 中層鏤空：露出底下的珊瑚色
        return s.sheet(s.snip(pts, .25), s.CORAL) + s.sheet(s.disc(x, y, r*1.08), s.GOLD, .8) + (P(cuts, s.CORAL) if r > 16 else '') + s.sheet(s.disc(x, y, r*(.44 if r > 16 else .62)), s.SUN, .6)
    def crescent(s, x, y, r, thin=0):
        """弦月。thin：外弧往內收的比例，兩端尖角與內弧保持不變"""
        c = (x+r*.42, y-r*.36); q = r*.80; d = math.hypot(c[0]-x, c[1]-y); m = math.atan2(c[1]-y, c[0]-x)
        u = math.acos((r*r+d*d-q*q)/(2*r*d)); v = math.acos((q*q+d*d-r*r)/(2*q*d))
        half = r*math.sin(u); sag = r + r*math.cos(u) - r*thin          # 弦的一半、外弧的高度
        R = (half*half+sag*sag)/(2*sag); k = r*math.cos(u) - sag + R    # 通過同樣兩個尖角的圓
        w = math.atan2(half, r*math.cos(u)-k)
        outer = s.arc(x+k*math.cos(m), y+k*math.sin(m), R, m+w, m+2*math.pi-w, 2.4)
        return 'M' + 'L'.join(f'{n(a)},{n(b)}' for a, b in outer + s.arc(*c, q, m+math.pi+v, m+math.pi-v, 2.4)[1:-1]) + 'z'
    def moon(s, x, y, r, **_):
        # 單一輪廓：下層深色紙沿外弧露出一道由細到粗的陰影，不再有大小兩個月亮
        top = s.crescent(x, y, r, .17)
        return s.sheet(s.crescent(x, y, r), '#DE9A33', edge='#F3BE62') + P(top, s.SUN)
    def cloud(s, x, y, k, tone=0, front=True):
        back, mid = [(s.MIST, s.CREAM), (s.BLUE, s.DUSK)][tone]
        low = s.cloudpts(x+9*k, y-1.5*k, k*.76)
        return s.sheet(s.snip(s.cloudpts(x, y, k)), back) + s.sheet(s.snip(s.cloudpts(x+1.5*k, y, k*.9)), mid, .9) + s.sheet(s.snip(low, .3), s.WHITE if not tone else s.MIST, .6)
    def bits(s, shape, pts, back, front): return ''.join(s.sheet(shape(x, y, 1), back, .7) + P(shape(x, y+1.6, .62), front) for x, y in pts)
    def drops(s, pts): return ''.join(s.sheet(drop(x, y-1, 8.6), s.BLUE, .7) + P(drop(x-.3, y+4.2, 4.4), s.MIST) for x, y in pts)
    def bolt(s, x, y): return s.sheet(bolt(x, y-3, 1.18), s.CORAL, .9) + s.sheet(bolt(x+.2, y+1, .8), s.SUN, .5)
    def flakes(s, pts):
        def star(x, y, r, q): return 'M' + 'L'.join(f'{n(x+(r if i%2 == 0 else q)*math.cos(i*math.pi/6-math.pi/2))},{n(y+(r if i%2 == 0 else q)*math.sin(i*math.pi/6-math.pi/2))}' for i in range(12)) + 'z'
        return ''.join(s.sheet(star(x, y+5, 7.6, 3.6), s.BLUE, .6) + P(star(x, y+5, 5.4, 2.1), s.WHITE) for x, y in pts)
    def fog(s, ls):
        r = ''
        for (x1, y1, x2, _), c in zip(ls, (s.MIST, s.CREAM, s.BLUE)):   # 波浪紙條
            k = 14; top = [(x1-3+(x2-x1+6)*i/k, y1-3+1.5*math.sin(i*.9)) for i in range(k+1)]
            r += s.sheet(s.snip(top + [(a, b+5.6) for a, b in reversed(top)], .2), c, .7)
        return r

class Pro:
    line_art = True
    def __init__(s, cloud='#FFFFFF', sun='#FFD257', rain='#7CCBFF', moon='#FFE9A8'): s.c, s.s, s.r, s.m = cloud, sun, rain, moon
    W = 4.6
    def sun(s, x, y, r, **_): return P(circle(x, y, r)+rays(x, y, r*1.55, r*1.95), stroke=s.s, w=s.W)
    def moon(s, x, y, r, **_): return P(moon(x, y, r), stroke=s.m, w=s.W)
    def cloud(s, x, y, k, tone=0, front=True): return P(cloud(x, y, k), stroke=s.c, w=s.W)
    def drops(s, pts): return P(''.join(line(x+2, y, x-2, y+10) for x, y in pts), stroke=s.r, w=s.W)
    def bolt(s, x, y): return P(f'M{n(x+4)},{n(y)}l-9,13h11l-7,13', stroke=s.s, w=s.W)
    def flakes(s, pts): return ''.join(P(flake(x, y+5, 5.4), stroke=s.r, w=2.6) for x, y in pts)
    def fog(s, ls): return P(''.join(line(*l) for l in ls), stroke=s.c, w=s.W)

def draw(st, kind):
    art = getattr(st, 'line_art', False)
    def over(cl, back):                       # 天體在雲後面
        x, y, k = cl; return outside(cloud(x, y, k, 5.5), back) if art else back
    body = lambda night, *a, **kw: (st.moon if night else st.sun)(*a, **kw)
    if kind == 'sun': return st.sun(48, 48, 22 if not art else 20, face=True)
    if kind == 'moon': return st.moon(48, 48, 31, face=True)
    if kind in ('sun_cloud', 'moon_cloud'):   # 天體大、雲小
        night = kind[0] == 'm'; cl = (8, 84, .76)
        return over(cl, body(night, 52, 40, 25 if night else 18.5)) + st.cloud(*cl)
    if kind in ('cloud_sun', 'cloud_moon'):   # 雲大、天體小
        night = kind[-4:] == 'moon'; cl = (6, 82, 1.0)
        return over(cl, body(night, 65, 30, 19 if night else 13.5)) + st.cloud(*cl)
    if kind == 'overcast':
        cl = (4, 82, 1.0); return over(cl, st.cloud(38, 58, .74, 1, False)) + st.cloud(*cl)
    if kind == 'fog': return st.cloud(12, 58, 1.0) + st.fog([(16, 70, 80, 70), (26, 81, 88, 81), (12, 91.5, 66, 91.5)])
    pts = [(25, 71), (46, 76), (67, 71)]
    if kind in ('sun_rain', 'moon_rain'):
        night = kind[0] == 'm'; cl = (8, 65, .92)
        return over(cl, body(night, 68, 23, 16 if night else 10.4)) + st.cloud(*cl) + st.drops(pts)
    top = st.cloud(12, 62, 1.0, 1 if kind == 'thunder' else 0)
    if kind == 'rain': return top + st.drops([(29, 69), (49, 75), (69, 69)])
    if kind == 'snow': return top + st.flakes([(29, 69), (49, 78), (69, 69)])
    return top + st.drops([(26, 69), (72, 69)]) + st.bolt(48, 66)

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    styles = dict(cute=Cute(), classic=Classic(), retro=Retro(), paper=Paper(), pro=Pro(), prodark=Pro('#33425E', '#C98500', '#1C72C4', '#8A6A00'))
    for name, st in styles.items():
        for k in KINDS:
            open(f'{OUT}/ic_{name}_{k}.xml', 'w').write(
                '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt" '
                'android:width="96dp" android:height="96dp" android:viewportWidth="96" android:viewportHeight="96">\n'
                + draw(st, k).replace('><', '>\n<') + '\n</vector>\n')
    print(len(styles)*len(KINDS), '個圖示')
