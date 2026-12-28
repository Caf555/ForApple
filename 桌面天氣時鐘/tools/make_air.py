"""產生鄉鎮與空氣品質測站的對照表 app/src/main/assets/air.tsv（鄉鎮代碼、測站名稱）。
用環境部空氣品質監測網（airtw.moenv.gov.tw）自己的「最近測站」查詢，每個鄉鎮查一次。用法：python3 make_air.py"""
import concurrent.futures as F, json, os, time, urllib.parse, urllib.request
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/assets/')
U = 'https://airtw.moenv.gov.tw/'
def get(path, data=None):
    for k in range(4):
        try:
            r = urllib.request.Request(U + path, data and urllib.parse.urlencode(data).encode(), {'User-Agent': 'WeatherClockWidget/1.0'})
            return json.loads(urllib.request.urlopen(r, timeout=20).read().decode('utf-8-sig'))
        except Exception:
            if k == 3: raise
            time.sleep(2 * k + 1)
towns = [l.rstrip('\n').split('\t') for l in open(A + 'towns.tsv', encoding='utf-8')]
with F.ThreadPoolExecutor(4) as p: near = list(p.map(lambda t: get('ajax.aspx', dict(Target='neighbor_site', Lat=t[5], Lon=t[4])), towns))
with open(A + 'air.tsv', 'w', encoding='utf-8') as o:
    for t, n in zip(towns, near): o.write(f"{t[0]}\t{n['SiteName'].strip()}\n")
print(len(towns), len({n['SiteName'] for n in near}))
