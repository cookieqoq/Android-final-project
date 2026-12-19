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
            title = "陳子軒｜LINE 打工臨時調班",
            sender = "文化路餐飲打工排班群",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf(
                "子軒不好意思臨時調一下班",
                "明天晚上6點半要麻煩你來支援外場喔！"
            ),
            description = "測試連續訊息防抖合併＋打工排班分類＋相對時間解析"
        ),
        DemoScenario(
            title = "陳子軒｜Discord 畢業專題死線",
            sender = "畢業專題企劃討論組",
            sourceApp = "Discord",
            packageName = "com.discord",
            messageParts = listOf("下週三下午3點前要繳交田野訪談企劃初稿"),
            description = "測試 Discord 來源＋學業專題自動分類"
        ),
        DemoScenario(
            title = "林秀琴｜媽媽慢性處方箋領藥",
            sender = "家庭聯絡群",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf("提醒您 15號前領藥，記得帶媽媽健保卡與慢性處方箋"),
            description = "測試單純日數解析＋醫療領藥分類"
        ),
        DemoScenario(
            title = "林秀琴｜社區據點臨時停課",
            sender = "西區關懷據點志工群",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf("早安，公告明天上午9點社區據點長照課程臨時停課一次"),
            description = "測試含早安前綴但具明確時間與行動的真實公告保留＋社區志工分類"
        ),
        DemoScenario(
            title = "林秀琴｜嘉基醫院回診通知",
            sender = "嘉基掛號提醒",
            sourceApp = "Gmail",
            packageName = "com.google.android.gm",
            messageParts = listOf("後天上午10點於嘉基門診回診，請提前報到"),
            description = "測試 Gmail 醫療回診通知解析"
        ),
        DemoScenario(
            title = "雜訊過濾｜早安圖洗版自動略過",
            sender = "長輩親友群",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf("早安！今天天氣真好，祝大家平安喜樂順心如意"),
            description = "測試早安問候洗版自動過濾，不進入待確認清單"
        ),
        DemoScenario(
            title = "雜訊過濾｜廣告特賣推播自動略過",
            sender = "促銷快報",
            sourceApp = "Instagram",
            packageName = "com.instagram.android",
            messageParts = listOf("今晚8點限時特賣全館5折免運開搶，快來領券！"),
            description = "測試含時間的廣告促銷推播自動過濾"
        ),
        DemoScenario(
            title = "雜訊過濾｜問句確認自動略過",
            sender = "系學會活動組",
            sourceApp = "LINE",
            packageName = "jp.naver.line.android",
            messageParts = listOf("明天下午三點方便開會討論迎新嗎？"),
            description = "測試疑問句自動過濾，避免誤建行程"
        )
    )
}
