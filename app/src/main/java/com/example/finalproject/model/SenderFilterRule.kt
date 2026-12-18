package com.example.finalproject.model

import java.util.UUID

data class SenderFilterRule(
    val id: String = UUID.randomUUID().toString(),
    val packageName: String,
    val sourceApp: String,
    val senderKeyword: String,
    var isEnabled: Boolean = true
)
