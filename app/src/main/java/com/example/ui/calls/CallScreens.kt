package com.example.ui.calls

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.domain.model.CallSession
import com.example.service.webrtc.WebRtcRuntimeState
import com.example.ui.components.AnimatedWaveformVisualizer
import com.example.ui.components.GlassCard
import org.webrtc.SurfaceViewRenderer

@Composable
fun IncomingCallOverlay(
    call: CallSession,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isVideo = call.callType == "video"
    val neededPerms = remember(isVideo) {
        if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)
    }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            onAccept()
        }
    }

    GlassCard(
        strong = true,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("incoming_call_overlay"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(call.callerName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (isVideo) "Incoming WebRTC Video Call" else "Incoming WebRTC Audio Call",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconButton(
                    onClick = onReject,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("incoming_call_reject")
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "Decline call")
                }
                IconButton(
                    onClick = {
                        val allGranted = neededPerms.all {
                            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                        }
                        if (allGranted) onAccept() else permLauncher.launch(neededPerms)
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("incoming_call_accept")
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "Accept call")
                }
            }
        }
    }
}

@Composable
fun ActiveWebRtcCallScreen(
    call: CallSession,
    currentUserId: String,
    rtcState: WebRtcRuntimeState,
    elapsedSeconds: Long,
    onAttachRenderers: (local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onEndCall: () -> Unit
) {
    val peerName = if (call.callerUid == currentUserId) call.calleeName else call.callerName
    val isVideo = call.callType == "video"
    var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(localRenderer, remoteRenderer) {
        if (isVideo && (localRenderer != null || remoteRenderer != null)) {
            onAttachRenderers(localRenderer, remoteRenderer)
        }
        onDispose {}
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("active_call_screen"),
        color = Color(0xFF0A101D)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isVideo) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).also { remoteRenderer = it }
                    }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 56.dp, end = 16.dp)
                        .size(width = 110.dp, height = 160.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).also { localRenderer = it }
                        }
                    )
                }
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(56.dp)
                        )
                    }
                    AnimatedWaveformVisualizer(
                        barCount = 24,
                        isAnimating = call.status == "accepted",
                        height = 36.dp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(peerName, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(4.dp))
                val statusLabel = when {
                    call.status == "ringing" -> "Ringing..."
                    elapsedSeconds > 0L -> formatCallTimer(elapsedSeconds)
                    else -> "Connecting (${rtcState.connectionState})"
                }
                Text(statusLabel, style = MaterialTheme.typography.titleMedium, color = Color(0xFF93C5FD))
                rtcState.errorMessage?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xCC111827))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleMute,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (rtcState.isMuted) Color(0xFFEF4444) else Color(0x33FFFFFF),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("call_toggle_mute")
                ) {
                    Icon(
                        if (rtcState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = "Mute microphone"
                    )
                }

                IconButton(
                    onClick = onToggleSpeaker,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (rtcState.isSpeakerOn) Color(0xFF2563EB) else Color(0x33FFFFFF),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("call_toggle_speaker")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Toggle speaker")
                }

                if (isVideo) {
                    IconButton(
                        onClick = onToggleCamera,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (!rtcState.isCameraEnabled) Color(0xFFEF4444) else Color(0x33FFFFFF),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("call_toggle_camera")
                    ) {
                        Icon(
                            if (rtcState.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            contentDescription = "Toggle camera"
                        )
                    }

                    IconButton(
                        onClick = onSwitchCamera,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color(0x33FFFFFF),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("call_switch_camera")
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera")
                    }
                }

                FloatingActionButton(
                    onClick = onEndCall,
                    containerColor = Color(0xFFDC2626),
                    contentColor = Color.White,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("call_end_button")
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "End call")
                }
            }
        }
    }
}

private fun formatCallTimer(sec: Long): String {
    val m = sec / 60L
    val s = sec % 60L
    return "%02d:%02d".format(m, s)
}
