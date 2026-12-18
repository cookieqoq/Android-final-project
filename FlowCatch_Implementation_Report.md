# FlowCatch 智慧通知語意監聽與待辦自動化系統 實作報告

**專案名稱**：FlowCatch — 基於 Android 通知語意監聽之零手動行程與待辦自動化系統  
**學校領域**：國立嘉義大學 資訊管理學系 第十組專案  
**標的 Persona**：林雨晴（26 歲，自由接案視覺設計師與數位游牧工作者）  
**開發平台**：Android Native (Kotlin, Material 3, AndroidX, CalendarContract)

---

## 📖 1. 專案背景與痛點解決

本專案針對自由接案者與數位游牧族群在日常工作流中面臨的以下核心痛點提出解法：

1. **認知超載與訊息碎片化**：客戶習慣在 LINE、Slack、Gmail、Telegram 等多個平台隨口提出口語死線（如：「雨晴，剛剛確定的主視覺下週三下午三點前要初稿喔」），手動切換 App 複製記錄會嚴重打斷深度工作沉浸狀態（Flow State）。
2. **手腕關節生理負擔**：接案者常患有手腕腱鞘炎，反覆在手機小螢幕上點擊打字選日期，徒增手部肌肉疲勞。
3. **過度自動化的失控感**：使用者害怕系統自作聰明將日常閒聊自動塞爆專業行事曆，需要「一鍵微確認」的微控制權。

**核心解法命題**：
> **「無感監聽特定通訊通知 ➔ 邊緣 Temporal NLP 語意抽取 ➔ 懸浮通知一鍵微確認 ➔ 原生 CalendarContract 行事曆寫入」**

---

## 🛠️ 2. 核心架構與技術模組

```
[ LINE / Slack / Gmail / Telegram 通知 ]
                  │
                  ▼
   [ FlowCatchNotificationService ] ─── 排除 FlowCatch 自家/系統通知
                  │
                  ▼
   [ App 白名單 & 發送者關鍵字過濾 ] ─── 符合過濾條件
                  │
                  ▼
   [ 5 秒 Message Debounce 緩衝區 ]
                  │
                  ▼
   [ NlpTemporalParser 語意解析引擎 ]
                  │
                  ▼
  [ 檢查是否包含有效時間資訊 (hasTimeInfo) ]
         ├── 無時間資訊/日常閒聊 ➔ ［時間過濾］自動略過，不跳快訊
         └── 包含時間/死線 ➔ [ TaskRepository (本機倉儲) ]
                                    │
                                    ▼
                 [ 📌 極簡懸浮通知快訊 (Heads-Up Notification) ]
                                    │
                  ┌─────────────────┼─────────────────┐
                  ▼                 ▼                 ▼
          [ 📅 加入日曆 ]     [ ✅ 轉待辦 ]      [ 🚫 略過 ]
       (CalendarContract)   (本機待辦清單)      (關閉快訊)
```

---

## 📂 3. 程式碼模組與元件說明

| 類別 / 模組 | 檔案路徑 | 功能描述 |
| :--- | :--- | :--- |
| **資料模型** | `app/src/main/java/com/example/finalproject/model/TaskEvent.kt` | 結構化任務事件模型（`title`, `startTimeMillis`, `formattedTimeText`, `sourceApp`, `sender`, `hasTimeInfo`, `status`） |
| | `app/src/main/java/com/example/finalproject/model/TaskStatus.kt` | 事件處理狀態列舉（`PENDING`, `CALENDAR_ADDED`, `TODO_SAVED`, `IGNORED`） |
| | `app/src/main/java/com/example/finalproject/model/AppWhitelistItem.kt` | App 白名單切換狀態模型 |
| | `app/src/main/java/com/example/finalproject/model/SenderFilterRule.kt` | 發送者關鍵字過濾規則模型（`packageName`, `sourceApp`, `senderKeyword`） |
| **NLP 語意解析** | `app/src/main/java/com/example/finalproject/parser/NlpTemporalParser.kt` | 純 On-Device 繁體中文口語時間推算與標題過濾引擎。<br>• 支援相對日期：`明天`, `後天`, `下週三`, `下禮拜五`, `10/15`<br>• 支援時段與數字：`一早` (09:00), `中午` (12:00), `下午` (15:00), `下班前` (17:30), `五點`, `三點半`<br>• 支援無時間訊息偵測 (`hasTimeInfo = false`) |
| **背景監聽服務** | `app/src/main/java/com/example/finalproject/service/FlowCatchNotificationService.kt` | 繼承 `NotificationListenerService`。<br>• 嚴格排除自家套件 `com.example.finalproject`，防止循環發送通知。<br>• 執行 App 白名單與發送者關鍵字兩階段過濾。 |
| **資料倉儲** | `app/src/main/java/com/example/finalproject/repository/TaskRepository.kt` | 實作 5 秒 Message Debounce 防抖緩衝、發送者關鍵字比對、時間語意過濾與 Live UI 狀態同步。 |
| **通知與動作處理**| `app/src/main/java/com/example/finalproject/util/NotificationHelper.kt` | 發送高優先級懸浮通知（`IMPORTANCE_HIGH`），掛載 `📅 加入日曆`、`✅ 轉待辦`、`🚫 略過` 三大按鈕。 |
| | `app/src/main/java/com/example/finalproject/receiver/NotificationActionReceiver.kt` | 處理使用者在懸浮快訊上的點擊按鈕事件，關閉快訊並觸發日曆寫入與狀態更新。 |
| | `app/src/main/java/com/example/finalproject/util/CalendarHelper.kt` | 透過 ContentResolver `CalendarContract.Events` 直接寫入 Google 日曆，或開啓日曆對話框。 |
| **UI 介面** | `app/src/main/java/com/example/finalproject/MainActivity.kt` | 4 大頁籤主介面（待辦微確認卡片、動態模擬沙盒、App白名單與發送者過濾設定、任務歷程看板）。 |
| | `app/src/main/res/layout/activity_main.xml` | Material 3 介面布局檔案。 |

---

## ✨ 4. 本次實作完成之 5 大特色功能

### 1️⃣ 免手動輸入之通知語意攔截與 5 秒防抖（Debounce）
* 自動監聽 LINE、Slack、Gmail、Telegram 推播。
* 具備同發送者 5 秒防抖機制，將連續發送的短訊息（如：「雨晴主視覺」+「下週三下午三點要」）自動合併為完整內文再進行語意分析。

### 2️⃣ 純 On-Device 邊緣 Temporal NLP 語意解析
* 零伺服器上傳，100% 本機端計算，保護接案者對話隱私。
* 能精準將「口語相對時間」轉化為西元時間與 ISO 8601 格式，並消除打招呼與贅字，產出精確任務標題。

### 3️⃣ 時間語意過濾（無時間不彈快訊）
* 系統自動識別推播內文是否包含任何時間或死線資訊。
* 若訊息僅為一般日常聊天（如：「`你好這張圖畫得很棒`」），系統自動歸類為 `hasTimeInfo = false` 並略過，**完全不跳出快訊騷擾**。

### 4️⃣ 指定 App 與發送者關鍵字雙層過濾（Sender Whitelist）
* 除了 App 級別的開關之外，使用者可在介面上新增 **發送者關鍵字**（如：`雅婷`、`品牌營運長`、`#design`、`籌備組`）。
* 未符合關鍵字的無關推播（如私人聊天群）將在背景自動被丟棄。

### 5️⃣ 極簡有力懸浮快訊與一鍵日曆入庫（Micro-Commit）
* 彈出 `📌 任務標題` 與 `⏰ 簡潔時間` 懸浮快訊。
* 懸浮通知上掛載 3 個按鈕：
  * `📅 加入日曆` ➔ 一鍵寫入系統/Google日曆
  * `✅ 轉待辦` ➔ 存入本機待辦清單
  * `🚫 略過` ➔ 關閉快訊

---

## 🧪 5. 單元測試驗證結果

專案包含 complete JUnit 測試套件 `app/src/test/java/com/example/finalproject/NlpTemporalParserTest.kt`，執行 Gradle 測試 `:app:testDebugUnitTest` 輸出：

```text
BUILD SUCCESSFUL in 850ms
Task: :app:testDebugUnitTest
testsSummary: 7 passed, 0 skipped, 0 failed
```

---

## 🚀 6. Demo 示範與操作指引

1. **部署 App**：在 Android Studio 點擊 **Run** 部署至 Android 模擬器或實體裝置。
2. **測試沙盒動態體驗**：
   * 切換至 Tab 2 **「🧪 模擬測試沙盒」**。
   * 點擊預設晶片（如：`情境一：LINE 客戶要求交初稿`），範例文字會帶入輸入框。
   * **任意編輯修改輸入框中的中文文字**（例如改成：「`雨晴，下週一上午十點要交設計稿`」）。
   * 點擊 **`🚀 發送模擬通知`**。
3. **體驗懸浮快訊與一鍵入庫**：
   * 螢幕頂端將即刻彈出極簡有力的懸浮快訊卡片。
   * 直接在通知卡片上點擊 **`📅 加入日曆`**，即可自動完成 Google 日曆入庫！
