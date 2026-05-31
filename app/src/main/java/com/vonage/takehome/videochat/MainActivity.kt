package com.vonage.takehome.videochat

import android.Manifest
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opentok.android.Publisher
import com.opentok.android.Subscriber

class MainActivity : ComponentActivity() {

    private val viewModel: VideoSessionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaterialTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { grants ->
                    if (grants.values.all { it }) {
                        viewModel.connect()
                    } else {
                        viewModel.onMissingPermissions()
                    }
                }

                LaunchedEffect(Unit) {
                    if (!hasRequiredPermissions()) {
                        viewModel.onMissingPermissions()
                    }
                }

                LaunchedEffect(uiState.toastMessageNonce) {
                    val message = uiState.toastMessage ?: return@LaunchedEffect
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                    viewModel.onToastShown()
                }

                VonageVideoChatApp(
                    uiState = uiState,
                    onApplicationIdChanged = viewModel::updateApplicationId,
                    onSessionIdChanged = viewModel::updateSessionId,
                    onTokenChanged = viewModel::updateToken,
                    onAdvancedConfigurationExpandedChanged = viewModel::setAdvancedConfigurationExpanded,
                    onConnectClicked = {
                        if (hasRequiredPermissions()) {
                            viewModel.connect()
                        } else {
                            permissionLauncher.launch(REQUIRED_PERMISSIONS)
                        }
                    },
                    onToggleMuteClicked = viewModel::toggleMute,
                    onToggleVideoClicked = viewModel::toggleVideo,
                    onDisconnectClicked = viewModel::disconnect,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onHostResumed()
    }

    override fun onPause() {
        viewModel.onHostPaused()
        super.onPause()
    }

    override fun onDestroy() {
        viewModel.onHostDestroyed()
        super.onDestroy()
    }

    private fun hasRequiredPermissions(): Boolean {
        return REQUIRED_PERMISSIONS.all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    companion object {
        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
        )
    }
}

@Composable
private fun VonageVideoChatApp(
    uiState: VideoSessionUiState,
    onApplicationIdChanged: (String) -> Unit,
    onSessionIdChanged: (String) -> Unit,
    onTokenChanged: (String) -> Unit,
    onAdvancedConfigurationExpandedChanged: (Boolean) -> Unit,
    onConnectClicked: () -> Unit,
    onToggleMuteClicked: () -> Unit,
    onToggleVideoClicked: () -> Unit,
    onDisconnectClicked: () -> Unit,
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Vonage Video Chat",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "A minimal Vonage Android client with a remote-first call stage, local overlay preview, and runtime token entry.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            CallStageCard(
                publisher = uiState.publisher,
                subscriber = uiState.subscriber,
                status = uiState.connectionLabel,
                detail = uiState.statusMessage,
                isBusy = uiState.isBusy,
            )

            CredentialsCard(
                uiState = uiState,
                onApplicationIdChanged = onApplicationIdChanged,
                onSessionIdChanged = onSessionIdChanged,
                onTokenChanged = onTokenChanged,
                onAdvancedConfigurationExpandedChanged = onAdvancedConfigurationExpandedChanged,
                onConnectClicked = onConnectClicked,
                onToggleMuteClicked = onToggleMuteClicked,
                onToggleVideoClicked = onToggleVideoClicked,
                onDisconnectClicked = onDisconnectClicked,
            )
        }
    }
}

@Composable
private fun CallStageCard(
    publisher: Publisher?,
    subscriber: Subscriber?,
    status: String,
    detail: String?,
    isBusy: Boolean,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Call Stage",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 2.dp,
            ) {
                if (publisher == null && subscriber == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF111827)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Connect to start the local preview. Once another participant joins, their video takes over the main stage and your camera stays in the corner overlay.",
                            modifier = Modifier.padding(24.dp),
                            textAlign = TextAlign.Center,
                            color = Color.White,
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when {
                            subscriber != null -> SubscriberPreview(
                                subscriber = subscriber,
                                modifier = Modifier.fillMaxSize(),
                            )

                            publisher != null -> PublisherPreview(
                                publisher = publisher,
                                modifier = Modifier.fillMaxSize(),
                                isOverlay = false,
                            )
                        }

                        if (publisher != null && subscriber != null) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(16.dp)
                                    .width(132.dp)
                                    .height(176.dp)
                                    .clip(RoundedCornerShape(18.dp)),
                                shape = RoundedCornerShape(18.dp),
                                shadowElevation = 10.dp,
                            ) {
                                PublisherPreview(
                                    publisher = publisher,
                                    modifier = Modifier.fillMaxSize(),
                                    isOverlay = true,
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = status,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PublisherPreview(
    publisher: Publisher,
    modifier: Modifier,
    isOverlay: Boolean,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            FrameLayout(context)
        },
        update = { container ->
            val previewView = publisher.view
            configurePreviewView(previewView, isOverlay)
            (previewView.parent as? ViewGroup)?.removeView(previewView)
            if (container.childCount > 0) {
                container.removeAllViews()
            }
            container.addView(
                previewView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        },
    )
}

@Composable
private fun SubscriberPreview(
    subscriber: Subscriber,
    modifier: Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            FrameLayout(context)
        },
        update = { container ->
            val subscriberView = subscriber.view
            configurePreviewView(subscriberView, isOverlay = false)
            (subscriberView.parent as? ViewGroup)?.removeView(subscriberView)
            if (container.childCount > 0) {
                container.removeAllViews()
            }
            container.addView(
                subscriberView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        },
    )
}

private fun configurePreviewView(view: View, isOverlay: Boolean) {
    if (view is GLSurfaceView) {
        view.setZOrderOnTop(isOverlay)
        view.setZOrderMediaOverlay(isOverlay)
    }
}

@Composable
private fun CredentialsCard(
    uiState: VideoSessionUiState,
    onApplicationIdChanged: (String) -> Unit,
    onSessionIdChanged: (String) -> Unit,
    onTokenChanged: (String) -> Unit,
    onAdvancedConfigurationExpandedChanged: (Boolean) -> Unit,
    onConnectClicked: () -> Unit,
    onToggleMuteClicked: () -> Unit,
    onToggleVideoClicked: () -> Unit,
    onDisconnectClicked: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Session Configuration",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            TextButton(
                onClick = {
                    onAdvancedConfigurationExpandedChanged(!uiState.isAdvancedConfigurationExpanded)
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(
                    if (uiState.isAdvancedConfigurationExpanded) {
                        "Hide application ID and session ID"
                    } else {
                        "Edit application ID and session ID"
                    },
                )
            }

            AnimatedVisibility(visible = uiState.isAdvancedConfigurationExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = uiState.applicationId,
                        onValueChange = onApplicationIdChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Vonage Application ID") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            keyboardType = KeyboardType.Text,
                        ),
                    )

                    OutlinedTextField(
                        value = uiState.sessionId,
                        onValueChange = onSessionIdChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Session ID") },
                        minLines = 3,
                        maxLines = 5,
                    )
                }
            }

            OutlinedTextField(
                value = uiState.token,
                onValueChange = onTokenChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Token") },
                minLines = 4,
                maxLines = 8,
            )

            Text(
                text = "Application ID and session ID can be preloaded from the repo-root .env file. Tokens stay off-device and must be pasted into the app at runtime. Keep the private key and token generation on a trusted backend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onConnectClicked,
                    enabled = !uiState.isBusy && !uiState.isConnected,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Connect")
                }

                TextButton(
                    onClick = onDisconnectClicked,
                    enabled = uiState.isConnected || uiState.publisher != null || uiState.isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("End Call")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onToggleMuteClicked,
                    enabled = uiState.isConnected && uiState.publisher != null,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(if (uiState.isMuted) "Unmute" else "Mute")
                }

                FilledTonalButton(
                    onClick = onToggleVideoClicked,
                    enabled = uiState.isConnected && uiState.publisher != null,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(if (uiState.isVideoEnabled) "Video Off" else "Video On")
                }
            }
        }
    }
}
