# ForApple 儲存庫說明

這個儲存庫收錄多個獨立的網頁作品（多為單一 HTML 檔）。使用者偏好正體中文，且沒有程式設計背景，說明時請用淺白的中文、一步一步引導。

## 《千秋硯》文字 RPG

- 遊戲：`千秋硯/`（多檔案，需透過網址開啟，發布在 GitHub Pages）。電腦單機玩：雙擊 `千秋硯/單機啟動.bat`（用 Python 開本機網站）。手機離線：設定裡的「離線圖片」可把全部圖片先下載到裝置
- 企劃與設定：`文字RPG企劃/`
- 劇本：`千秋硯/content/*.txt`，語法見 `文字RPG企劃/劇本語法說明.md`
- 修改劇本或資料後，務必執行 `node 千秋硯/tools/check.mjs`
- 批次生圖：見 `千秋硯/tools/生圖/README.md`（使用者本機的 ComfyUI + Qwen-Image 2.1）
- 開始寫新內容前，先從 main 取得最新版本（`git fetch origin main`），使用者本機的生圖工作階段也會改劇本與生圖清單，用舊版寫容易在合併時衝突
- 生圖清單裡所有圖的名稱都不能重複，插圖、道具、背景、頭像、敵人之間也不行（例如插圖「亞里斯提德的陶片」與同名道具曾經互相覆蓋）。`check.mjs` 會檢查這一點

## 《畫海人》奇幻冒險（製作中）

- 企劃書：`奇幻冒險企劃/遊戲架構企劃書.md`（活文件，定案後更新版本號與決策紀錄）
- 遊戲本體在 `畫海人/`，沿用《千秋硯》的程式骨架，但不沿用素材與設定
- 修改 `畫海人/js/data.js` 或 `畫海人/js/islands.js` 後，執行 `node 畫海人/tools/check.mjs`
- 劇情動畫的插圖：`畫海人/tools/生圖/清單_劇情.json`，名稱要和 `islands.js` 裡 `CINEMA` 的 `img` 一致（check.mjs 會檢查）

## 《毛孩搶零食》預判對戰棋

- 企劃書：`毛孩搶零食/企劃書.md`（活文件，改規則後更新版本號與決策紀錄）
- 遊戲本體：`毛孩搶零食/index.html`（單一 HTML，美術與音樂全部由程式產生）
- 規則數字都在 `index.html` 開頭的 `CONFIG`，地圖在 `MAPS`（7 行 7 字、必須點對稱）、暗中機關在 `GADGETS`；規則判定與電腦對手放在 `/*ENGINE-START*/` 到 `/*ENGINE-END*/` 之間，自動對打工具會讀取這一段
- 連線對戰（PeerJS）的程式在 `index.html` 的「連線對戰」段落；改了規則或連線資料格式，要把 `PROTO` 加 1，避免新舊版本互連時結果不同。機關在連線時只打開被走到的格子（`netResolve`），引擎的 `resolve` 第 4 個參數 `look` 就是給它用的，改機關判定時兩邊要一起顧到
- 美術在 `Art`、動作與特效在「動作與特效」段落。改畫面時不能干擾隊長的線索：動物平常不能抖耳朵、隊長平常不能搖尾巴或轉眼睛（企劃書第五節有完整清單）；新動畫要顧到「減少動畫」（用 `calm()` 判斷）
- 修改規則或電腦對手後，執行 `node 毛孩搶零食/tools/sim.mjs 200 balance` 檢查平衡（`ladder` 看四位隊長強弱，預設用各自闖關的地圖、`oracle` 看猜中對手有多大用處、`casual` 看新手對一般玩家、`roster` 用隨機陣容看 8 種動物強弱、`maps` 每張地圖各打一輪）。一次跑完要幾分鐘，可以用不同的 `SEED` 同時開幾個分別跑。注意環境變數 `TEMP` 常被系統占用，電腦手滑程度要用 `AITEMP`

## 《天氣時鐘》Android 桌面工具

- 專案在 `桌面天氣時鐘/`（原生 Android、Java、沒有外部套件），說明與指令見該資料夾的 `README.md`
- 圖示與版面由 `tools/make_icons.py`、`tools/make_layouts.py` 產生，不要直接改 `res/drawable/ic_*` 與 `res/layout/`；欄寬比重改了，`Renderer.java` 的欄寬計算也要一起改
- 有五款：5×1（`StripWidget`、`strip_*`）、5×2（`CompactWidget`、`compact_*`）、5×3（`WeatherWidget`、`full_*`）、5×5 行事曆（`CalendarWidget`、`big_*`）、5×N 多地點時鐘（`WorldWidget`、`world_*` 外框加 `row_*` 每排一個），`Renderer.draw` 依實際高度選版面；時間優先：時間區的寬高由 `Renderer` 的 `split`／`stack` 用留白分配，`clockSize` 測試會確認時間跟著設定變大；測試的 `layouts` 會檢查各尺寸有沒有字被裁切
- 圖示四周的空白由 `make_icons.py` 的 `BOX` 裁掉，改了圖形要重量範圍；圖示旁的文字用 `Renderer.line()` 設定，會收掉行上下的空白
- 桌面工具不能在執行時換字型，所以每種「文字顏色 × 字型 × 粗細」各有一個版面檔；`make_layouts.py` 的 `fonts` 與 `Renderer.java` 的 `Ruler` 要一致
- 時間用 `Store.Slot.zone()` 的時區：自訂地點用該地時區，目前位置跟手機。農曆查 `Almanac.java` 的表，不要改用 Android 內建農曆（2027 年春節會錯一天）
- 5×N 的預設格數由 `WorldWidget.fit` 依地點數切換 `res/xml/world_1`～`world_5`；已放上桌面的格數 App 改不了。地點清單是所有工具共用，選哪個地點是每個工具各自記（`Store.tab`）
- 臺灣地點顯示到鄉鎮市區，不要顯示到里
- 畫面上只能出現「目前選到的地點」的地區（`areas` 測試會檢查）：沒選到的標籤只寫名稱，目前位置寫「目前位置」
- 國外與氣象署讀不到時用 `OpenMeteo.java`（代碼 `om:緯度,經度`）；國外城市清單由 `tools/make_cities.py` 產生，譯名用臺灣慣用寫法
- 天氣取自中央氣象署網站頁面，解析在 `Cwa.java`；改完執行 `LC_ALL=C.UTF-8 gradle testReleaseUnitTest`（加 `WC_LIVE=1` 連線測 22 縣市）
- 空氣品質在 `Air.java`：臺灣讀環境部 `airtw.moenv.gov.tw/json/AQI/Taiwan_年月日時.json`（免金鑰），鄉鎮對應測站在 `assets/air.tsv`，由 `tools/make_air.py` 產生（要一分多鐘）；國外用 Open-Meteo。各款寫法用 `Renderer` 的 `air()`、`wet()`，「●」會自動依分級上色；`AirTest` 檢查每一款都看得到
- 簽章檔（.jks）與密碼由使用者保管，絕對不要放進儲存庫
