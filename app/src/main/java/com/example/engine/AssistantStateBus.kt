package com.example.engine

import com.example.data.ChatMessage
import com.example.data.FloatingOverlayState
import com.example.data.ListeningState
import com.example.data.PermissionStatus
import com.example.data.PlannedAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

object AssistantStateBus {

    private val _listeningState = MutableStateFlow(ListeningState.IDLE)
    val listeningState: StateFlow<ListeningState> = _listeningState.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _statusBanner = MutableStateFlow("Ready for voice or text command")
    val statusBanner: StateFlow<String> = _statusBanner.asStateFlow()

    private val _permissionStatus = MutableStateFlow(PermissionStatus())
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _overlayState = MutableStateFlow(FloatingOverlayState())
    val overlayState: StateFlow<FloatingOverlayState> = _overlayState.asStateFlow()

    var onConfirmPendingAction: (() -> Unit)? = null
    var onCancelPendingAction: (() -> Unit)? = null
    var onTriggerActiveListening: (() -> Unit)? = null
    var onSubmitTextCommand: ((String) -> Unit)? = null
    var onStopSpeaking: (() -> Unit)? = null

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
        _overlayState.update { it.copy(visible = running) }
        if (!running) {
            setListeningState(ListeningState.IDLE)
            setStatusBanner("Assistant paused")
        }
    }

    fun setListeningState(state: ListeningState) {
        _listeningState.value = state
        _overlayState.update { it.copy(listeningState = state) }
    }

    fun setLastTranscript(transcript: String) {
        _lastTranscript.value = transcript
        _overlayState.update { it.copy(lastTranscript = transcript) }
    }

    fun setStatusBanner(status: String) {
        _statusBanner.value = status
        _overlayState.update { it.copy(statusText = status) }
    }

    fun updatePermissions(status: PermissionStatus) {
        _permissionStatus.value = status
    }

    fun setPendingAction(action: PlannedAction?) {
        _overlayState.update {
            it.copy(
                pendingAction = action,
                expanded = if (action != null) true else it.expanded
            )
        }
        if (action != null) {
            setListeningState(ListeningState.AWAITING_CONFIRMATION)
            setStatusBanner("Awaiting confirmation: ${action.title}")
        }
    }

    fun showFloatingSolution(response: String?, codeBlock: String?) {
        _overlayState.update {
            it.copy(
                chatResponse = response,
                codeSolution = codeBlock,
                expanded = true
            )
        }
    }

    fun dismissFloatingSolution() {
        _overlayState.update {
            it.copy(
                chatResponse = null,
                codeSolution = null
            )
        }
    }

    fun toggleOverlayExpanded() {
        _overlayState.update { it.copy(expanded = !it.expanded) }
    }

    fun addUserMessage(text: String) {
        _messages.update { current ->
            current + ChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = true,
                text = text,
                modeTag = "Voice/Text"
            )
        }
    }

    fun addAssistantMessage(text: String, codeBlock: String? = null, modeTag: String = "Offline") {
        _messages.update { current ->
            current + ChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text = text,
                codeBlock = codeBlock,
                modeTag = modeTag
            )
        }
    }

    fun clearMessages() {
        _messages.value = emptyList()
    }
}
