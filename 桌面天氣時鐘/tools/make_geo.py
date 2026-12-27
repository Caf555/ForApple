"""產生 app 內建的地理資料（平常不需要執行）。
用法：python3 make_geo.py towns-10t.json Info_Town.js Info_County.js STMap.json 輸出資料夾
來源：taiwan-atlas（MIT 授權，內政部鄉鎮市區界線）、中央氣象署鄉鎮代碼與測站清單"""
import json, re, struct, sys, math
topo, it, ic, st, out = sys.argv[1:]
t = json.load(open(topo)); (sx, sy), (tx, ty) = t['transform']['scale'], t['transform']['translate']
arcs = []
for a in t['arcs']:
    x = y = 0; r = []
    for dx, dy in a:
        x += dx; y += dy; r.append((x*sx+tx, y*sy+ty))
    arcs.append(r)
def ring(ids):
    r = []
    for i in ids:
        a = arcs[i] if i >= 0 else arcs[~i][::-1]
        r += a[1:] if r else a
    return r
norm = lambda s: s.replace('台', '臺')
county = {}
for m in re.finditer(r"['\"]?ID['\"]?\s*:\s*['\"](\d+)['\"].*?['\"]?C['\"]?\s*:\s*['\"](.*?)['\"]", open(ic).read(), re.S): county[m[1]] = m[2]
towns = {}; cid = None
for line in open(it):
    m = re.search(r"^\s*'(\d+)'\s*:\s*\[", line)
    if m: cid = m[1]
    m = re.search(r"'ID':'(\d+)','Name':\{'C':'(.*?)'", line)
    if m: towns[(norm(county[cid]), norm(m[2]))] = (m[1], cid, m[2])
rows, blob, used = [], bytearray(), set()
for g in t['objects']['towns']['geometries']:
    k = (norm(g['properties']['COUNTYNAME']), norm(g['properties']['TOWNNAME']))
    if k not in towns: print('對不到', k); continue
    used.add(k); tid, cid, name = towns[k]
    polys = [g['arcs']] if g['type'] == 'Polygon' else g['arcs']
    rings = [ring(r) for p in polys for r in p]
    big = max(rings, key=len)
    rows.append((tid, cid, county[cid], name, sum(p[0] for p in big)/len(big), sum(p[1] for p in big)/len(big)))
    blob += struct.pack('>IH', int(tid), len(rings))
    for r in rings:
        blob += struct.pack('>H', len(r))
        for lon, lat in r: blob += struct.pack('>HH', round((lon-110)*3500), round((lat-10)*3500))
print('缺少界線', set(towns) - used)
order = {v[0]: i for i, v in enumerate(towns.values())}
rows.sort(key=lambda r: order[r[0]])
open(out+'/towns.tsv', 'w').write(''.join('\t'.join([*r[:4], f'{r[4]:.4f}', f'{r[5]:.4f}'])+'\n' for r in rows))
open(out+'/towns.bin', 'wb').write(blob)
S = json.load(open(st))
open(out+'/stations.tsv', 'w').write(''.join(f"{s['ID']}\t{s['CountyID']}\t{float(s['Lon']):.4f}\t{float(s['Lat']):.4f}\t{int('氣壓' in s['Item'])}\n" for s in S if s['ID'] and '風速' in s['Item']))
print(len(rows), '鄉鎮', len(blob), 'bytes')
