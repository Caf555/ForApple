#!/usr/bin/env python3
"""把「小麥注音」的詞庫（MIT 授權）轉成鍵盤用的精簡檔 zhuyin.bin。

用法：python3 build_zhuyin.py [已下載資料的資料夾]
沒有指定資料夾時，會從下面固定的版本下載。
"""
import io, math, os, struct, sys, urllib.request
from collections import defaultdict

REV = "f3a7892bd45a899b1b5d4520193e1de443088af6"
BASE = f"https://raw.githubusercontent.com/openvanilla/McBopomofo/{REV}/Source/Data/"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../android/app/src/main/assets/zhuyin.bin")
MAX_LEN = 8

INIT = " ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙ"
MED = " ㄧㄨㄩ"
FIN = " ㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦ"
TONE = {"ˊ": 2, "ˇ": 3, "ˋ": 4, "˙": 5}


def rows(name):
    if len(sys.argv) > 1:
        f = open(os.path.join(sys.argv[1], name), encoding="utf-8")
    else:
        f = io.TextIOWrapper(urllib.request.urlopen(BASE + name), encoding="utf-8")
    with f:
        for line in f:
            if line.strip() and not line.startswith("#"):
                yield line.split()


def code(z):
    """一個音節 → 聲母、介音、韻母、聲調合成的 15 位元數字。必須和 Syllable.kt 一致。"""
    i = m = f = 0
    t = 1
    for c in z:
        if c in TONE: t = TONE[c]
        elif c in INIT: i = INIT.index(c)
        elif c in MED: m = MED.index(c)
        elif c in FIN: f = FIN.index(c)
        else: raise ValueError(z)
    return i << 9 | m << 7 | f << 3 | t


# ---- 臺灣口語常見、但字典沒收的唸法：字、字典音、口語音
SPOKEN = """
場 ㄔㄤˇ ㄔㄤˊ|個 ㄍㄜ˙ ㄍㄜˋ|載 ㄗㄞˇ ㄗㄞˋ|得 ㄉㄜˊ ㄉㄜ˙|處 ㄔㄨˇ ㄔㄨˋ|擁 ㄩㄥˇ ㄩㄥ|法 ㄈㄚˋ ㄈㄚˇ
血 ㄒㄧㄝˇ ㄒㄩㄝˋ|血 ㄒㄧㄝˇ ㄒㄩㄝˇ|血 ㄒㄧㄝˇ ㄒㄧㄝˋ|液 ㄧˋ ㄧㄝˋ|子 ㄗ˙ ㄗˇ|息 ㄒㄧˊ ㄒㄧ|友 ㄧㄡˇ ㄧㄡ˙|上 ㄕㄤˋ ㄕㄤ˙|裡 ㄌㄧˇ ㄌㄧ˙
們 ㄇㄣ˙ ㄇㄣˊ|西 ㄒㄧ ㄒㄧ˙|候 ㄏㄡˋ ㄏㄡ˙|訴 ㄙㄨˋ ㄙㄨ˙|歡 ㄏㄨㄢ ㄏㄨㄢ˙|亮 ㄌㄧㄤˋ ㄌㄧㄤ˙|服 ㄈㄨˊ ㄈㄨ˙|識 ㄕˋ ㄕˊ
生 ㄕㄥ ㄕㄥ˙|方 ㄈㄤ ㄈㄤ˙|儲 ㄔㄨˊ ㄔㄨˇ|署 ㄕㄨˇ ㄕㄨˋ|逮 ㄉㄞˇ ㄉㄞˋ|露 ㄌㄡˋ ㄌㄨˋ|刻 ㄎㄜˋ ㄎㄜ|械 ㄒㄧㄝˋ ㄐㄧㄝˋ|兒 ㄦˊ ㄦ|麼 ㄇㄜ˙ ㄇㄜ
危 ㄨㄟˊ ㄨㄟˇ|微 ㄨㄟˊ ㄨㄟ|期 ㄑㄧˊ ㄑㄧ|質 ㄓˊ ㄓˋ|究 ㄐㄧㄡˋ ㄐㄧㄡ|蝸 ㄍㄨㄚ ㄨㄛ|企 ㄑㄧˋ ㄑㄧˇ|檔 ㄉㄤˇ ㄉㄤˋ|暫 ㄓㄢˋ ㄗㄢˋ|框 ㄎㄨㄤ ㄎㄨㄤˋ
研 ㄧㄢˊ ㄧㄢˇ|播 ㄅㄛˋ ㄅㄛ|癌 ㄧㄢˊ ㄞˊ|熟 ㄕㄡˊ ㄕㄨˊ|薄 ㄅㄛˊ ㄅㄠˊ|說 ㄕㄨㄟˋ ㄕㄨㄛ|室 ㄕˋ ㄕˇ|攜 ㄒㄧ ㄒㄧˊ|績 ㄐㄧ ㄐㄧˋ|那 ㄋㄚˋ ㄋㄟˋ|這 ㄓㄜˋ ㄓㄟˋ|誰 ㄕㄟˊ ㄕㄨㄟˊ
"""
spoken = defaultdict(list)
for x in SPOKEN.replace("\n", "|").split("|"):
    if x.strip():
        ch, a, b = x.split(); spoken[ch, a].append(b)

# ---- 讀音
readings = defaultdict(dict)
for r in rows("BPMFBase.txt"):
    if not "\u3100" <= r[0] <= "\u312f": readings[r[0]][r[1]] = 1
for r in rows("BPMFMappings.txt"): readings[r[0]]["-".join(r[1:])] = 1
# 一個詞一次只換一個字的口語音，避免組合太多
for word, zs in readings.items():
    if len(word) == 1: continue
    for z in list(zs):
        cs = z.split("-")
        if len(cs) != len(word): continue
        for i, ch in enumerate(word):
            for alt in spoken.get((ch, cs[i]), ()):
                zs.setdefault("-".join(cs[:i] + [alt] + cs[i + 1:]), 0)
hetero = [{r[0]: r[1] for r in rows(f"heterophony{n}.list")} for n in (1, 2, 3)]
hetero[0]["嗎"] = "ㄇㄚ˙"  # 臺灣現在都唸輕聲，ㄇㄚ一聲讓給「媽」

# ---- 次數：扣掉「被別的詞誤含」的次數，長詞適度加權（與小麥注音的算法相同）
occ = {r[0]: int(r[1]) for r in rows("phrase.occ")}
raw = dict(occ)
for r in rows("exclusion.txt"):
    if len(r) >= 2 and r[0] in occ and r[1] in raw: occ[r[0]] = max(0, occ[r[0]] - raw[r[1]])
norm = sum(2.7 ** (len(k) - 1) * v for k, v in occ.items())


def score(word):
    n = occ.get(word)
    if n is None: return -9.0
    return math.log10(2.7 ** (len(word) - 1) * (n or .5) / norm)


groups = defaultdict(list)
dropped = 0
for word, zs in readings.items():
    n = len(word)
    if any(ord(c) > 0xFFFF for c in word) or n > MAX_LEN: dropped += 1; continue
    s = score(word)
    for z in zs:
        v = s
        if n <= 3 and word in hetero[0] and hetero[0][word] != z:
            # 破音字：次要讀音降低分數，罕用讀音壓到底
            v = min(s, -6.8)
            for step in (1, 2):
                if hetero[step].get(word) == z: v = max(s - .7 * step, -6.8)
        if not zs[z]: v -= .3  # 口語音稍微排後面
        cs = tuple(code(x) for x in z.split("-"))
        if len(cs) != n or cs[0] < 8: dropped += 1; continue
        groups[n].append((tuple(c & ~7 for c in cs), -round(v * 1000), cs, word))

os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, "wb") as f:
    f.write(struct.pack(">II", 0x5A595631, MAX_LEN))
    for n in range(1, MAX_LEN + 1):
        g = sorted(groups[n], key=lambda e: (e[0], e[1], e[3]))
        f.write(struct.pack(">I", len(g)))
        f.write(b"".join(struct.pack(f">{n}H", *e[2]) for e in g))
        f.write("".join(e[3] for e in g).encode("utf-16-be"))
        f.write(struct.pack(f">{len(g)}h", *(-e[1] for e in g)))
        by_text = sorted(range(len(g)), key=lambda i: g[i][3]) if n > 1 else []
        f.write(struct.pack(f">{len(by_text)}I", *by_text))
        print(n, len(g))
print("略過", dropped, "大小", os.path.getsize(OUT))
