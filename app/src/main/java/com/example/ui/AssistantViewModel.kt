package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AssistantPreferences
import com.example.data.ListeningState
import com.example.data.PlannedAction
import com.example.data.SafetyMode
import com.example.engine.AssistantStateBus
import com.example.engine.CommandProcessor
import com.example.engine.PermissionChecker
import com.example.engine.ScreenCaptureManager
import com.example.service.WakeWordService
import kotlinx.coroutines.launch

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    val preferences = AssistantPreferences(application)
    private val commandProcessor = CommandProcessor(application, preferences)

    val settings = preferences.settings
    val listeningState = AssistantStateBus.listeningState
    val serviceRunning = AssistantStateBus.serviceRunning
    val lastTranscript = AssistantStateBus.lastTranscript
    val statusBanner = AssistantStateBus.statusBanner
    val permissionStatus = AssistantStateBus.permissionStatus
    val messages = AssistantStateBus.messages
    val overlayState = AssistantStateBus.overlayState

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        PermissionChecker.checkAll(getApplication())
    }

    fun onMediaProjectionResult(resultCode: Int, data: Intent?) {
        ScreenCaptureManager.storePermissionResult(resultCode, data)
        refreshPermissions()
        WakeWordService.refreshCapabilities(getApplication())
    }

    fun startWakeWordService() {
        val ctx = getApplication<Application>()
        val status = PermissionChecker.checkAll(ctx)
        if (!status.recordAudio) {
            AssistantStateBus.setStatusBanner("Microphone permission required for wake-word listening")
            return
        }
        WakeWordService.start(ctx)
    }

    fun stopWakeWordService() {
        WakeWordService.stop(getApplication())
    }

    fun triggerOneShotListen() {
        val ctx = getApplication<Application>()
        val status = PermissionChecker.checkAll(ctx)
        if (!status.recordAudio) {
            AssistantStateBus.setStatusBanner("Grant Microphone permission in Setup first")
            return
        }
        WakeWordService.triggerActiveListen(ctx)
    }

    fun submitCommand(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return

        if (serviceRunning.value && AssistantStateBus.onSubmitTextCommand != null) {
            AssistantStateBus.onSubmitTextCommand?.invoke(clean)
            return
        }

        AssistantStateBus.addUserMessage(clean)
        AssistantStateBus.setLastTranscript(clean)
        AssistantStateBus.setListeningState(ListeningState.THINKING)
        AssistantStateBus.setStatusBanner("Processing: \"$clean\"")

        viewModelScope.launch {
            val outcome = commandProcessor.processCommand(clean)
            AssistantStateBus.addAssistantMessage(
                text = outcome.displayResponse,
                codeBlock = outcome.codeBlock,
                modeTag = outcome.modeTag
            )
            if (outcome.pendingConfirmation == null) {
                AssistantStateBus.setListeningState(ListeningState.IDLE)
                AssistantStateBus.setStatusBanner(outcome.displayResponse.take(80))
            }
        }
    }

    fun confirmPendingAction(action: PlannedAction) {
        if (serviceRunning.value && AssistantStateBus.onConfirmPendingAction != null) {
            AssistantStateBus.onConfirmPendingAction?.invoke()
            return
        }
        viewModelScope.launch {
            val outcome = commandProcessor.executeConfirmedAction(action)
            AssistantStateBus.addAssistantMessage(outcome.displayResponse, outcome.codeBlock, outcome.modeTag)
            AssistantStateBus.setListeningState(ListeningState.IDLE)
        }
    }

    fun cancelPendingAction() {
        if (serviceRunning.value && AssistantStateBus.onCancelPendingAction != null) {
            AssistantStateBus.onCancelPendingAction?.invoke()
            return
        }
        AssistantStateBus.setPendingAction(null)
        AssistantStateBus.setListeningState(ListeningState.IDLE)
        AssistantStateBus.setStatusBanner("Action cancelled")
    }

    fun updateSafetyMode(mode: SafetyMode) {
        preferences.updateSafetyMode(mode)
    }

    fun updateAssistantName(name: String) {
        preferences.updateAssistantName(name)
        WakeWordService.refreshCapabilities(getApplication())
    }

    fun updateWakePhrase(phrase: String) {
        preferences.updateWakePhrase(phrase)
        WakeWordService.refreshCapabilities(getApplication())
    }

    fun updateGeminiApiKey(key: String) {
        preferences.updateGeminiApiKey(key)
    }

    fun updateTtsEnabled(enabled: Boolean) {
        preferences.updateTtsEnabled(enabled)
    }

    fun updateOverlayEnabled(enabled: Boolean) {
        preferences.updateOverlayBubbleEnabled(enabled)
        WakeWordService.refreshCapabilities(getApplication())
    }

    fun clearConsole() {
        AssistantStateBus.clearMessages()
    }
}
