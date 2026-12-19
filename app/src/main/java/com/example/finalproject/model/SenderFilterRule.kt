package com.example.finalproject.model

import java.util.UUID

enum class FilterRuleMode {
    /** Only allow messages from senders matching this keyword (when configured for that app). */
    ALLOW,
    /** Block/exclude messages whose sender or text contains this keyword. */
    EXCLUDE,
    /** Mark matching messages as high-priority and pin them to the top of the Pending Inbox. */
    PRIORITY
}

data class SenderFilterRule(
    val id: String = UUID.randomUUID().toString(),
    val packageName: String,
    val sourceApp: String,
    val senderKeyword: String,
    val mode: FilterRuleMode = FilterRuleMode.ALLOW,
    var isEnabled: Boolean = true
)
