#!/bin/bash
# 用法：runv.sh 局數 < 變體清單（每行：名稱|地圖|環境變數|規則JSON）
N=$1; mkdir -p out; rm -f out/*.txt; i=0
while IFS='|' read -r name map envs ov; do
  [ -z "$name" ] && continue
  i=$((i+1))
  ( r=$(env MAP=$map $envs node sim.mjs $N balance "$ov" 引擎草稿.html 2>&1 | sed -n 3,7p | tr '\n' ' ' | sed 's/  */ /g')
    printf "%-14s %-6s :: %s %s %s %s %s %s %s\n" "$name" "$map" "$(echo $r | grep -o '時間到才結束 [0-9.]*%')" "$(echo $r | grep -o '平均 [0-9.]* 回合')" "$(echo $r | grep -o '偷到 [0-9.]*')" "$(echo $r | grep -o '送達 [0-9.]*')" "$(echo $r | grep -o '交手 [0-9.]*')" "$(echo $r | grep -o '被攔下 [0-9-]*%')" "$(echo $r | grep -o '勝率 藍 [0-9.]*%')" > out/$(printf %03d $i).txt ) &
  while [ $(jobs -r | wc -l) -ge 4 ]; do sleep 1; done
done
wait; cat out/*.txt
