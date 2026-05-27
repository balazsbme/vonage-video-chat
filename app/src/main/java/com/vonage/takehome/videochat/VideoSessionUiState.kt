package com.vonage.takehome.videochat

import com.opentok.android.Publisher

data class VideoSessionUiState(
    val apiKey: String = "",
    val sessionId: String = "",
    val token: String = "",
    val connectionLabel: String = "Idle",
    val statusMessage: String? = "Paste a Vonage API key, session ID, and token to connect.",
    val isBusy: Boolean = false,
    val isConnected: Boolean = false,
    val publisher: Publisher? = null,
)

