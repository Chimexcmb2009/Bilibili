package com.example.ui.calls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.CallsRepository
import com.example.domain.model.CallSession
import com.example.domain.model.UserPrivateProfile
import com.example.service.webrtc.ChimexWebRtcManager
import com.example.service.webrtc.WebRtcRuntimeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer

class CallsViewModel(
    private val callsRepository: CallsRepository,
    private val webRtcManager: ChimexWebRtcManager,
    val currentUserId: String
) : ViewModel() {

    val rtcState: StateFlow<WebRtcRuntimeState> = webRtcManager.state

    private val _activeCall = MutableStateFlow<CallSession?>(null)
    val activeCall: StateFlow<CallSession?> = _activeCall.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0L)
    val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    val incomingRingingCall: StateFlow<CallSession?> = callsRepository.observeIncomingRingingCall()
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val callHistory: StateFlow<List<CallSession>> = callsRepository.observeCallHistory()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var sessionWatchJob: Job? = null
    private var candidateWatchJob: Job? = null
    private var timerJob: Job? = null

    fun clearError() {
        _callError.value = null
    }

    fun attachVideoRenderers(local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) {
        webRtcManager.attachRenderers(local, remote)
    }

    fun startOutgoingCall(
        callerProfile: UserPrivateProfile,
        calleeUid: String,
        calleeName: String,
        isVideo: Boolean,
        areFriends: Boolean
    ) {
        viewModelScope.launch {
            _callError.value = null
            val res = callsRepository.createOutgoingCall(
                callerName = callerProfile.fullName,
                calleeUid = calleeUid,
                calleeName = calleeName,
                callType = if (isVideo) "video" else "audio",
                areFriends = areFriends
            )
            res.onSuccess { session ->
                _activeCall.value = session
                _elapsedSeconds.value = 0L
                webRtcManager.startPeerConnection(
                    callId = session.docId,
                    isCaller = true,
                    isVideoCall = isVideo
                )
                watchCallSessionAndCandidates(session.docId, remotePeerUid = calleeUid, isCaller = true)
            }.onFailure { err ->
                _callError.value = err.localizedMessage ?: "Unable to start call."
            }
        }
    }

    fun acceptIncomingCall(call: CallSession) {
        viewModelScope.launch {
            _callError.value = null
            _activeCall.value = call.copy(status = "accepted")
            _elapsedSeconds.value = 0L
            val isVideo = call.callType == "video"
            webRtcManager.startPeerConnection(
                callId = call.docId,
                isCaller = false,
                isVideoCall = isVideo
            )
            if (call.offerSdp.isNotBlank()) {
                webRtcManager.handleIncomingOfferAndCreateAnswer(call.docId, call.offerSdp, isVideo)
            }
            watchCallSessionAndCandidates(call.docId, remotePeerUid = call.callerUid, isCaller = false)
            startTimer()
        }
    }

    fun rejectIncomingCall(call: CallSession) {
        viewModelScope.launch {
            callsRepository.updateCallStatus(call.docId, "rejected", 0L)
        }
    }

    fun endActiveCall() {
        val current = _activeCall.value
        val duration = _elapsedSeconds.value
        cleanupJobsAndRtc()
        _activeCall.value = null
        _elapsedSeconds.value = 0L
        if (current != null) {
            viewModelScope.launch {
                val targetStatus = if (current.status == "ringing" && current.callerUid == currentUserId) {
                    "missed"
                } else {
                    "ended"
                }
                callsRepository.updateCallStatus(current.docId, targetStatus, duration)
            }
        }
    }

    fun toggleMute() {
        webRtcManager.toggleMute()
    }

    fun toggleSpeaker() {
        webRtcManager.toggleSpeakerphone()
    }

    fun toggleCamera() {
        webRtcManager.toggleCamera()
    }

    fun switchCamera() {
        webRtcManager.switchCamera()
    }

    private fun watchCallSessionAndCandidates(
        callId: String,
        remotePeerUid: String,
        isCaller: Boolean
    ) {
        sessionWatchJob?.cancel()
        candidateWatchJob?.cancel()

        sessionWatchJob = viewModelScope.launch {
            callsRepository.observeCallSession(callId).collect { latest ->
                if (latest == null) return@collect
                _activeCall.value = latest
                val isVideo = latest.callType == "video"

                if (!isCaller && latest.offerSdp.isNotBlank()) {
                    webRtcManager.handleIncomingOfferAndCreateAnswer(callId, latest.offerSdp, isVideo)
                }
                if (isCaller && latest.answerSdp.isNotBlank()) {
                    webRtcManager.applyRemoteAnswer(latest.answerSdp)
                }
                if (latest.status == "accepted" && timerJob == null) {
                    startTimer()
                }
                if (latest.status in listOf("ended", "rejected", "missed")) {
                    cleanupJobsAndRtc()
                    _activeCall.value = null
                    _elapsedSeconds.value = 0L
                }
            }
        }

        candidateWatchJob = viewModelScope.launch {
            callsRepository.observeIceCandidates(callId, remotePeerUid).collect { candidates ->
                candidates.forEach { cand ->
                    webRtcManager.addRemoteIceCandidate(
                        docId = cand.docId,
                        sdpMid = cand.sdpMid,
                        sdpMLineIndex = cand.sdpMLineIndex,
                        candidate = cand.candidate
                    )
                }
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                _elapsedSeconds.update { it + 1L }
            }
        }
    }

    private fun cleanupJobsAndRtc() {
        sessionWatchJob?.cancel()
        sessionWatchJob = null
        candidateWatchJob?.cancel()
        candidateWatchJob = null
        timerJob?.cancel()
        timerJob = null
        webRtcManager.endCall()
    }

    override fun onCleared() {
        super.onCleared()
        cleanupJobsAndRtc()
    }
}
