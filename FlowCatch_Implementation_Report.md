# FlowCatch 數位賦能與資訊平權排程器 實作報告

**專案名稱**：FlowCatch — 數位賦能與資訊平權排程器（基於 Android 本機通知語意監聽之低干擾待辦與行程系統）  
**學校與團隊**：國立嘉義大學 資訊管理學系 第十組（蔡秉桓、王妤安、趙睿誠、王雋棨、歐怡岑、羅佑珊）  
**USR 方向**：數位賦能與資訊平權（呼應 SDG 3 健康與福祉、SDG 10 減少不平等）  
**標的 Persona**：
- **Persona A — 陳子軒**（21 歲，嘉大行銷與觀光系大三、文化路餐飲打工族與系學會幹部）
- **Persona B — 林秀琴**（64 歲，退休行政人員、嘉義西區社區據點志工組長與高齡母親照顧者）

**開發平台**：Android Native（Kotlin JVM 11、Material Design 3 `1.14.0`、ViewBinding、Google ML Kit 中文離線 OCR `16.0.1`、原生 `NotificationListenerService` / `CalendarContract` / `AlarmManager` / `AppWidgetProvider`）

---

## 📖 1. 專案背景與隱性需求轉折

透過三輪 AI 模擬深度訪談（共摘錄 15 句代表性原話），專案從初期「全自動接管手機通知」的假設，轉向打造一個**不增加焦慮、可控且守住隱私的緩衝區**，回應四大核心痛點與隱性需求：

1. **掌控感優先於全自動**：兩位受訪者皆對讀取所有 App（特別是網銀、健保快易通與私人對話）高度戒備，且害怕誤判閒聊塞爆行事曆。因此系統採**預設全關來源白名單**＋**安靜待確認收件匣（Inbox）**＋**純本機零上傳**。
2. **緊急兜底的安全感**：照顧者（林秀琴）明確反對將其他 App 靜音，深怕漏接家人無時間標記的突發急事。系統**絕不修改或關閉**任何外部 App 的通知聲音與震動。
3. **情緒減壓與自我效能感**：解決大學生滑掉通知或截圖後忘記處理的焦慮，以及長輩因早安圖洗版差點忘記慢性處方箋領藥的挫折感。
4. **零學習成本的放鬆體驗**：適應「騎車停紅燈瞄一眼」與「老花眼不想反覆滑動」的真實生理限制，提供三段全域字體縮放、大尺寸按鈕、離線截圖 OCR 與桌面待辦小工具。

**可驗證社會影響成效指標**：以「**重要行程遺漏率下降幅度**」與「**跨 App 排程登錄耗時縮減**」作為校園與社區實測之可驗證指標。

---

## 🛠️ 2. 系統三層式架構與技術整合

```text
[ 外部通訊通知 ]                [ 手動貼上 / 相簿截圖 / 系統分享 ACTION_SEND ]
       │                                          │
       ▼                                          ▼
[ FlowCatchNotificationService ]        [ ScreenshotOcrHelper (ML Kit 中文離線) ]
  └─ 讀取前檢核白名單＋群組摘要／常駐過濾       │
       │                                          │
       ▼                                          │
[ 關鍵字規則過濾（優先置頂 / 排除黑名單 / 僅收） ]   │
       │                                          │
       ▼                                          │
[ Message Debounce 同發送者防抖合併＋多層去重 ]     │
       └────────────────────┬─────────────────────┘
                            ▼
         [ NlpTemporalParser (本機中/英時間解析＋雜訊過濾＋五大分類) ]
           ├── 廣告促銷 / 早安圖洗版 / 日常閒聊 / 問句確認 ──▶ 自動略過
           └── 有效行程事件 ──▶ [ TaskRepository ] ◀──▶ [ AndroidLocalTaskStore ]
                                     │                 (flowcatch_tasks.json 原子寫檔)
           ┌─────────────────────────┼──────────────────────────┐
           ▼                         ▼                          ▼
 [ 安靜待確認清單 (Inbox) ]  [ 每日單次彙整提醒 ]        [ 桌面待辦小工具 Widget ]
  ├── 加入日曆 (Calendar)     (AlarmManager + 開機重排)  (TodoWidgetProvider)
  ├── 轉待辦 ──▶ [ 待辦清單（分類篩選 / 家人分享 / 番茄鐘）]
  └── 略過          └── 勾選完成 ──▶ [ 已完成頁（可還原或清空）]
```

---

## 📂 3. 程式碼模組與元件說明

| 模組分類 | 檔案路徑 | 功能描述 |
| :--- | :--- | :--- |
| **應用入口與字體基底** | `app/src/main/java/com/example/finalproject/FlowCatchApplication.kt` | 程序啟動或系統重啟時自動載入本機任務、番茄鐘設定與重排每日彙整鬧鐘 |
| | `app/src/main/java/com/example/finalproject/BaseFontScaleActivity.kt` | 套用三段式全域字體縮放（標準 `1.0x`、大字 `1.18x`、特大長輩友善 `1.35x`） |
| **資料模型** | `app/src/main/java/com/example/finalproject/model/TaskEvent.kt` | 結構化任務事件模型（含分類、優先置頂標記、原話、備註、完成時間與累計專注秒數） |
| | `app/src/main/java/com/example/finalproject/model/TaskCategory.kt` | 五大自動分類列舉（`WORK` 打工排班、`STUDY` 學業專題、`MEDICAL` 醫療領藥、`COMMUNITY` 社區志工、`ERRAND` 生活取貨、`GENERAL` 一般） |
| | `app/src/main/java/com/example/finalproject/model/TaskStatus.kt` | 任務狀態列舉（`PENDING`、`CALENDAR_ADDED`、`TODO_SAVED`、`IGNORED`） |
| | `app/src/main/java/com/example/finalproject/model/AppWhitelistItem.kt` | 動態探索與精選 App 白名單項目模型（預設 `isEnabled = false`） |
| | `app/src/main/java/com/example/finalproject/model/SenderFilterRule.kt` | 三模式過濾規則模型（優先標記置頂、排除黑名單、僅收發送者） |
| **本機語意與過濾引擎** | `app/src/main/java/com/example/finalproject/parser/NlpTemporalParser.kt` | 純 On-Device 中／英文時間日期推算（含「15號前領藥」、「明天晚上6點半」等台灣口語）、早安圖／廣告／閒聊／問句過濾與自動分類 |
| **背景監聽與資料持久化** | `app/src/main/java/com/example/finalproject/service/FlowCatchNotificationService.kt` | 繼承 `NotificationListenerService`，排除系統／自家通知與群組摘要（`FLAG_GROUP_SUMMARY`）／常駐通知，於讀取 `extras` 前即檢核白名單並補全截斷內文 |
| | `app/src/main/java/com/example/finalproject/repository/TaskRepository.kt` | 執行緒安全防抖合併、多層通知與待確認任務去重、動態 App 白名單、規則過濾、優先置頂排序與狀態同步 |
| | `app/src/main/java/com/example/finalproject/repository/LocalTaskStore.kt` | 採暫存檔置換的原子寫檔機制保存 `flowcatch_tasks.json`，並以私有 `SharedPreferences` 儲存設定 |
| | `app/src/main/java/com/example/finalproject/repository/TaskJsonCodec.kt` | 純 Kotlin 實作任務 JSON 編解碼，無額外第三方套件依賴 |
| **離線 OCR、分享與日曆** | `app/src/main/java/com/example/finalproject/util/ScreenshotOcrHelper.kt` | 整合 Google ML Kit 中文離線辨識（`text-recognition-chinese 16.0.1`），本機萃取對話／領藥截圖文字 |
| | `app/src/main/java/com/example/finalproject/util/TaskShareHelper.kt` | 一鍵產生清晰易讀的行程摘要分享給家人（LINE／簡訊） |
| | `app/src/main/java/com/example/finalproject/util/CalendarHelper.kt` | 動態查詢 `CalendarContract.Calendars` 優先寫入可寫入之 Google 主日曆並帶入任務備註；無可用日曆帳號時彈窗引導且不誤標狀態；未授權時安全降級為 `Intent.ACTION_INSERT` 預填畫面 |
| **每日彙整與番茄鐘** | `app/src/main/java/com/example/finalproject/util/DailyDigestScheduler.kt` | `AlarmManager` 每日單次彙整排程（支援 Android 12+ 精準鬧鐘權限引導與 `setWindow` 短視窗降級） |
| | `app/src/main/java/com/example/finalproject/receiver/DailyDigestReceiver.kt` | 處理每日彙整觸發（待確認為空時絕不打擾）、開機（`BOOT_COMPLETED`）與系統改時自動重排 |
| | `app/src/main/java/com/example/finalproject/util/PomodoroTimerManager.kt` | 彈性番茄鐘狀態機，支援自訂工作／休息分鐘、延長 5 分鐘與累計專注時間 |
| | `app/src/main/java/com/example/finalproject/util/NotificationHelper.kt` | 每日彙整提醒通知與系統狀態列番茄鐘即時倒數通知 |
| | `app/src/main/java/com/example/finalproject/receiver/NotificationActionReceiver.kt` | 處理通知操作廣播（加入日曆、轉待辦、略過、番茄鐘暫停／繼續／延長／休息／結束） |
| **桌面小工具（Widget）** | `app/src/main/java/com/example/finalproject/widget/TodoWidgetProvider.kt` | 「FlowCatch 待辦清單」桌面小工具，免開 App 即時檢視、一鍵勾選完成與待確認徽章直達 |
| | `app/src/main/java/com/example/finalproject/widget/TodoWidgetService.kt` | 小工具待辦清單資料配接服務（`RemoteViewsService`） |
| **UI 介面與配接器** | `app/src/main/java/com/example/finalproject/MainActivity.kt` | 四分頁主畫面（待確認、模擬沙盒、待辦清單、已完成）、授權前隱私視窗、手動／OCR／系統分享匯入 |
| | `app/src/main/java/com/example/finalproject/SettingsActivity.kt` | 獨立設定頁（動態白名單搜尋與摺疊管理、三模式關鍵字規則、每日彙整、三段字體大小、番茄鐘） |
| | `app/src/main/java/com/example/finalproject/TaskDetailActivity.kt` | 任務詳細設定頁（名稱、日期時間、分類標籤、備註、寫入日曆、分享給家人、刪除） |

---

## ✨ 4. 對應 MoSCoW 與 USR 規範之實作成果

### Must Have（核心閉環與權限信任）
- **預設全關來源白名單與授權前隱私確認**：全程不宣告 `INTERNET` 權限；未勾選 App（如網銀、健保快易通）於讀取通知內容前即阻擋；不更動外部 App 音效與震動。
- **本機端時間語意解析與安靜待確認清單（Inbox）**：自動解析日期、時間與標題並安靜彙整於待確認分頁，提供一鍵「加入日曆」、「轉待辦」或「略過」。

### Should Have（留存率與無障礙體驗）
- **多層雜訊過濾與三模式關鍵字規則**：自動過濾早安圖洗版、廣告特賣、日常閒聊與疑問句；支援自訂「優先標記（重要置頂）」、「排除黑名單」與「僅收發送者」。
- **老花友善無障礙 UI**：Bright Minimalist Grid 高對比卡片、三段全域字體縮放（`1.0x` / `1.18x` / `1.35x`）與 `44dp` 防誤觸操作按鈕。
- **每日單次彙整提醒**：自訂時段於仍有待確認事項時發送一次溫和提醒，並提供「立即測試」預覽與開機自動重排。

### Could Have（加分輔助生態）
- **手動貼上、離線截圖 OCR 與系統分享匯入**：整合 Google ML Kit 中文離線 OCR 與 `ACTION_SEND`，相簿截圖或複製訊息皆可離線萃取匯入。
- **五大自動分類與家人行程分享**：一鍵分類篩選待辦，並可將回診／領藥等行程轉為易讀摘要傳送給家人。
- **彈性番茄鐘與桌面待辦小工具（Widget）**：協助專注執行並支援免開 App 直接於桌面檢視與勾選完成。

---

## 🛡️ 5. 例外狀況處理與系統穩定性設計

1. **未授權或白名單全關防呆**：主頁頂部持續提供授權引導與隱私承諾視窗；白名單全關時於空狀態與模擬沙盒引導開啟。
2. **實機重複通知與並發防護**：於 `FlowCatchNotificationService` 排除群組摘要（`FLAG_GROUP_SUMMARY`）與常駐通知，並於 `TaskRepository` 以 `debounceLock` 同步保護防抖緩衝，結合近期通知指紋（含發送者前綴比對）與既有任務去重，避免通訊 App 更新頭像或群組通知導致一則訊息重複建卡。
3. **Google 日曆動態選擇與降級保護**：不再寫死 `CALENDAR_ID = 1`，改動態查詢 `CalendarContract.Calendars` 優先寫入可寫入之 Google 主日曆並附加備註；若裝置尚未登入／同步任何可寫入日曆，主動彈窗引導開啟 Google 日曆並保留原狀態（不誤標已加入）；未授權日曆權限時則自動降級為 `Intent.ACTION_INSERT` 預填畫面。
4. **Android 12+ 精準鬧鐘與重開機保護**：未授權精準鬧鐘時降級為 1 分鐘短視窗排程（`setWindow`），並監聽 `BOOT_COMPLETED`、`TIME_SET`、`TIMEZONE_CHANGED` 自動重排。
5. **離線 OCR 與原子寫檔持久保護**：截圖無清晰文字時安全引導重選或手動貼上；文字無明確時間時仍保留至待確認清單供微調；所有資料採暫存檔置換之原子寫檔，防止程序回收遺失資料。

---

## 🧪 6. 單元測試覆蓋

專案包含 8 份 JUnit 單元測試套件（共 **44 項測試**），完整覆蓋核心需求與實機穩定性防護：
- `NlpTemporalParserTest.kt`（13 項）：中／英文相對與絕對時間解析、問句與雜訊過濾。
- `TaskRepositoryP0Test.kt`（5 項）：預設全關白名單、安靜入庫、原子化本機持久化與重啟還原。
- `P1FeaturesTest.kt`（7 項）：早安圖／廣告過濾、優先置頂／排除／僅收規則與每日彙整邏輯。
- `P2FeaturesTest.kt`（3 項）：五大自動分類、手動／OCR 降級匯入與家人分享格式。
- `PomodoroSettingsTest.kt`（6 項）：番茄鐘時間驗證、格式化與延長計時邏輯。
- `CalendarHelperTest.kt`（3 項）：Google 主日曆優先選擇、唯讀日曆過濾與事件描述（含備註）組裝。
- `NotificationDedupTest.kt`（6 項）：群組摘要／常駐通知旗標過濾、截斷內文補全、同通知重發與跨發送者前綴去重、略過後不重覆建卡與同發送者不同訊息保留。
- `ExampleUnitTest.kt`（1 項）：基礎驗證測試。

執行指令：
```bash
./gradlew :app:testDebugUnitTest
```
