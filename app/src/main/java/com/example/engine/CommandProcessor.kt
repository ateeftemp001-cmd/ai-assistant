package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import com.example.data.ActionStep
import com.example.data.AssistantPreferences
import com.example.data.ListeningState
import com.example.data.PlannedAction
import com.example.data.SafetyMode
import com.example.service.AssistantAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class CommandOutcome(
    val spokenResponse: String,
    val displayResponse: String,
    val codeBlock: String? = null,
    val modeTag: String = "Offline",
    val pendingConfirmation: PlannedAction? = null
)

class CommandProcessor(
    private val context: Context,
    private val preferences: AssistantPreferences
) {
    private val appLauncher = AppLauncherHelper(context)
    private val actionExecutor = ActionExecutor(context)
    private val geminiClient = GeminiClient()

    suspend fun processCommand(rawInput: String): CommandOutcome {
        val settings = preferences.settings.value
        val cleaned = stripWakeWord(rawInput, settings.wakePhrase, settings.assistantName).trim()
        if (cleaned.isBlank()) {
            return CommandOutcome(
                spokenResponse = "Yes, I'm listening. How can I help?",
                displayResponse = "Listening for your command..."
            )
        }

        val lower = cleaned.lowercase(Locale.US)

        // Check if waiting for confirmation via voice
        val currentPending = AssistantStateBus.overlayState.value.pendingAction
        if (currentPending != null) {
            if (isAffirmative(lower)) {
                return executeConfirmedAction(currentPending)
            }
            if (isNegative(lower)) {
                AssistantStateBus.setPendingAction(null)
                AssistantStateBus.setStatusBanner("Action cancelled")
                return CommandOutcome(
                    spokenResponse = "Cancelled.",
                    displayResponse = "Cancelled: ${currentPending.title}"
                )
            }
        }

        // 1. Offline App Launch: "open <app>" / "launch <app>"
        val openMatch = Regex("^(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (openMatch != null) {
            val targetName = openMatch.groupValues[1].trim()
            val matchedApp = appLauncher.findBestMatchingApp(targetName)
            if (matchedApp != null) {
                val plan = PlannedAction(
                    id = UUID.randomUUID().toString(),
                    title = "Open ${matchedApp.label}",
                    steps = listOf(ActionStep.OpenApp(matchedApp.label, matchedApp.packageName)),
                    spokenSummary = "open ${matchedApp.label}"
                )
                return gateOrExecute(plan, settings.safetyMode)
            } else {
                val fallbackMsg = "I couldn't find an installed app named $targetName."
                return CommandOutcome(fallbackMsg, fallbackMsg)
            }
        }

        // 2. Offline App Close: "close app" / "close <app>"
        val closeMatch = Regex("^close(?:\\s+(?:the\\s+)?(?:current\\s+)?app|\\s+(.+))?$", RegexOption.IGNORE_CASE).find(cleaned)
        if (closeMatch != null && (lower.startsWith("close"))) {
            val targetApp = closeMatch.groupValues.getOrNull(1)?.trim()?.takeIf {
                it.isNotBlank() && it.lowercase() != "this" && it.lowercase() != "it"
            }
            val plan = PlannedAction(
                id = UUID.randomUUID().toString(),
                title = if (targetApp != null) "Close $targetApp" else "Close Current App",
                steps = listOf(ActionStep.CloseApp(targetApp)),
                spokenSummary = if (targetApp != null) "close $targetApp" else "close the current app"
            )
            return gateOrExecute(plan, settings.safetyMode)
        }

        // 3. Offline Download / Install App: "download <app>" / "install <app>"
        val installMatch = Regex("^(?:download|install)\\s+(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (installMatch != null) {
            val appName = installMatch.groupValues[1].trim()
            val plan = PlannedAction(
                id = UUID.randomUUID().toString(),
                title = "Install $appName",
                steps = listOf(ActionStep.PlayStoreInstall(appName)),
                spokenSummary = "search Play Store and install $appName"
            )
            return gateOrExecute(plan, settings.safetyMode)
        }

        // 4. Offline YouTube Search
        val ytMatch = Regex("^(?:search\\s+youtube\\s+(?:for\\s+)?|youtube\\s+search\\s+|play\\s+on\\s+youtube\\s+)(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (ytMatch != null) {
            val query = ytMatch.groupValues[1].trim()
            val plan = PlannedAction(
                id = UUID.randomUUID().toString(),
                title = "YouTube Search",
                steps = listOf(ActionStep.YouTubeSearch(query)),
                spokenSummary = "search YouTube for $query"
            )
            return gateOrExecute(plan, settings.safetyMode)
        }

        // 5. Offline Web Search
        val searchMatch = Regex("^(?:search(?:\\s+the\\s+web|\\s+google)?\\s+(?:for\\s+)?|google\\s+)(.+)$", RegexOption.IGNORE_CASE).find(cleaned)
        if (searchMatch != null) {
            val query = searchMatch.groupValues[1].trim()
            val plan = PlannedAction(
                id = UUID.randomUUID().toString(),
                title = "Web Search",
                steps = listOf(ActionStep.WebSearch(query)),
                spokenSummary = "search the web for $query"
            )
            return gateOrExecute(plan, settings.safetyMode)
        }

        // 6. Basic Navigation
        if (lower == "go back" || lower == "back") {
            return gateOrExecute(
                PlannedAction(UUID.randomUUID().toString(), "Navigate Back", listOf(ActionStep.GlobalBack), "go back"),
                settings.safetyMode
            )
        }
        if (lower == "go home" || lower == "home screen") {
            return gateOrExecute(
                PlannedAction(UUID.randomUUID().toString(), "Go Home", listOf(ActionStep.GlobalHome), "go to the home screen"),
                settings.safetyMode
            )
        }

        // 7. Screen Coding Problem Solver ("see my screen and solve my coding problem")
        val isCodingRequest = lower.contains("coding problem") ||
            lower.contains("solve my code") ||
            lower.contains("fix this code") ||
            lower.contains("debug my screen") ||
            (lower.contains("code") && (lower.contains("screen") || lower.contains("error") || lower.contains("bug")))
        if (isCodingRequest) {
            return handleScreenCodingProblem(cleaned)
        }

        // 8. "Do what is written on screen" / "Read screen" / "Follow screen instructions"
        val isScreenInstruction = lower.contains("written on screen") ||
            lower.contains("on the screen") ||
            lower.contains("on my screen") ||
            lower.contains("read screen") ||
            lower.contains("screen instruction")
        if (isScreenInstruction) {
            return handleScreenActionRequest(cleaned)
        }

        // 9. Optional Gemini Conversational Chat (if API Key configured)
        if (settings.geminiApiKey.isNotBlank()) {
            AssistantStateBus.setListeningState(ListeningState.THINKING)
            val result = geminiClient.askGemini(
                apiKey = settings.geminiApiKey,
                assistantName = settings.assistantName,
                userPrompt = cleaned,
                screenText = null,
                screenshotBitmap = null,
                isCodingProblem = false
            )
            if (result.error == null) {
                if (result.codeBlock != null) {
                    AssistantStateBus.showFloatingSolution(result.explanation, result.codeBlock)
                }
                return CommandOutcome(
                    spokenResponse = result.explanation,
                    displayResponse = result.explanation,
                    codeBlock = result.codeBlock,
                    modeTag = "Gemini 2.5 Flash"
                )
            } else {
                val fallback = handleOfflineConversation(cleaned, settings.assistantName)
                return fallback.copy(
                    displayResponse = "${fallback.displayResponse}\n\n(Gemini fallback: ${result.error})"
                )
            }
        }

        // 10. Offline Conversational Fallback (zero API keys)
        return handleOfflineConversation(cleaned, settings.assistantName)
    }

    suspend fun executeConfirmedAction(action: PlannedAction): CommandOutcome {
        AssistantStateBus.setPendingAction(null)
        val settings = preferences.settings.value
        val report = actionExecutor.execute(
            action = action,
            isAutonomousMode = settings.safetyMode == SafetyMode.FULL_PERMISSION
        )
        val msg = if (report.success) "Done. ${report.message}" else "Partial result: ${report.message}"
        AssistantStateBus.setStatusBanner(msg)
        return CommandOutcome(
            spokenResponse = msg,
            displayResponse = msg,
            modeTag = "Executed"
        )
    }

    private suspend fun gateOrExecute(plan: PlannedAction, safetyMode: SafetyMode): CommandOutcome {
        return if (safetyMode == SafetyMode.FULL_PERMISSION) {
            val report = actionExecutor.execute(plan, isAutonomousMode = true)
            val text = if (report.success) report.message else "Action warning: ${report.message}"
            AssistantStateBus.setStatusBanner(text)
            CommandOutcome(
                spokenResponse = text,
                displayResponse = text,
                modeTag = "Autonomous"
            )
        } else {
            AssistantStateBus.setPendingAction(plan)
            val prompt = "Ready to ${plan.spokenSummary}. Say Confirm or tap Confirm to proceed."
            CommandOutcome(
                spokenResponse = prompt,
                displayResponse = prompt,
                modeTag = "Awaiting Permission",
                pendingConfirmation = plan
            )
        }
    }

    private suspend fun handleScreenCodingProblem(userPrompt: String): CommandOutcome {
        val settings = preferences.settings.value
        val snapshot = captureScreenContext()

        if (settings.geminiApiKey.isNotBlank()) {
            AssistantStateBus.setListeningState(ListeningState.THINKING)
            val result = geminiClient.askGemini(
                apiKey = settings.geminiApiKey,
                assistantName = settings.assistantName,
                userPrompt = userPrompt,
                screenText = snapshot.combinedText,
                screenshotBitmap = snapshot.bitmap,
                isCodingProblem = true
            )
            snapshot.bitmap?.recycle()

            if (result.error == null) {
                AssistantStateBus.showFloatingSolution(result.explanation, result.codeBlock)
                return CommandOutcome(
                    spokenResponse = result.explanation,
                    displayResponse = result.explanation,
                    codeBlock = result.codeBlock,
                    modeTag = "Gemini 2.5 Flash"
                )
            }
            return CommandOutcome(
                spokenResponse = "Gemini could not analyze the screen: ${result.error}",
                displayResponse = "Gemini error: ${result.error}\n\nCaptured screen text:\n${snapshot.combinedText.take(600)}",
                modeTag = "Offline Fallback"
            )
        }

        // Offline ML Kit / Accessibility diagnostic when no API key is configured
        val text = snapshot.combinedText
        snapshot.bitmap?.recycle()
        if (text.isBlank()) {
            val msg = "No screen text detected. Enable Accessibility Service or Screen Capture, and optionally add a free Gemini API key in Settings for full multimodal code fixes."
            return CommandOutcome(msg, msg)
        }

        val diagnostic = buildOfflineCodeHint(text)
        AssistantStateBus.showFloatingSolution(diagnostic, text.take(800))
        return CommandOutcome(
            spokenResponse = "I read the code on your screen offline. Check the floating overlay for diagnostics, or add a free Gemini API key in Settings for a complete generated fix.",
            displayResponse = diagnostic,
            codeBlock = text.take(800),
            modeTag = "Offline OCR"
        )
    }

    private suspend fun handleScreenActionRequest(userPrompt: String): CommandOutcome {
        val settings = preferences.settings.value
        val snapshot = captureScreenContext()

        // If Gemini API key is configured, let Gemini plan concrete tap/type steps
        if (settings.geminiApiKey.isNotBlank() && (snapshot.combinedText.isNotBlank() || snapshot.bitmap != null)) {
            AssistantStateBus.setListeningState(ListeningState.THINKING)
            val result = geminiClient.askGemini(
                apiKey = settings.geminiApiKey,
                assistantName = settings.assistantName,
                userPrompt = userPrompt,
                screenText = snapshot.combinedText,
                screenshotBitmap = snapshot.bitmap,
                isCodingProblem = false
            )
            snapshot.bitmap?.recycle()

            if (result.error == null) {
                val steps = mutableListOf<ActionStep>()
                result.suggestedTypeText?.let { steps.add(ActionStep.TypeText(it)) }
                result.suggestedTapLabels.forEach { steps.add(ActionStep.ClickNodeText(it)) }

                if (steps.isNotEmpty()) {
                    val plan = PlannedAction(
                        id = UUID.randomUUID().toString(),
                        title = "Execute On-Screen Instructions",
                        steps = steps,
                        spokenSummary = steps.joinToString(", ") { it.description }
                    )
                    return gateOrExecute(plan, settings.safetyMode)
                }

                AssistantStateBus.showFloatingSolution(result.explanation, result.codeBlock)
                return CommandOutcome(
                    spokenResponse = result.explanation,
                    displayResponse = result.explanation,
                    codeBlock = result.codeBlock,
                    modeTag = "Gemini 2.5 Flash"
                )
            }
        } else {
            snapshot.bitmap?.recycle()
        }

        // Purely offline screen instruction parser using Accessibility UI tree + ML Kit OCR
        val text = snapshot.combinedText
        if (text.isBlank()) {
            val msg = "I couldn't read any on-screen text yet. Enable Accessibility Service or Screen Capture in Setup."
            return CommandOutcome(msg, msg)
        }

        val offlineSteps = inferOfflineScreenSteps(text)
        if (offlineSteps.isNotEmpty()) {
            val plan = PlannedAction(
                id = UUID.randomUUID().toString(),
                title = "On-Screen Action",
                steps = offlineSteps,
                spokenSummary = offlineSteps.joinToString(" then ") { it.description }
            )
            return gateOrExecute(plan, settings.safetyMode)
        }

        val summary = "On-screen text read offline:\n${text.take(450)}"
        AssistantStateBus.showFloatingSolution(summary, null)
        return CommandOutcome(
            spokenResponse = "Here is what I found on your screen: ${text.take(160)}",
            displayResponse = summary,
            modeTag = "Offline OCR"
        )
    }

    private suspend fun captureScreenContext(): ScreenContext {
        val accText = AssistantAccessibilityService.instance?.extractScreenTextSummary().orEmpty()
        var bitmap: Bitmap? = null
        var ocrText = ""
        if (ScreenCaptureManager.isPermissionGranted) {
            bitmap = ScreenCaptureManager.captureScreenBitmap(context)
            if (bitmap != null) {
                ocrText = ScreenCaptureManager.recognizeTextFromBitmap(bitmap)
            }
        }
        val combined = buildString {
            if (accText.isNotBlank()) {
                append("Accessibility UI Tree:\n$accText\n\n")
            }
            if (ocrText.isNotBlank()) {
                append("ML Kit Screen OCR:\n$ocrText")
            }
        }.trim()
        return ScreenContext(combinedText = combined, bitmap = bitmap)
    }

    private fun inferOfflineScreenSteps(screenText: String): List<ActionStep> {
        val lower = screenText.lowercase(Locale.US)
        val steps = mutableListOf<ActionStep>()

        val tapTriggers = listOf(
            "tap ", "click ", "press ", "select "
        )
        for (line in screenText.lines()) {
            val cleanLine = line.trim()
            val lowerLine = cleanLine.lowercase(Locale.US)
            for (trigger in tapTriggers) {
                if (lowerLine.contains(trigger)) {
                    val target = cleanLine.substringAfter(trigger, "")
                        .replace(Regex("[\"'\\[\\]]"), "")
                        .split(" ", limit = 4)
                        .take(3)
                        .joinToString(" ")
                        .trim()
                    if (target.length >= 2) {
                        steps.add(ActionStep.ClickNodeText(target))
                        break
                    }
                }
            }
        }

        if (steps.isEmpty()) {
            val commonButtons = listOf("Continue", "Next", "Submit", "Confirm", "Allow", "Install", "Accept", "OK")
            val match = commonButtons.firstOrNull { btn ->
                lower.contains("[button: ${btn.lowercase()}]")
            }
            if (match != null) {
                steps.add(ActionStep.ClickNodeText(match))
            }
        }
        return steps.take(3)
    }

    private fun buildOfflineCodeHint(text: String): String {
        val hints = mutableListOf<String>()
        if (text.contains("NullPointerException", true) || text.contains("null", true)) {
            hints.add("Possible null reference detected. Add safe call `?.` or null check before dereferencing.")
        }
        if (text.contains("SyntaxError", true) || text.contains("expected", true)) {
            hints.add("Syntax error reported on screen. Check missing parentheses, braces, or semicolons near the highlighted line.")
        }
        if (text.contains("IndexOutOfBounds", true) || text.contains("RangeError", true)) {
            hints.add("Index out of bounds detected. Verify loop bounds (`< size` instead of `<= size`).")
        }
        if (text.contains("Unresolved reference", true) || text.contains("cannot find symbol", true)) {
            hints.add("Missing import or misspelled identifier detected.")
        }
        if (hints.isEmpty()) {
            hints.add("Captured screen code offline via ML Kit & Accessibility. Paste a free Gemini API key in Settings for full AI solution generation.")
        }
        return hints.joinToString("\n• ", prefix = "• ")
    }

    private fun handleOfflineConversation(input: String, assistantName: String): CommandOutcome {
        val lower = input.lowercase(Locale.US)
        val reply = when {
            lower.contains("time") -> {
                val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                "It is $time."
            }
            lower.contains("date") || lower.contains("day is it") -> {
                val date = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
                "Today is $date."
            }
            lower.contains("who are you") || lower.contains("your name") -> {
                "I am $assistantName, your hands-free voice and screen-action assistant."
            }
            lower.contains("what can you do") || lower.contains("help") -> {
                "I can open or close apps, search the web or YouTube, install apps from Play Store, read and act on your screen offline, or solve coding problems when you add an optional Gemini API key."
            }
            lower.contains("hello") || lower.contains("hi") || lower.contains("hey") -> {
                "Hello! Say a command like Open YouTube, Search Kotlin Compose, or Read Screen."
            }
            else -> {
                "Offline mode heard: \"$input\". Try \"Open [app]\", \"Search [topic]\", \"Read screen\", or add a free Gemini API key in Settings for full conversational AI."
            }
        }
        return CommandOutcome(spokenResponse = reply, displayResponse = reply, modeTag = "Offline")
    }

    private fun stripWakeWord(raw: String, wakePhrase: String, assistantName: String): String {
        var result = raw.trim()
        val candidates = listOf(wakePhrase, "hey $assistantName", "ok $assistantName", assistantName)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        for (candidate in candidates) {
            if (result.lowercase().startsWith(candidate.lowercase())) {
                result = result.drop(candidate.length).trimStart(',', ' ', ':', '.')
                break
            }
        }
        return result
    }

    private fun isAffirmative(lower: String): Boolean {
        val words = listOf("yes", "confirm", "proceed", "go ahead", "do it", "okay", "ok", "approve")
        return words.any { lower == it || lower.startsWith("$it ") }
    }

    private fun isNegative(lower: String): Boolean {
        val words = listOf("no", "cancel", "stop", "abort", "nevermind", "deny")
        return words.any { lower == it || lower.startsWith("$it ") }
    }

    private data class ScreenContext(
        val combinedText: String,
        val bitmap: Bitmap?
    )
}
