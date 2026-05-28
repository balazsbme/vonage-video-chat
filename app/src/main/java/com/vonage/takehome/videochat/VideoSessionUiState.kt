package com.vonage.takehome.videochat

import com.opentok.android.Publisher
import com.opentok.android.Subscriber

data class VideoSessionUiState(
    val applicationId: String = BuildConfig.VONAGE_APPLICATION_ID,
    val sessionId: String = BuildConfig.VONAGE_SESSION_ID,
    val token: String = BuildConfig.VONAGE_TOKEN,
    val connectionLabel: String = "Idle",
    val statusMessage: String? = "Add Vonage credentials to the repo-root .env file or paste them below, then connect.",
    val isBusy: Boolean = false,
    val isConnected: Boolean = false,
    val isMuted: Boolean = false,
    val isVideoEnabled: Boolean = true,
    val publisher: Publisher? = null,
    val subscriber: Subscriber? = null,
)
