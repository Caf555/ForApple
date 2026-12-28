"""產生內建的國外城市清單 app/src/main/assets/cities.tsv（臺灣慣用譯名、國家代碼、緯度、經度、時區）。
座標與時區查自 Open-Meteo 地名服務（資料來源 GeoNames）。用法：python3 make_cities.py"""
import concurrent.futures as F, json, os, urllib.parse, urllib.request
CITIES = '''JP 東京=Tokyo 大阪=Osaka 京都=Kyoto 名古屋=Nagoya 福岡=Fukuoka 札幌=Sapporo 沖繩（那霸）=Naha 橫濱=Yokohama 神戶=Kobe 廣島=Hiroshima 仙台=Sendai 金澤=Kanazawa 熊本=Kumamoto 鹿兒島=Kagoshima 函館=Hakodate 長崎=Nagasaki 奈良=Nara 高松=Takamatsu 岡山=Okayama 旭川=Asahikawa 石垣島=Ishigaki
KR 首爾=Seoul 釜山=Busan 濟州=Jeju_City 大邱=Daegu 仁川=Incheon
HK 香港=Hong_Kong
MO 澳門=Macau
CN 北京=Beijing 上海=Shanghai 廣州=Guangzhou 深圳=Shenzhen 廈門=Xiamen 成都=Chengdu 杭州=Hangzhou 南京=Nanjing 蘇州=Suzhou 重慶=Chongqing 西安=Xi'an 武漢=Wuhan 福州=Fuzhou 東莞=Dongguan 昆明=Kunming 天津=Tianjin 青島=Qingdao
SG 新加坡=Singapore
MY 吉隆坡=Kuala_Lumpur 檳城=George_Town 新山=Johor_Bahru 亞庇=Kota_Kinabalu
TH 曼谷=Bangkok 清邁=Chiang_Mai 普吉島=Phuket 芭達雅=Pattaya
VN 胡志明市=Ho_Chi_Minh_City 河內=Hanoi 峴港=Da_Nang 芽莊=Nha_Trang 富國島=Duong_Dong
PH 馬尼拉=Manila 宿霧=Cebu_City 長灘島=Boracay
ID 雅加達=Jakarta 峇里島（丹帕沙）=Denpasar 泗水=Surabaya
KH 金邊=Phnom_Penh 暹粒=Siem_Reap
LA 永珍=Vientiane
MM 仰光=Yangon
IN 新德里=New_Delhi 孟買=Mumbai 邦加羅爾=Bengaluru 清奈=Chennai
NP 加德滿都=Kathmandu
LK 可倫坡=Colombo
MV 馬列=Male
PW 帛琉（科羅）=Koror
GU 關島=Hagatna
MN 烏蘭巴托=Ulan_Bator
AE 杜拜=Dubai 阿布達比=Abu_Dhabi
QA 杜哈=Doha
SA 利雅德=Riyadh
IL 特拉維夫=Tel_Aviv
TR 伊斯坦堡=Istanbul
EG 開羅=Cairo
MA 卡薩布蘭加=Casablanca
ZA 約翰尼斯堡=Johannesburg 開普敦=Cape_Town
KE 奈洛比=Nairobi
GB 倫敦=London 曼徹斯特=Manchester 愛丁堡=Edinburgh
IE 都柏林=Dublin
FR 巴黎=Paris 尼斯=Nice 里昂=Lyon
DE 柏林=Berlin 慕尼黑=Munich 法蘭克福=Frankfurt_am_Main 漢堡=Hamburg
NL 阿姆斯特丹=Amsterdam
BE 布魯塞爾=Brussels
CH 蘇黎世=Zurich 日內瓦=Geneva
AT 維也納=Vienna
CZ 布拉格=Prague
HU 布達佩斯=Budapest
PL 華沙=Warsaw
IT 羅馬=Rome 米蘭=Milan 威尼斯=Venice 佛羅倫斯=Florence
ES 馬德里=Madrid 巴塞隆納=Barcelona
PT 里斯本=Lisbon
GR 雅典=Athens
DK 哥本哈根=Copenhagen
SE 斯德哥爾摩=Stockholm
NO 奧斯陸=Oslo
FI 赫爾辛基=Helsinki
IS 雷克雅維克=Reykjavik
RU 莫斯科=Moscow
UA 基輔=Kyiv
LT 維爾紐斯=Vilnius
US 紐約=New_York 洛杉磯=Los_Angeles 舊金山=San_Francisco 聖荷西=San_Jose 西雅圖=Seattle 芝加哥=Chicago 波士頓=Boston 華盛頓=Washington 休士頓=Houston 達拉斯=Dallas 奧斯汀=Austin 鳳凰城=Phoenix 拉斯維加斯=Las_Vegas 聖地牙哥=San_Diego 邁阿密=Miami 亞特蘭大=Atlanta 丹佛=Denver 費城=Philadelphia 檀香山=Honolulu 安克拉治=Anchorage
CA 溫哥華=Vancouver 多倫多=Toronto 蒙特婁=Montreal 卡加利=Calgary
MX 墨西哥城=Mexico_City
BR 聖保羅=Sao_Paulo 里約熱內盧=Rio_de_Janeiro
AR 布宜諾斯艾利斯=Buenos_Aires
CL 聖地牙哥（智利）=Santiago
PE 利馬=Lima
PY 亞松森=Asuncion
GT 瓜地馬拉市=Guatemala_City
AU 雪梨=Sydney 墨爾本=Melbourne 布里斯本=Brisbane 黃金海岸=Gold_Coast 伯斯=Perth 阿德雷德=Adelaide 凱恩斯=Cairns
NZ 奧克蘭=Auckland 威靈頓=Wellington 基督城=Christchurch 皇后鎮=Queenstown'''
def look(x):
    cc, zh, en = x
    u = 'https://geocoding-api.open-meteo.com/v1/search?count=20&language=en&countryCode=' + cc + '&name=' + urllib.parse.quote(en.replace('_', ' '))
    r = [a for a in json.load(urllib.request.urlopen(u, timeout=20)).get('results', []) if a.get('country_code') == cc]
    if not r: return None, x
    towns = [a for a in r if a['feature_code'].startswith('PPL') and a['name'].lower() == en.replace('_', ' ').lower()]     # 同名的島或行政區排後面
    b = max(towns or r, key=lambda a: a.get('population') or 0)
    return f"{zh}\t{cc}\t{b['latitude']:.2f}\t{b['longitude']:.2f}\t{b['timezone'].replace('Kyiv', 'Kiev')}", (zh, b['name'], b.get('admin1'), b.get('population'))
if __name__ == '__main__':
    todo = [(l.split()[0], *p.split('=')) for l in CITIES.splitlines() for p in l.split()[1:]]
    with F.ThreadPoolExecutor(6) as ex: out = list(ex.map(look, todo))
    for a, b in out: print(b, '' if a else '← 找不到')
    open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../app/src/main/assets/cities.tsv'), 'w').write('\n'.join(a for a, _ in out if a) + '\n')
