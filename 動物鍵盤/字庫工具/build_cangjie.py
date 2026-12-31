#!/usr/bin/env python3
"""把倉頡三代、五代的碼表轉成鍵盤用的 cangjie.bin。

用法：python3 字庫工具/build_cangjie.py [原始資料夾]
沒給資料夾時會自動下載固定版本；給了就讀取其中的 cj3-special.txt、Cangjie5_special.txt、phrase.occ。

碼表本身沒有使用頻率，所以同碼字的順序借用小麥注音的字頻，讓臺灣常用字排在前面。
檔案格式（大端序）：magic，接著三代、五代各一段：筆數 n、n 個編碼(int32)、n 個字(int32)、n 個名次(uint16)。
編碼：每個字母 5 位元（a=1…z=26），靠左對齊成 30 位元，必須和 cangjie/CangjieTable.kt 一致。
"""
import os, re, struct, sys, urllib.request

SOURCES = {
    "cj3-special.txt": "https://raw.githubusercontent.com/Arthurmcarthur/Cangjie3-Plus/26a3e71f6328ab3aa0505304803bb8d8092ee785/",
    "Cangjie5_special.txt": "https://raw.githubusercontent.com/Jackchows/Cangjie5/7c9662407709050ba4e403a9f689793c5d16b299/",
    "phrase.occ": "https://raw.githubusercontent.com/openvanilla/McBopomofo/f3a7892bd45a899b1b5d4520193e1de443088af6/Source/Data/",
}
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../android/app/src/main/assets/cangjie.bin")


def read(name):
    if len(sys.argv) > 1:
        return open(os.path.join(sys.argv[1], name), encoding="utf-8").read()
    return urllib.request.urlopen(SOURCES[name] + name).read().decode("utf-8")


freq = {}
for line in read("phrase.occ").splitlines():
    p = line.split()
    if len(p) >= 2 and len(p[0]) == 1 and p[1].isdigit(): freq[p[0]] = int(p[1])


def tier(ch):
    """沒有字頻時：Big5 常用字、次常用字、其他。"""
    try: b = ch.encode("big5")
    except UnicodeEncodeError: return 2
    return 0 if b < b"\xc9\x40" else 1


def table(name):
    out = set()
    for line in read(name).splitlines():
        m = re.fullmatch(r"([a-z]{1,6})\s+(\S)", line) or re.fullmatch(r"(\S)\s+([a-z]{1,6})(?:\s.*)?", line)
        if not m: continue
        code, ch = m.groups() if m[1].isascii() else (m[2], m[1])
        # z（重）在鍵盤上當作萬用字元，z 開頭的標點符號改由符號頁輸入
        if len(code) <= 5 and "z" not in code: out.add((code, ch))
    return out


def pack(code):
    v = 0
    for i in range(6): v = v << 5 | (ord(code[i]) - 96 if i < len(code) else 0)
    return v


tables = [table("cj3-special.txt"), table("Cangjie5_special.txt")]
chars = sorted({ch for t in tables for _, ch in t}, key=lambda c: (-freq.get(c, 0), tier(c), ord(c)))
rank = {c: i for i, c in enumerate(chars)}
assert len(rank) < 65536

if __name__ == "__main__":
    with open(OUT, "wb") as f:
        f.write(struct.pack(">I", 0x434A3335))
        for t in tables:
            rows = sorted((pack(code), rank[ch], ord(ch)) for code, ch in t)
            n = len(rows)
            f.write(struct.pack(f">I{n}I{n}I{n}H", n, *(r[0] for r in rows), *(r[2] for r in rows), *(r[1] for r in rows)))
            print(n, "筆")
    print("大小", os.path.getsize(OUT))
