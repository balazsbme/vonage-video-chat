package com.vonage.takehome.videochat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.opentok.android.BaseVideoRenderer
import com.opentok.android.OpentokError
import com.opentok.android.Publisher
import com.opentok.android.PublisherKit
import com.opentok.android.Session
import com.opentok.android.Stream
import com.opentok.android.Subscriber
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class VideoSessionViewModel(application: Application) :
    AndroidViewModel(application),
    Session.SessionListener,
    Session.ReconnectionListener,
    PublisherKit.PublisherListener {

    private val mutableUiState = MutableStateFlow(VideoSessionUiState())
    val uiState: StateFlow<VideoSessionUiState> = mutableUiState.asStateFlow()

    private var session: Session? = null
    private var publisher: Publisher? = null
    private var subscriber: Subscriber? = null
    private var disconnectRequested = false

    fun updateApplicationId(value: String) {
        mutableUiState.update { it.copy(applicationId = value) }
    }

    fun updateSessionId(value: String) {
        mutableUiState.update { it.copy(sessionId = value) }
    }

    fun updateToken(value: String) {
        mutableUiState.update { it.copy(token = value) }
    }

    fun setAdvancedConfigurationExpanded(expanded: Boolean) {
        mutableUiState.update { it.copy(isAdvancedConfigurationExpanded = expanded) }
    }

    fun onToastShown() {
        mutableUiState.update { it.copy(toastMessage = null) }
    }

    fun connect() {
        val snapshot = uiState.value
        if (snapshot.isBusy) {
            return
        }

        val applicationId = snapshot.applicationId.trim()
        val sessionId = snapshot.sessionId.trim()
        val token = snapshot.token.trim()
        if (applicationId.isBlank() || sessionId.isBlank() || token.isBlank()) {
            reportError(
                label = "Missing configuration",
                toastMessage = "Credentials required.",
                detail = "Application ID, session ID, and token are all required. Application ID and session ID can come from the repo-root .env file, but the token must be pasted into the app at runtime.",
            )
            return
        }

        val credentialCheck = VideoSessionCredentialValidator.validate(
            applicationId = applicationId,
            sessionId = sessionId,
            token = token,
        )
        if (!credentialCheck.isValid) {
            reportError(
                label = "Credential mismatch",
                toastMessage = "Credential mismatch.",
                detail = credentialCheck.message ?: "The supplied Vonage credentials do not match.",
            )
            return
        }

        disconnectInternal(resetState = false)

        val publisher = Publisher.Builder(getApplication())
            .name("Local preview")
            .build()
            .apply {
                setPublisherListener(this@VideoSessionViewModel)
                setStyle(
                    BaseVideoRenderer.STYLE_VIDEO_SCALE,
                    BaseVideoRenderer.STYLE_VIDEO_FILL,
                )
            }

        val session = Session.Builder(getApplication(), applicationId, sessionId)
            .build()
            .apply {
                setSessionListener(this@VideoSessionViewModel)
                setReconnectionListener(this@VideoSessionViewModel)
            }

        this.publisher = publisher
        this.session = session
        disconnectRequested = false

        mutableUiState.update {
            it.copy(
                publisher = publisher,
                isBusy = true,
                isConnected = false,
                isMuted = false,
                isVideoEnabled = true,
                connectionLabel = "Connecting",
                statusMessage = "Connecting to the Vonage session and preparing local publishing.",
                toastMessage = null,
            )
        }

        session.connect(token)
    }

    fun disconnect() {
        disconnectRequested = true
        disconnectInternal(resetState = true)
    }

    fun toggleMute() {
        val currentPublisher = publisher ?: return
        val nextMuted = !uiState.value.isMuted
        currentPublisher.publishAudio = !nextMuted
        mutableUiState.update {
            it.copy(
                isMuted = nextMuted,
                statusMessage = if (nextMuted) "Microphone muted." else "Microphone unmuted.",
            )
        }
    }

    fun toggleVideo() {
        val currentPublisher = publisher ?: return
        val nextVideoEnabled = !uiState.value.isVideoEnabled
        currentPublisher.publishVideo = nextVideoEnabled
        mutableUiState.update {
            it.copy(
                isVideoEnabled = nextVideoEnabled,
                statusMessage = if (nextVideoEnabled) {
                    "Camera enabled."
                } else {
                    "Camera disabled. You remain connected with audio only."
                },
            )
        }
    }

    fun onMissingPermissions() {
        reportError(
            label = "Permissions required",
            toastMessage = "Camera and microphone permissions are required.",
            detail = "Camera and microphone access are required before the app can start the local preview and join the call.",
        )
    }

    fun onHostPaused() {
        session?.onPause()
    }

    fun onHostResumed() {
        session?.onResume()
    }

    fun onHostDestroyed() {
        disconnectInternal(resetState = true)
    }

    override fun onCleared() {
        disconnectInternal(resetState = true)
        super.onCleared()
    }

    override fun onConnected(session: Session) {
        publisher?.let(session::publish)
        mutableUiState.update {
            it.copy(
                isBusy = false,
                isConnected = true,
                connectionLabel = "Connected",
                statusMessage = "Connected. Publishing the local camera preview into the session.",
            )
        }
    }

    override fun onDisconnected(session: Session) {
        mutableUiState.update {
            it.copy(
                isBusy = false,
                isConnected = false,
                connectionLabel = "Disconnected",
                statusMessage = if (disconnectRequested) "Call ended." else "Session disconnected unexpectedly.",
                isMuted = false,
                isVideoEnabled = true,
                publisher = null,
                subscriber = null,
            )
        }
        disconnectRequested = false
    }

    override fun onError(session: Session, opentokError: OpentokError) {
        reportError(
            label = "Session error",
            toastMessage = "Session error.",
            detail = "Failed to connect or stay connected: ${opentokError.message}",
        )
    }

    override fun onStreamReceived(session: Session, stream: Stream) {
        if (stream.connection?.connectionId == session.connection?.connectionId || subscriber != null) {
            return
        }

        val subscriber = Subscriber.Builder(getApplication(), stream)
            .build()
            .apply {
                renderer?.setStyle(
                    BaseVideoRenderer.STYLE_VIDEO_SCALE,
                    BaseVideoRenderer.STYLE_VIDEO_FILL,
                )
            }

        this.subscriber = subscriber
        session.subscribe(subscriber)
        mutableUiState.update {
            it.copy(
                subscriber = subscriber,
                connectionLabel = "Connected",
                statusMessage = "Connected. Publishing local preview and subscribed to one remote stream.",
            )
        }
    }

    override fun onStreamDropped(session: Session, stream: Stream) {
        val currentSubscriber = subscriber ?: return
        if (currentSubscriber.stream?.streamId != stream.streamId) {
            return
        }

        runCatching {
            session.unsubscribe(currentSubscriber)
        }
        runCatching {
            currentSubscriber.destroy()
        }
        subscriber = null
        mutableUiState.update {
            it.copy(
                subscriber = null,
                connectionLabel = "Connected",
                statusMessage = "Remote participant disconnected unexpectedly. Local preview is still live.",
            )
        }
    }

    override fun onReconnecting(session: Session) {
        mutableUiState.update {
            it.copy(
                isBusy = true,
                connectionLabel = "Reconnecting",
                statusMessage = "Network connection dropped. Attempting to reconnect to the session.",
            )
        }
    }

    override fun onReconnected(session: Session) {
        mutableUiState.update {
            it.copy(
                isBusy = false,
                isConnected = true,
                connectionLabel = "Connected",
                statusMessage = "Session reconnected.",
            )
        }
    }

    override fun onStreamCreated(publisherKit: PublisherKit, stream: Stream) {
        mutableUiState.update {
            it.copy(
                connectionLabel = "Preview live",
                statusMessage = "Local publisher stream created successfully.",
            )
        }
    }

    override fun onStreamDestroyed(publisherKit: PublisherKit, stream: Stream) {
        mutableUiState.update {
            it.copy(
                isConnected = false,
                connectionLabel = "Preview stopped",
                statusMessage = "Local publisher stream stopped.",
            )
        }
    }

    override fun onError(publisherKit: PublisherKit, opentokError: OpentokError) {
        reportError(
            label = "Publisher error",
            toastMessage = "Publisher error.",
            detail = opentokError.message ?: "The local publisher failed.",
        )
    }

    private fun disconnectInternal(resetState: Boolean) {
        val currentSession = session
        val currentPublisher = publisher
        val currentSubscriber = subscriber
        session = null
        publisher = null
        subscriber = null

        runCatching {
            if (currentSession != null && currentPublisher != null) {
                currentSession.unpublish(currentPublisher)
            }
        }
        runCatching {
            if (currentSession != null && currentSubscriber != null) {
                currentSession.unsubscribe(currentSubscriber)
            }
        }
        runCatching {
            currentSession?.disconnect()
        }
        runCatching {
            currentPublisher?.destroy()
        }
        runCatching {
            currentSubscriber?.destroy()
        }

        if (resetState) {
            mutableUiState.update {
                it.copy(
                    isBusy = false,
                    isConnected = false,
                    isMuted = false,
                    isVideoEnabled = true,
                    publisher = null,
                    subscriber = null,
                    connectionLabel = "Idle",
                    statusMessage = "Add the Vonage token below, then connect. Application ID and session ID are tucked under advanced configuration.",
                )
            }
        } else {
            mutableUiState.update {
                it.copy(
                    isBusy = false,
                    isConnected = false,
                    isMuted = false,
                    isVideoEnabled = true,
                    publisher = null,
                    subscriber = null,
                )
            }
        }
    }

    private fun reportError(
        label: String,
        toastMessage: String,
        detail: String,
    ) {
        mutableUiState.update { state ->
            state.copy(
                isBusy = false,
                isConnected = false,
                connectionLabel = label,
                statusMessage = detail,
                toastMessage = toastMessage,
                toastMessageNonce = state.toastMessageNonce + 1L,
            )
        }
    }
}
