# FlowCatch ⚡

**數位賦能與資訊平權排程器 —— 基於 Android 本機通知語意監聽之低干擾待辦與行程助理**

FlowCatch 為國立嘉義大學資訊管理學系第十組期末專題，聚焦校園、在地社區與高齡族群（呼應 **SDG 3**、**SDG 10**），專為同時兼顧學業／打工的大學生（陳子軒）與有老花眼、注重隱私與急事不漏接的活躍初老族／照顧者（林秀琴）設計。

本系統**全程不宣告網路權限、100% 手機本機離線處理**，採「**預設全關來源白名單**」與「**安靜待確認收件匣（Inbox）**」模式，絕不修改或靜音其他 App 原有的通知音效與震動；協助使用者於空檔一鍵將散落於通訊軟體中的日期與死線寫入系統日曆或待辦清單，並整合離線截圖 OCR、每日單次彙整提醒、長輩友善字體縮放、彈性番茄鐘與桌面待辦小工具。

---

## ✨ 核心功能特色

### 1. 預設全關來源白名單與隱私保護（US2）
- 首次授權通知存取前主動顯示**白話文隱私承諾視窗**，消弭對網銀、健保快易通與私人對話被讀取的疑慮。
- 內建常用 App 清單（LINE、Discord、Gmail、Instagram、簡訊、蝦皮購物），並透過 `<queries>` 動態探索手機其他已安裝 App；**所有 App 預設全關**，未勾選者在讀取通知內文（`extras`）前即直接略過。
- **絕不修改或關閉**任何外部 App 的通知音效與震動，確保家人突發急事（即使未標註時間）絕不漏接。

### 2. 純 On-Device 中／英文 Temporal NLP、雜訊過濾與自動分類（US1 / US3）
- **100% 本機端解析**：不需連網、不上傳對話內容。
- **防抖自動合併與多層去重**：同發送者短時間內拆成多則傳送的訊息會先於執行緒安全的緩衝區合併再解析；同時自動濾除 Android 群組摘要通知（`FLAG_GROUP_SUMMARY`）、常駐通知、App 載入頭像重發與帶發送者前綴的重複通知，避免一則真實訊息被重複建立成多筆待確認項目。
- **中／英文口語時間推算**：支援相對日（`今天`、`明天`、`後天`、`下週三`、`下禮拜五`）、指定日期（`15號前`、`10/15`、`2026/12/25`）、時段／時刻（`一早`、`中午`、`下午`、`下班前`、`晚上6點半`）與英文格式（`today`、`tomorrow`、`next Friday`、`Dec 25`、`3:30 PM`、`EOD` 等）。
- **多層雜訊過濾**：自動剔除早安圖／長輩問候洗版、廣告促銷推播、日常閒聊與中／英文疑問確認句；並支援自訂三種規則：**優先標記（標註「重要」並自動置頂）**、**排除黑名單**與**僅收發送者**。
- **五大自動分類標籤**：自動歸類為**打工排班**、**學業專題**、**醫療領藥**、**社區志工**、**生活取貨**（及一般分類）。

### 3. 安靜待確認收件匣（Inbox）與多入口離線匯入（US1 / Could）
- 解析成功之事件**不主動跳出懸浮彈窗或額外震動**，安靜收納於主頁「待確認」分頁。
- 卡片採**明亮極簡方格美學（Bright Minimalist Grid）**與 `44dp` 防誤觸操作鈕，使用者於空檔可一鍵選擇 **加入日曆**（動態查詢 `CalendarContract.Calendars` 優先寫入可寫入的 Google 主日曆並帶入任務備註；若未登入／未同步日曆帳號則主動提示引導並保留任務狀態；未授權時安全降級為 `Intent.ACTION_INSERT` 預填畫面）、**轉待辦** 或 **略過**。
- **手動貼上／離線截圖 OCR／系統分享匯入**：點擊頂欄「**＋ 匯入**」可貼上文字或挑選對話／掛號領藥截圖，呼叫 **Google ML Kit 中文離線 OCR** 於本機萃取文字；亦可於相簿或通訊軟體直接「分享 → FlowCatch」自動匯入。

### 4. 待辦分類篩選、家人分享、每日彙整、長輩大字體、番茄鐘與桌面小工具
- 主頁分為四個分頁：**待確認**、**模擬沙盒**、**待辦清單**、**已完成**。
- **分類篩選與家人分享**：待辦頁支援單列分類篩選；點擊任務卡片進入「任務詳細設定」可微調名稱、到期日時間、分類與備註，或點選**「分享給家人」**一鍵產生易讀行程文字傳送至 LINE／簡訊。
- **每日單次彙整提醒**：於設定頁自訂時段（如睡前 `21:00`，附「立即測試」），僅在仍有未處理待確認項目時發送一次溫和提醒；支援 Android 12+ 精準鬧鐘授權引導／自動降級（`setWindow`）與開機／改時自動重排。
- **三段式全域字體縮放（老花友善）**：設定頁一鍵切換**標準（1.0x）**、**大字（1.18x）**、**特大（長輩 1.35x）**，全站介面即時等比放大。
- **彈性番茄鐘**：支援自訂工作與休息時間、延長 5 分鐘、響鈴／震動開關，並於系統狀態列即時顯示倒數與累計專注時間。
- **桌面待辦清單 Widget**：長按桌面即可新增「FlowCatch 待辦清單」小工具，免開啟 App 即可檢視待辦、直接勾選完成，或點擊待確認徽章直達整理。

---

## 🏗️ 系統三層式架構

```text
[ 外部通訊通知 ]            [ 手動貼上 / 相簿截圖 / 系統分享 ]
        │                                  │
        ▼                                  ▼
[ FlowCatchNotificationService ]   [ ScreenshotOcrHelper (ML Kit 中文離線 OCR) ]
  └─ 預設全關白名單＋群組摘要／常駐過濾     │
        │                                  │
        ▼                                  │
[ 規則過濾（優先置頂 / 排除 / 僅收） ]        │
        │                                  │
        ▼                                  │
[ Message Debounce 防抖合併＋多層去重 ]      │
        └────────────────┬─────────────────┘
                         ▼
        [ NlpTemporalParser (本機中/英解析＋雜訊過濾＋自動分類) ]
          ├── 廣告 / 早安圖 / 閒聊 / 問句 ──▶ 自動過濾略過
          └── 有效行程事件 ──▶ [ TaskRepository ] ◀──▶ [ LocalTaskStore (flowcatch_tasks.json 原子寫檔) ]
                                    │
          ┌─────────────────────────┼──────────────────────────┐
          ▼                         ▼                          ▼
 [ 安靜待確認收件匣 ]      [ 每日單次彙整提醒 ]        [ 桌面待辦小工具 Widget ]
  ├── 加入日曆 (Calendar)    (DailyDigestScheduler)     (TodoWidgetProvider)
  ├── 轉待辦 ──▶ [ 待辦清單 (分類篩選 / 家人分享 / 任務詳細設定 / 番茄鐘) ]
  └── 略過          └── 勾選完成 ──▶ [ 已完成頁（可還原或清空）]
```

---

## 📂 專案結構

| 模組 | 檔案路徑 | 說明 |
| :--- | :--- | :--- |
| **應用程式入口與基底** | `app/src/main/java/com/example/finalproject/FlowCatchApplication.kt` | 啟動時載入本機任務、初始化番茄鐘與重排每日彙整鬧鐘 |
| | `app/src/main/java/com/example/finalproject/BaseFontScaleActivity.kt` | 全域三段式字體縮放（`1.0x` / `1.18x` / `1.35x`）基底 Activity |
| **主畫面與頁面** | `app/src/main/java/com/example/finalproject/MainActivity.kt` | 四分頁主介面、授權前隱私視窗、手動／截圖 OCR 與 `ACTION_SEND` 匯入、分類篩選 |
| | `app/src/main/java/com/example/finalproject/SettingsActivity.kt` | 獨立設定頁（動態 App 白名單、三種關鍵字規則、每日彙整提醒、字體大小、番茄鐘設定） |
| | `app/src/main/java/com/example/finalproject/TaskDetailActivity.kt` | 任務詳細設定頁（編輯名稱／時間／分類／備註、寫入日曆、分享給家人、刪除） |
| **語意解析引擎** | `app/src/main/java/com/example/finalproject/parser/NlpTemporalParser.kt` | 本機中／英文時間日期解析、廣告／早安圖／閒聊／問句過濾與五大分類引擎 |
| **背景監聽與資料層** | `app/src/main/java/com/example/finalproject/service/FlowCatchNotificationService.kt` | `NotificationListenerService`，嚴格於讀取內文前執行預設全關白名單把關，並過濾 `FLAG_GROUP_SUMMARY`／常駐通知與補全截斷文字 |
| | `app/src/main/java/com/example/finalproject/repository/TaskRepository.kt` | 執行緒安全防抖緩衝、多層通知與任務去重、白名單／過濾規則管理、優先置頂排序與任務狀態管理 |
| | `app/src/main/java/com/example/finalproject/repository/LocalTaskStore.kt` | 純本機原子寫檔（`flowcatch_tasks.json`）與 `SharedPreferences` 持久化儲存 |
| | `app/src/main/java/com/example/finalproject/repository/TaskJsonCodec.kt` | 純 Kotlin JSON 序列化／反序列化編解碼器 |
| **離線 OCR、分享與日曆** | `app/src/main/java/com/example/finalproject/util/ScreenshotOcrHelper.kt` | Google ML Kit 中文離線截圖文字辨識輔助類別 |
| | `app/src/main/java/com/example/finalproject/util/TaskShareHelper.kt` | 產生高可讀性行程摘要並透過系統分享給家人（LINE／簡訊） |
| | `app/src/main/java/com/example/finalproject/util/CalendarHelper.kt` | 動態查詢可寫入之 Google 主日曆並透過 `CalendarContract.Events` 寫入（含備註）；無可用帳號時引導登入、無權限時降級 `ACTION_INSERT` |
| **每日彙整、番茄鐘與通知** | `app/src/main/java/com/example/finalproject/util/DailyDigestScheduler.kt` | `AlarmManager` 每日單次彙整排程（含 Android 12+ 權限檢查與短視窗降級） |
| | `app/src/main/java/com/example/finalproject/receiver/DailyDigestReceiver.kt` | 接收每日彙整鬧鐘、開機完成（`BOOT_COMPLETED`）與系統改時重排廣播 |
| | `app/src/main/java/com/example/finalproject/util/PomodoroTimerManager.kt` | 彈性番茄鐘狀態機（`IDLE` / `RUNNING` / `PAUSED` / `WORK_FINISHED_PROMPT`） |
| | `app/src/main/java/com/example/finalproject/util/PomodoroAlertHelper.kt` | 番茄鐘響鈴與震動提醒控制 |
| | `app/src/main/java/com/example/finalproject/util/NotificationHelper.kt` | 每日彙整通知、番茄鐘狀態列計時通知與延長選擇通知 |
| | `app/src/main/java/com/example/finalproject/receiver/NotificationActionReceiver.kt` | 處理通知列按鈕廣播（加入日曆、轉待辦、略過、番茄鐘控制） |
| | `app/src/main/java/com/example/finalproject/util/DisplayPreferences.kt` | 三段全域字體縮放偏好管理 |
| | `app/src/main/java/com/example/finalproject/util/NotificationPermissionHelper.kt` | 通知存取權限檢查與設定頁跳轉 |
| | `app/src/main/java/com/example/finalproject/util/SampleData.kt` | 內建 8 組涵蓋陳子軒、林秀琴與雜訊過濾之模擬沙盒測試情境 |
| **桌面小工具（Widget）** | `app/src/main/java/com/example/finalproject/widget/TodoWidgetProvider.kt` | 桌面待辦清單 AppWidget（即時檢視、一鍵勾選完成、待確認徽章跳轉） |
| | `app/src/main/java/com/example/finalproject/widget/TodoWidgetService.kt` | 桌面小工具清單項目 `RemoteViewsService` |
| **介面配接器與資料模型** | `app/src/main/java/com/example/finalproject/ui/` | `TaskCardAdapter`、`TodoTaskAdapter`、`WhitelistAdapter` |
| | `app/src/main/java/com/example/finalproject/model/` | `TaskEvent`、`TaskStatus`、`TaskCategory`、`AppWhitelistItem`、`SenderFilterRule` |
| **單元測試（44 項）** | `app/src/test/java/com/example/finalproject/` | `NlpTemporalParserTest`、`TaskRepositoryP0Test`、`P1FeaturesTest`、`P2FeaturesTest`、`PomodoroSettingsTest`、`CalendarHelperTest`、`NotificationDedupTest`、`ExampleUnitTest` |

---

## 🛠️ 開發環境與建置

- **語言與介面**：Kotlin（JVM Target 11）、Android XML Layout + ViewBinding、Material Components (`1.14.0`)
- **端側辨識**：Google ML Kit Chinese Text Recognition (`16.0.1`)，無需連網權限
- **Android SDK**：`compileSdk 37` / `targetSdk 37` / `minSdk 24`
- **Gradle / AGP**：Gradle `9.6.0` / AGP `9.5.3`

### 建置與執行測試
```bash
# 建置 Debug APK
./gradlew :app:assembleDebug

# 執行本機單元測試（共 44 項測試）
./gradlew :app:testDebugUnitTest
```

---

## 🚀 快速體驗方式

1. 以 Android Studio 開啟本專案並部署至 Android 裝置或模擬器。
2. 如需攔截真實通知：
   - 點擊主頁右上角 **「授權監聽」**，檢視隱私承諾視窗後前往系統授權。
   - 點擊右上角 **齒輪圖示** 進入「設定」→「監聽 App 白名單」，手動勾選欲監聽之通訊軟體（預設全關）。
3. 若想快速驗證所有情境，直接切換至 **「模擬沙盒」** 分頁，點選內建 8 組情境（陳子軒打工調班／專題死線、林秀琴領藥／據點停課／嘉基回診、早安圖／廣告特賣／問句自動過濾），或點擊頂欄 **「＋ 匯入」** 體驗手動貼上與離線截圖 OCR 匯入。
