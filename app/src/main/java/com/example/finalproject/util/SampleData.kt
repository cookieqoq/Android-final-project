package com.example.finalproject.util

data class DemoScenario(
    val title: String,
    val sender: String,
    val sourceApp: String,
    val packageName: String,
    val messageParts: List<String>,
    val description: String
)

object SampleData {
    val scenarioList = listOf(
        DemoScenario(
            title = "情境一：LINE 客戶要求交初稿 (雨晴情境)",
            sender = "LINE 專案窗口 – 雅婷",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf(
                "雨晴，剛剛確定的主視覺",
                "下週三下午三點前要初稿喔！"
            ),
            description = "測試連續訊息 5 秒防抖合併 + 『下週三下午三點前』相對時間解析"
        ),
        DemoScenario(
            title = "情境二：Instagram 小盒子約合約對時",
            sender = "Instagram – @design_studio",
            sourceApp = "Instagram",
            packageName = "com.instagram.android",
            messageParts = listOf("合約下週五對一下"),
            description = "測試 Instagram 私訊對話 + 『下週五』約定時間"
        ),
        DemoScenario(
            title = "情境三：Gmail 展覽會議通知",
            sender = "Gmail – 嘉義文創季籌備組",
            sourceApp = "Gmail",
            packageName = "com.google.android.gm",
            messageParts = listOf("明天下午五點前開會討論展覽海報配色方案"),
            description = "測試 Email 大宗通知 + 『明天下午五點前』與『開會討論』"
        ),
        DemoScenario(
            title = "情境四：Instagram 遠距交付",
            sender = "Instagram – Alex",
            sourceApp = "Instagram",
            packageName = "com.instagram.android",
            messageParts = listOf("後天中午12點交付 UI 設計規範文檔"),
            description = "測試 Instagram + 『後天中午12點』精準死線"
        ),
        DemoScenario(
            title = "情境五：LINE 晨間急件修改版",
            sender = "LINE – 品牌營運長",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf("下週二一早要看修改版稿件"),
            description = "測試 『下週二一早』(09:00) 晨間急件時間解析"
        ),
        DemoScenario(
            title = "情境六：Gmail 英文截止通知",
            sender = "Gmail – Sarah (Client)",
            sourceApp = "Gmail",
            packageName = "com.google.android.gm",
            messageParts = listOf("Please submit the UI prototype by tomorrow 3:30 PM."),
            description = "測試英文相對日期與 AM/PM 時間解析"
        ),
        DemoScenario(
            title = "情境七：問句確認自動排除",
            sender = "LINE 專案窗口 – 雅婷",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf("明天下午三點可以開會嗎？"),
            description = "測試問句／確認語句自動過濾，不納入待辦卡片"
        )
    )
}
