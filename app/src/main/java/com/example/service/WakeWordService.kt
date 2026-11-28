package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AssistantPreferences
import com.example.data.ListeningState
import com.example.engine.AssistantStateBus
import com.example.engine.CommandProcessor
import com.example.engine.ScreenCaptureManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

class WakeWordService : Service(), TextToSpeech.OnInitListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var preferences: AssistantPreferences
    private lateinit var commandProcessor: CommandProcessor
    private var overlayManager: OverlayManager? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var isSpeaking = false
    private var isListeningActive = false
    private var shouldKeepRunning = false
    private var currentMode = ListeningState.WAKE_LISTENING
    private var consecutiveErrors = 0

    override fun onCreate() {
        super.onCreate()
        preferences = AssistantPreferences(applicationContext)
        commandProcessor = CommandProcessor(applicationContext, preferences)
        overlayManager = OverlayManager(applicationContext, preferences)
        createNotificationChannel()
        textToSpeech = TextToSpeech(applicationContext, this)
        setupBusCallbacks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAssistantService()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_OVERLAY -> {
                updateForegroundNotification()
                if (preferences.settings.value.overlayBubbleEnabled) {
                    overlayManager?.show()
                } else {
                    overlayManager?.hide()
                }
                return START_STICKY
            }
            ACTION_TRIGGER_ACTIVE -> {
                startForegroundWithCapabilities()
                AssistantStateBus.setServiceRunning(true)
                if (preferences.settings.value.overlayBubbleEnabled) {
                    overlayManager?.show()
                }
                enterActiveListening()
                return START_STICKY
            }
        }

        startForegroundWithCapabilities()
        shouldKeepRunning = true
        AssistantStateBus.setServiceRunning(true)
        preferences.updateContinuousListening(true)
        if (preferences.settings.value.overlayBubbleEnabled) {
            overlayManager?.show()
        }
        startWakeWordLoop()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        shouldKeepRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        overlayManager?.hide()
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        AssistantStateBus.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            textToSpeech?.language = Locale.getDefault()
            ttsReady = true
            textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                    mainHandler.post {
                        AssistantStateBus.setListeningState(ListeningState.SPEAKING)
                        destroyRecognizer()
                    }
                }

                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    mainHandler.post {
                        if (shouldKeepRunning) {
                            val nextMode = if (AssistantStateBus.overlayState.value.pendingAction != null) {
                                ListeningState.AWAITING_CONFIRMATION
                            } else {
                                ListeningState.WAKE_LISTENING
                            }
                            currentMode = nextMode
                            scheduleListenRestart(250L)
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    mainHandler.post {
                        if (shouldKeepRunning) scheduleListenRestart(400L)
                    }
                }
            })
        }
    }

    private fun setupBusCallbacks() {
        AssistantStateBus.onTriggerActiveListening = {
            enterActiveListening()
        }
        AssistantStateBus.onConfirmPendingAction = {
            val pending = AssistantStateBus.overlayState.value.pendingAction
            if (pending != null) {
                serviceScope.launch {
                    val outcome = commandProcessor.executeConfirmedAction(pending)
                    AssistantStateBus.addAssistantMessage(outcome.displayResponse, outcome.codeBlock, outcome.modeTag)
                    speakResponse(outcome.spokenResponse)
                }
            }
        }
        AssistantStateBus.onCancelPendingAction = {
            AssistantStateBus.setPendingAction(null)
            AssistantStateBus.setStatusBanner("Action cancelled")
            speakResponse("Cancelled.")
        }
        AssistantStateBus.onSubmitTextCommand = { text ->
            handleRecognizedCommand(text)
        }
        AssistantStateBus.onStopSpeaking = {
            isSpeaking = false
            runCatching { textToSpeech?.stop() }
            if (shouldKeepRunning) {
                currentMode = ListeningState.WAKE_LISTENING
                scheduleListenRestart(200L)
            } else {
                AssistantStateBus.setListeningState(ListeningState.IDLE)
            }
        }
    }

    private fun startWakeWordLoop() {
        currentMode = ListeningState.WAKE_LISTENING
        val wakePhrase = preferences.settings.value.wakePhrase
        AssistantStateBus.setListeningState(ListeningState.WAKE_LISTENING)
        AssistantStateBus.setStatusBanner("Listening for \"$wakePhrase\"")
        scheduleListenRestart(150L)
    }

    private fun enterActiveListening() {
        currentMode = ListeningState.ACTIVE_COMMAND
        AssistantStateBus.setListeningState(ListeningState.ACTIVE_COMMAND)
        AssistantStateBus.setStatusBanner("Listening for command...")
        if (isSpeaking) {
            runCatching { textToSpeech?.stop() }
            isSpeaking = false
        }
        destroyRecognizer()
        scheduleListenRestart(100L)
    }

    private fun scheduleListenRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartListeningRunnable)
        mainHandler.postDelayed(restartListeningRunnable, delayMs)
    }

    private val restartListeningRunnable = Runnable {
        if (!shouldKeepRunning && currentMode != ListeningState.ACTIVE_COMMAND) return@Runnable
        if (isSpeaking) return@Runnable
        startSpeechRecognition()
    }

    private fun startSpeechRecognition() {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!micGranted || !SpeechRecognizer.isRecognitionAvailable(this)) {
            AssistantStateBus.setStatusBanner("Microphone or speech engine unavailable")
            return
        }

        if (isListeningActive) return

        destroyRecognizer()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(applicationContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListeningActive = true
                consecutiveErrors = 0
                AssistantStateBus.setListeningState(currentMode)
                val wakePhrase = preferences.settings.value.wakePhrase
                val status = when (currentMode) {
                    ListeningState.WAKE_LISTENING -> "Say \"$wakePhrase\"..."
                    ListeningState.ACTIVE_COMMAND -> "Speak your command..."
                    ListeningState.AWAITING_CONFIRMATION -> "Say Confirm or Cancel..."
                    else -> "Listening..."
                }
                AssistantStateBus.setStatusBanner(status)
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListeningActive = false
            }

            override fun onError(error: Int) {
                isListeningActive = false
                consecutiveErrors++
                val backoff = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 350L
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 900L
                    else -> (600L * consecutiveErrors.coerceAtMost(5))
                }
                if (currentMode == ListeningState.ACTIVE_COMMAND &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                ) {
                    currentMode = if (shouldKeepRunning) ListeningState.WAKE_LISTENING else ListeningState.IDLE
                }
                if (shouldKeepRunning) {
                    scheduleListenRestart(backoff)
                } else {
                    AssistantStateBus.setListeningState(ListeningState.IDLE)
                }
            }

            override fun onResults(results: Bundle?) {
                isListeningActive = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val bestText = matches.firstOrNull()?.trim().orEmpty()
                if (bestText.isNotBlank()) {
                    AssistantStateBus.setLastTranscript(bestText)
                    onTranscriptReceived(bestText)
                } else if (shouldKeepRunning) {
                    scheduleListenRestart(300L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotBlank()) {
                    AssistantStateBus.setLastTranscript(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        runCatching { recognizer.startListening(intent) }
    }

    private fun onTranscriptReceived(transcript: String) {
        val settings = preferences.settings.value
        val lower = transcript.lowercase(Locale.US)
        val wakeLower = settings.wakePhrase.lowercase(Locale.US)
        val nameLower = settings.assistantName.lowercase(Locale.US)

        when (currentMode) {
            ListeningState.WAKE_LISTENING -> {
                val hasWakeWord = lower.contains(wakeLower) ||
                    (nameLower.length >= 3 && lower.contains(nameLower))
                if (hasWakeWord) {
                    val remainder = extractAfterWakePhrase(transcript, settings.wakePhrase, settings.assistantName)
                    if (remainder.length >= 3) {
                        handleRecognizedCommand(remainder)
                    } else {
                        currentMode = ListeningState.ACTIVE_COMMAND
                        speakResponse("I'm listening.")
                    }
                } else if (shouldKeepRunning) {
                    scheduleListenRestart(250L)
                }
            }

            ListeningState.ACTIVE_COMMAND,
            ListeningState.AWAITING_CONFIRMATION -> {
                handleRecognizedCommand(transcript)
            }

            else -> {
                if (shouldKeepRunning) {
                    currentMode = ListeningState.WAKE_LISTENING
                    scheduleListenRestart(250L)
                }
            }
        }
    }

    private fun handleRecognizedCommand(commandText: String) {
        AssistantStateBus.addUserMessage(commandText)
        AssistantStateBus.setListeningState(ListeningState.THINKING)
        AssistantStateBus.setStatusBanner("Processing: \"$commandText\"")

        serviceScope.launch {
            val outcome = commandProcessor.processCommand(commandText)
            AssistantStateBus.addAssistantMessage(
                text = outcome.displayResponse,
                codeBlock = outcome.codeBlock,
                modeTag = outcome.modeTag
            )
            currentMode = if (outcome.pendingConfirmation != null) {
                ListeningState.AWAITING_CONFIRMATION
            } else if (shouldKeepRunning) {
                ListeningState.WAKE_LISTENING
            } else {
                ListeningState.IDLE
            }
            speakResponse(outcome.spokenResponse)
        }
    }

    private fun speakResponse(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        if (preferences.settings.value.ttsEnabled && ttsReady) {
            isSpeaking = true
            AssistantStateBus.setListeningState(ListeningState.SPEAKING)
            textToSpeech?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } else if (shouldKeepRunning) {
            scheduleListenRestart(300L)
        } else {
            AssistantStateBus.setListeningState(ListeningState.IDLE)
        }
    }

    private fun extractAfterWakePhrase(raw: String, wakePhrase: String, assistantName: String): String {
        val lower = raw.lowercase(Locale.US)
        val candidates = listOf(wakePhrase.lowercase(Locale.US), assistantName.lowercase(Locale.US))
            .filter { it.isNotBlank() }
        for (phrase in candidates) {
            val idx = lower.indexOf(phrase)
            if (idx >= 0) {
                return raw.substring(idx + phrase.length).trim(' ', ',', '.', ':')
            }
        }
        return ""
    }

    private fun destroyRecognizer() {
        isListeningActive = false
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun stopAssistantService() {
        shouldKeepRunning = false
        preferences.updateContinuousListening(false)
        AssistantStateBus.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundWithCapabilities() {
        val notification = buildNotification()
        val type = computeForegroundServiceType()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun updateForegroundNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, computeForegroundServiceType())
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun computeForegroundServiceType(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ScreenCaptureManager.isPermissionGranted) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        return type
    }

    private fun buildNotification(): Notification {
        val settings = preferences.settings.value
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${settings.assistantName} Voice Assistant Active")
            .setContentText("Wake word: \"${settings.wakePhrase}\" • Tap to open")
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "nova_voice_assistant_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.action.START_WAKE_SERVICE"
        const val ACTION_STOP = "com.example.action.STOP_WAKE_SERVICE"
        const val ACTION_REFRESH_OVERLAY = "com.example.action.REFRESH_OVERLAY"
        const val ACTION_TRIGGER_ACTIVE = "com.example.action.TRIGGER_ACTIVE"

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }

        fun refreshCapabilities(context: Context) {
            if (!AssistantStateBus.serviceRunning.value) return
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_REFRESH_OVERLAY
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun triggerActiveListen(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_TRIGGER_ACTIVE
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
