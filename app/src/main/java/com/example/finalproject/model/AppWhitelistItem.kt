package com.example.finalproject.model

data class AppWhitelistItem(
    val packageName: String,
    val appName: String,
    var isEnabled: Boolean,
    val iconName: String = "ic_chat",
    val isCommonApp: Boolean = false,
    val isInstalled: Boolean = true
)
