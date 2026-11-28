package com.example.data

enum class SafetyMode {
    WITH_MY_PERMISSION,
    FULL_PERMISSION
}

enum class ListeningState {
    IDLE,
    WAKE_LISTENING,
    ACTIVE_COMMAND,
    THINKING,
    SPEAKING,
    AWAITING_CONFIRMATION
}

data class AssistantSettings(
    val assistantName: String = "Nova",
    val wakePhrase: String = "Hey Nova",
    val safetyMode: SafetyMode = SafetyMode.WITH_MY_PERMISSION,
    val geminiApiKey: String = "",
    val ttsEnabled: Boolean = true,
    val continuousListeningEnabled: Boolean = false,
    val overlayBubbleEnabled: Boolean = true
)

data class PermissionStatus(
    val recordAudio: Boolean = false,
    val overlay: Boolean = false,
    val accessibility: Boolean = false,
    val mediaProjection: Boolean = false,
    val notifications: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false
) {
    val allGranted: Boolean
        get() = recordAudio && overlay && accessibility && mediaProjection && notifications && batteryOptimizationIgnored

    val grantedCount: Int
        get() = listOf(
            recordAudio,
            overlay,
            accessibility,
            mediaProjection,
            notifications,
            batteryOptimizationIgnored
        ).count { it }
}

sealed class ActionStep {
    abstract val description: String

    data class OpenApp(
        val appName: String,
        val packageName: String
    ) : ActionStep() {
        override val description: String = "Open $appName ($packageName)"
    }

    data class CloseApp(
        val targetApp: String? = null
    ) : ActionStep() {
        override val description: String = if (targetApp.isNullOrBlank()) {
            "Open Recents and swipe up to close current app"
        } else {
            "Open Recents and close $targetApp"
        }
    }

    data class WebSearch(
        val query: String
    ) : ActionStep() {
        override val description: String = "Web search for \"$query\""
    }

    data class YouTubeSearch(
        val query: String
    ) : ActionStep() {
        override val description: String = "Search YouTube for \"$query\""
    }

    data class PlayStoreInstall(
        val appName: String
    ) : ActionStep() {
        override val description: String = "Open Play Store for \"$appName\" & auto-tap Install"
    }

    data class TapCoordinates(
        val x: Float,
        val y: Float,
        val label: String
    ) : ActionStep() {
        override val description: String = "Tap \"$label\" at (${x.toInt()}, ${y.toInt()})"
    }

    data class ClickNodeText(
        val targetText: String
    ) : ActionStep() {
        override val description: String = "Tap UI element matching \"$targetText\""
    }

    data class SwipeGesture(
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        val label: String
    ) : ActionStep() {
        override val description: String = "Swipe $label"
    }

    data class TypeText(
        val text: String
    ) : ActionStep() {
        override val description: String = "Type \"$text\" into active input"
    }

    data object GlobalBack : ActionStep() {
        override val description: String = "Navigate Back"
    }

    data object GlobalHome : ActionStep() {
        override val description: String = "Go to Home screen"
    }
}

data class PlannedAction(
    val id: String,
    val title: String,
    val steps: List<ActionStep>,
    val spokenSummary: String
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val codeBlock: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val modeTag: String = "Offline"
)

data class ScreenUiElement(
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val clickable: Boolean,
    val editable: Boolean,
    val centerX: Float,
    val centerY: Float
)

data class FloatingOverlayState(
    val visible: Boolean = false,
    val expanded: Boolean = false,
    val listeningState: ListeningState = ListeningState.IDLE,
    val statusText: String = "Standing by",
    val lastTranscript: String = "",
    val pendingAction: PlannedAction? = null,
    val codeSolution: String? = null,
    val chatResponse: String? = null
)
