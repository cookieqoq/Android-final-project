# FlowCatch ⚡

**基於 Android 通知語意監聽之零手動行程、待辦與番茄鐘專注系統**

FlowCatch 專為需要同時跨多個通訊平台協作的使用者（如自由接案者與專案工作者）設計。系統於裝置本機端背景監聽 **LINE、Gmail、Instagram** 通知，自動抽取中／英文口語死線與任務標題，排除問句與日常閒聊，透過極簡方格懸浮通知一鍵寫入 Google 日曆或轉入待辦清單，並整合系統狀態列番茄鐘計時器協助專注執行。

---

## ✨ 核心功能特色

### 1. 跨平台通知監聽與雙層過濾
- 支援監聽 **LINE**（`jp.naver.line.android`）、**Gmail**（`com.google.android.gm`）與 **Instagram**（`com.instagram.android`）。
- 內建連續訊息防抖（Debounce）自動合併機制，將同發送者拆成多則傳送的訊息合併後再解析。
- 主頁右上角以精簡狀態小方點提示通知監聽服務是否啟用；尚未授權時自動切換為「授權監聽」跳轉按鈕。
- 透過主頁右上角**齒輪按鈕**進入獨立設定頁管理 App 白名單與發送者關鍵字過濾規則。

### 2. 純 On-Device 中／英文 Temporal NLP 與問句過濾
- **100% 本機端解析**：不需連網或上傳對話內容，兼顧隱私與即時性。
- **中文時間解析**：支援相對日（`今天`、`明天`、`後天`、`下週三`、`下禮拜五`）、指定日期（`10/15`、`10月15日`）與時段／時刻（`一早`、`中午`、`下午`、`下班前`、`三點半`、`15:00`）。
- **英文時間解析**：支援 `today`、`tonight`、`tomorrow`、`day after tomorrow`、`(next/this) Monday–Sunday`、`Dec 25`、`3:30 PM`、`10am`、`noon`、`EOD` 等格式，並自動清理英文時間片語與稱呼詞。
- **問句與確認語句自動排除**：自動過濾含 `?`/`？` 或中／英文疑問確認句型（如「明天下午三點可以開會嗎」「這週五有空嗎」「Can we meet tomorrow at 3pm」「Are you free next Friday」），以及無時間資訊的日常閒聊。

### 3. 明亮極簡方格美學與微確認系統通知
- 全站介面採用**明亮極簡方格風格**（柔和霧白畫布、純白平面卡片、`2dp` 銳利方角、`1dp` 細格線）。
- 捕獲到有效任務時，於系統上方彈出極簡方格樣式的懸浮確認通知（`DecoratedCustomViewStyle` + `RemoteViews`），不需打開 App 即可一鍵選擇 **加入日曆**、**轉為待辦** 或 **略過**。

### 4. 獨立「待辦清單」與「已完成」分頁 ＋ 任務詳細設定
- 主頁分為四個簡潔分頁：**待確認**、**模擬沙盒**、**待辦清單**、**已完成**。
- **待辦清單**：以 To-Do List 形式呈現所有已排定行程（含已加日曆與轉待辦），點擊左側勾選框即可完成並移至「已完成」頁；點擊任務卡片則進入**任務詳細設定頁**，可修改任務名稱、到期日與時間（日期／時間選擇器）及**備註**（備註會以小字顯示於待辦項目下方）。
- **已完成**：獨立檢視所有已完成紀錄，支援取消勾選還原或**一鍵清空紀錄**。

### 5. 系統狀態列番茄鐘（三步驟計時、延長機制與提醒開關）
- 每個待辦任務右側提供 **開始 → 暫停 → 結束** 三步驟控制，開始按鈕左側即時顯示該任務的**累計工作時間**（`MM:SS` / `H:MM:SS`）。
- **系統狀態列小計時器**：透過 Android Live Updates（`POST_PROMOTED_NOTIFICATIONS`、`setRequestPromotedOngoing`、`setShortCriticalText` 與原生倒數 Chronometer）於系統頂部狀態列顯示即時倒數；**暫停時不關閉上方通知並顯示「暫停」**，僅在點擊「結束」或完成整輪休息時才關閉通知。
- **工作時間到延長選擇**：當工作階段倒數結束時，觸發響鈴與震動，同時於系統通知與 App 前景彈出選擇：**開始休息** 或 **再五分鐘**（延長 5 分鐘且繼續計入累計工作時間）。
- **番茄鐘設定頁**：可自訂**工作分鐘數**與**休息分鐘數**（強制驗證工作時間不可小於休息時間），並可獨立開關進入休息／休息結束時的**提示響鈴**與**震動提醒**。

---

## 🏗️ 系統架構流程

```text
[ LINE / Gmail / Instagram 通知 ]
                │
                ▼
 [ FlowCatchNotificationService ] ── 排除自家與系統通知
                │
                ▼
 [ App 白名單 & 發送者關鍵字過濾 ]
                │
                ▼
    [ Message Debounce 緩衝區 ]
                │
                ▼
    [ NlpTemporalParser (中/英) ]
      ├── 疑問 / 確認語句 ──▶ 自動過濾略過
      ├── 無有效時間資訊 ──▶ 自動過濾略過
      └── 有效任務事件 ──▶ [ TaskRepository ]
                              │
                              ▼
             [ 極簡方格懸浮微確認通知 ]
              ├── 加入日曆 (CalendarContract)
              ├── 轉為待辦 ──▶ [ 待辦清單 To-Do List ]
              └── 略過             ├── 點擊卡片 ──▶ 任務詳細設定（名稱 / 到期日 / 備註）
                                   ├── 勾選完成 ──▶ [ 已完成頁（可一鍵清空）]
                                   └── 開始計時 ──▶ [ 狀態列番茄鐘（開始 / 暫停 / 延長+5分 / 休息 / 結束）]
```

---

## 📂 專案結構

| 模組 | 檔案路徑 | 說明 |
| :--- | :--- | :--- |
| **主畫面與頁面** | `app/src/main/java/com/example/finalproject/MainActivity.kt` | 四分頁主介面（待確認、模擬沙盒、待辦清單、已完成）、權限狀態小點與番茄鐘延長對話框 |
| | `app/src/main/java/com/example/finalproject/SettingsActivity.kt` | 獨立設定頁（番茄鐘時間與響鈴／震動開關、App 白名單、發送者過濾） |
| | `app/src/main/java/com/example/finalproject/TaskDetailActivity.kt` | 任務詳細設定頁（編輯名稱、到期日／時間、備註、寫入日曆、刪除） |
| **語意解析引擎** | `app/src/main/java/com/example/finalproject/parser/NlpTemporalParser.kt` | 本機端中／英文時間日期解析、標題清理與問句／確認句過濾 |
| **背景監聽與倉儲** | `app/src/main/java/com/example/finalproject/service/FlowCatchNotificationService.kt` | `NotificationListenerService`，監聽 LINE / Gmail / Instagram 通知 |
| | `app/src/main/java/com/example/finalproject/repository/TaskRepository.kt` | 防抖緩衝、白名單與發送者規則管理、待辦與已完成清單狀態管理 |
| **番茄鐘與通知** | `app/src/main/java/com/example/finalproject/util/PomodoroTimerManager.kt` | 番茄鐘狀態機（`IDLE` / `RUNNING` / `PAUSED` / `WORK_FINISHED_PROMPT`）、設定驗證與持久化 |
| | `app/src/main/java/com/example/finalproject/util/PomodoroAlertHelper.kt` | 依開關觸發系統提示響鈴與震動 |
| | `app/src/main/java/com/example/finalproject/util/NotificationHelper.kt` | 極簡方格微確認通知、Android 狀態列小計時器通知與延長選擇通知 |
| | `app/src/main/java/com/example/finalproject/receiver/NotificationActionReceiver.kt` | 處理通知列按鈕廣播（加入日曆、轉待辦、略過、暫停、繼續、開始休息、再五分鐘、結束） |
| **日曆與範例** | `app/src/main/java/com/example/finalproject/util/CalendarHelper.kt` | 透過 `CalendarContract` 寫入系統／Google 日曆 |
| | `app/src/main/java/com/example/finalproject/util/SampleData.kt` | 內建 7 組中／英文與問句過濾模擬沙盒測試情境 |
| **介面配接器** | `app/src/main/java/com/example/finalproject/ui/TaskCardAdapter.kt` | 待確認微確認卡片配接器 |
| | `app/src/main/java/com/example/finalproject/ui/TodoTaskAdapter.kt` | 待辦清單／已完成配接器（勾選框、備註小字、累計時間與三步驟番茄鐘控制） |
| | `app/src/main/java/com/example/finalproject/ui/WhitelistAdapter.kt` | App 白名單開關配接器 |
| **資料模型** | `app/src/main/java/com/example/finalproject/model/` | `TaskEvent`, `TaskStatus`, `AppWhitelistItem`, `SenderFilterRule` |
| **單元測試** | `app/src/test/java/com/example/finalproject/NlpTemporalParserTest.kt` | 中／英文時間語意解析與問句過濾測試 |
| | `app/src/test/java/com/example/finalproject/PomodoroSettingsTest.kt` | 番茄鐘工作／休息時間驗證與格式化測試 |

---

## 🛠️ 開發環境與建置

- **語言與工具**：Kotlin、Android ViewBinding、Material Components (Material 3)
- **Android SDK**：`compileSdk 37` / `targetSdk 37` / `minSdk 24`
- **Gradle / AGP**：Gradle `9.6.0` / AGP `9.4.1`

### 建置與執行測試
```bash
# 建置 Debug APK
./gradlew :app:assembleDebug

# 執行本機單元測試（共 20 項測試）
./gradlew :app:testDebugUnitTest
```

---

## 🚀 快速體驗方式

1. 以 Android Studio 開啟本專案並部署至 Android 裝置或模擬器。
2. 如需攔截真實通知，點擊主頁右上角 **「授權監聽」** 開啟 FlowCatch 通知存取權限。
3. 也可直接切換至 **「模擬沙盒」** 分頁，點選內建 7 組範例（含 LINE、Gmail、Instagram、英文截止通知與問句自動排除），立即體驗微確認通知、待辦清單管理與狀態列番茄鐘計時。
