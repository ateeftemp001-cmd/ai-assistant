package com.example.engine

import android.accessibilityservice.AccessibilityService
import android.content.Context
import com.example.data.ActionStep
import com.example.data.PlannedAction
import com.example.service.AssistantAccessibilityService
import kotlinx.coroutines.delay

data class ExecutionReport(
    val success: Boolean,
    val message: String
)

class ActionExecutor(private val context: Context) {

    private val launcher = AppLauncherHelper(context)

    suspend fun execute(action: PlannedAction, isAutonomousMode: Boolean): ExecutionReport {
        val log = mutableListOf<String>()
        var allOk = true

        for (step in action.steps) {
            val stepOk = when (step) {
                is ActionStep.OpenApp -> {
                    val ok = launcher.openApp(step.packageName)
                    log.add(if (ok) "Opened ${step.appName}" else "Failed to open ${step.appName}")
                    ok
                }

                is ActionStep.CloseApp -> {
                    val acc = AssistantAccessibilityService.instance
                    if (acc == null) {
                        log.add("Accessibility Service required to close apps")
                        false
                    } else {
                        val ok = acc.closeAppViaRecents(step.targetApp)
                        log.add(if (ok) "Closed app via Recents" else "Could not swipe close app")
                        ok
                    }
                }

                is ActionStep.WebSearch -> {
                    val ok = launcher.searchWeb(step.query)
                    log.add(if (ok) "Searched web for ${step.query}" else "Web search failed")
                    ok
                }

                is ActionStep.YouTubeSearch -> {
                    val ok = launcher.searchYouTube(step.query)
                    log.add(if (ok) "Searched YouTube for ${step.query}" else "YouTube search failed")
                    ok
                }

                is ActionStep.PlayStoreInstall -> {
                    val launched = launcher.openPlayStoreSearch(step.appName)
                    if (launched && isAutonomousMode) {
                        val acc = AssistantAccessibilityService.instance
                        if (acc != null) {
                            delay(1700)
                            val tapped = acc.clickNodeByText("Install") ||
                                acc.clickNodeByText("Get")
                            log.add(
                                if (tapped) "Opened Play Store and tapped Install for ${step.appName}"
                                else "Opened Play Store for ${step.appName}"
                            )
                        } else {
                            log.add("Opened Play Store for ${step.appName}")
                        }
                    } else {
                        log.add(if (launched) "Opened Play Store for ${step.appName}" else "Play Store launch failed")
                    }
                    launched
                }

                is ActionStep.TapCoordinates -> {
                    val acc = AssistantAccessibilityService.instance
                    val ok = acc?.tapAt(step.x, step.y) == true
                    log.add(if (ok) "Tapped ${step.label}" else "Accessibility Service required to tap")
                    ok
                }

                is ActionStep.ClickNodeText -> {
                    val acc = AssistantAccessibilityService.instance
                    val ok = acc?.clickNodeByText(step.targetText) == true
                    log.add(if (ok) "Tapped \"${step.targetText}\"" else "Could not find \"${step.targetText}\" on screen")
                    ok
                }

                is ActionStep.SwipeGesture -> {
                    val acc = AssistantAccessibilityService.instance
                    val ok = acc?.performSwipe(step.startX, step.startY, step.endX, step.endY) == true
                    log.add(if (ok) "Swiped ${step.label}" else "Accessibility Service required to swipe")
                    ok
                }

                is ActionStep.TypeText -> {
                    val acc = AssistantAccessibilityService.instance
                    val ok = acc?.typeText(step.text) == true
                    log.add(if (ok) "Typed text" else "No active editable field found")
                    ok
                }

                ActionStep.GlobalBack -> {
                    val acc = AssistantAccessibilityService.instance
                    val ok = acc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) == true
                    log.add(if (ok) "Navigated back" else "Accessibility Service required")
                    ok
                }

                ActionStep.GlobalHome -> {
                    val acc = AssistantAccessibilityService.instance
                    val ok = acc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) == true
                    log.add(if (ok) "Returned Home" else "Accessibility Service required")
                    ok
                }
            }
            if (!stepOk) allOk = false
            delay(250)
        }

        return ExecutionReport(
            success = allOk,
            message = log.joinToString(". ")
        )
    }
}
