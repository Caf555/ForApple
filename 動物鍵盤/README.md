# 動物鍵盤（Android 輸入法）

- 規劃與進度：[規劃書.md](規劃書.md)
- 程式：`android/`（原生 Android，Kotlin）

目前完成**第一到四階段**：注音、倉頡（三代、五代、速成）、英數、符號、全／半形切換，以及會跟著按鍵動作的貓、變色龍、章魚、啄木鳥、小雞。

## 安裝到手機

1. 把 APK 檔傳到手機並點開。手機詢問時，允許「安裝不明應用程式」。
2. 打開「動物鍵盤」App，依畫面按第 1 步（在手機中開啟）與第 2 步（切換鍵盤）。
3. 在 App 裡的試打區試用。

## 給維護者

- 製作 APK：在 `android/` 執行 `./gradlew :app:assembleRelease`（需要 JDK 17 以上與 Android SDK 36）。資料夾名稱是中文，Linux 上要先設定 `LC_ALL=C.UTF-8`。
- 測試：`./gradlew :app:testReleaseUnitTest`，同時把各種畫面存成圖片放在 `android/app/build/shots/`。
- 簽章：`android/keystore.properties` 指向金鑰檔（`storeFile`、`storePassword`、`keyAlias`）。兩者都**不可以**放進儲存庫。沒有金鑰時做出來的 APK 未簽章，不能安裝。
- 結構：`core/` 是輸入邏輯（不依賴 Android），`zhuyin/` 是注音引擎、`cangjie/` 是倉頡引擎（同樣不依賴 Android，共同介面是 `zhuyin/Typer.kt`），`KeyboardView` 畫按鍵與處理觸控，`CandidateView` 是候選字列，`animal/` 是動物與特效。新增動物請實作 `animal/Animal.kt` 的介面。
- 注音詞庫：`字庫工具/build_zhuyin.py` 會產生 `assets/zhuyin.bin`。要補口語讀音，改檔案裡的 `SPOKEN` 表後重跑。音節編碼必須和 `zhuyin/Syllable.kt` 一致。
- 選字準確度：`ZhuyinTest` 的「整句選字準確度」會列出選錯的句子，改引擎或詞庫後請比較前後數字。
- 倉頡碼表：`字庫工具/build_cangjie.py` 會產生 `assets/cangjie.bin`。編碼格式必須和 `cangjie/CangjieTable.kt` 一致。
- 新增動物：繼承 `animal/Toon.kt`（伸縮部位、視線、冒汗、打呼等共用動作），再加進同檔案的 `Species` 清單最後面，設定頁與工具列就會自動出現。`AnimalTest` 會檢查每隻動物是否都碰得到所有按鍵、密碼欄位是否完全不動。
