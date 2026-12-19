# v0.8「庭院攻防」規則草稿

這個資料夾是 v0.8 新規則的草稿，**遊戲本體（`../../index.html`）還沒有換成新規則**。

- `引擎草稿.html`：放了新規則引擎與新電腦對手的遊戲檔。只有 `/*ENGINE-START*/` 到 `/*ENGINE-END*/` 這一段是新的；畫面還是舊的，打開來不能正常玩
- `sim.mjs`：自動對打工具（預設讀 `引擎草稿.html`）
  - `node sim.mjs 50 balance`：同等級互打
  - `node sim.mjs 50 compare`：從 v0.7 規則開始，把新規則一項一項加上去比較
  - `node sim.mjs 50 maps`：每張地圖各打一輪
  - 環境變數：`SEED` 亂數種子、`MAP` 只用某張地圖、`PLAN`／`PLAND` 電腦往後看幾步
- `runv.sh`：同時跑好幾種規則設定（4 個一起跑）

畫面做好後，會把新引擎搬進 `index.html`，並刪掉這個資料夾。
