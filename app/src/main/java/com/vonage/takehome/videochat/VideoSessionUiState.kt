package com.vonage.takehome.videochat

import com.opentok.android.Publisher
import com.opentok.android.Subscriber

data class VideoSessionUiState(
    val applicationId: String = BuildConfig.VONAGE_APPLICATION_ID,
    val sessionId: String = BuildConfig.VONAGE_SESSION_ID,
    val token: String = "",
    val connectionLabel: String = "Idle",
    val statusMessage: String? = "Add the Vonage token below, then connect. Application ID and session ID are tucked under advanced configuration.",
    val isBusy: Boolean = false,
    val isConnected: Boolean = false,
    val isMuted: Boolean = false,
    val isVideoEnabled: Boolean = true,
    val isAdvancedConfigurationExpanded: Boolean = false,
    val toastMessage: String? = null,
    val toastMessageNonce: Long = 0L,
    val publisher: Publisher? = null,
    val subscriber: Subscriber? = null,
)
