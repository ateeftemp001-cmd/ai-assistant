package com.example.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.PixelFormat
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.AssistantPreferences
import com.example.data.ListeningState
import com.example.data.SafetyMode
import com.example.engine.AssistantStateBus
import com.example.ui.theme.AmberAutonomous
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedOutline
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NovaVoiceTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

class OverlayManager(
    private val context: Context,
    private val preferences: AssistantPreferences
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    fun show() {
        if (!Settings.canDrawOverlays(context)) return
        if (composeView != null) return

        val owner = OverlayLifecycleOwner()
        owner.onCreate()
        owner.onResume()
        lifecycleOwner = owner

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 140
        }
        layoutParams = params

        val view = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                NovaVoiceTheme {
                    FloatingAssistantOverlay(
                        preferences = preferences,
                        onDrag = { dx, dy ->
                            params.x += dx.roundToInt()
                            params.y += dy.roundToInt()
                            runCatching { windowManager.updateViewLayout(this, params) }
                        },
                        onCopyCode = { code ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("NovaVoice Code Fix", code))
                        }
                    )
                }
            }
        }
        composeView = view
        runCatching { windowManager.addView(view, params) }
    }

    fun hide() {
        val view = composeView ?: return
        runCatching { windowManager.removeView(view) }
        composeView = null
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        layoutParams = null
    }
}

@Composable
private fun FloatingAssistantOverlay(
    preferences: AssistantPreferences,
    onDrag: (Float, Float) -> Unit,
    onCopyCode: (String) -> Unit
) {
    val overlayState by AssistantStateBus.overlayState.collectAsStateWithLifecycle()
    val settings by preferences.settings.collectAsStateWithLifecycle()
    var copiedCode by remember(overlayState.codeSolution) { mutableStateOf(false) }

    val isAutonomous = settings.safetyMode == SafetyMode.FULL_PERMISSION
    val accent = when {
        overlayState.pendingAction != null -> AmberAutonomous
        overlayState.listeningState == ListeningState.ACTIVE_COMMAND -> ElectricCyan
        isAutonomous -> AmberAutonomous
        else -> EmeraldSafe
    }

    Column(
        modifier = Modifier.widthIn(min = 200.dp, max = 336.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Draggable Floating Pill
        Surface(
            color = ObsidianBg.copy(alpha = 0.94f),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 8.dp,
            modifier = Modifier
                .border(1.5.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(28.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { AssistantStateBus.onTriggerActiveListening?.invoke() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Tap to speak",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = settings.assistantName,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = overlayState.statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 11.sp,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { AssistantStateBus.toggleOverlayExpanded() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (overlayState.expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle overlay panel",
                        tint = TextSecondary
                    )
                }
            }
        }

        // Expanded Bubble: Safety Switch + Confirmation Card + Code Fix Card
        AnimatedVisibility(
            visible = overlayState.expanded ||
                overlayState.pendingAction != null ||
                overlayState.codeSolution != null ||
                overlayState.chatResponse != null
        ) {
            Surface(
                color = CarbonSurface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElevatedOutline, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick Safety Mode Switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SlateSurfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isAutonomous) Icons.Default.Bolt else Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (isAutonomous) AmberAutonomous else EmeraldSafe,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isAutonomous) "Full Permission" else "With My Permission",
                                style = MaterialTheme.typography.labelLarge,
                                fontSize = 12.sp,
                                color = TextPrimary
                            )
                        }
                        Switch(
                            checked = isAutonomous,
                            onCheckedChange = { checked ->
                                preferences.updateSafetyMode(
                                    if (checked) SafetyMode.FULL_PERMISSION else SafetyMode.WITH_MY_PERMISSION
                                )
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianBg,
                                checkedTrackColor = AmberAutonomous,
                                uncheckedThumbColor = TextPrimary,
                                uncheckedTrackColor = EmeraldSafe.copy(alpha = 0.45f)
                            )
                        )
                    }

                    // Action Confirmation Dialog inside Floating Overlay
                    val pending = overlayState.pendingAction
                    if (pending != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianBg)
                                .border(1.dp, AmberAutonomous.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Confirm Action: ${pending.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = AmberAutonomous
                            )
                            pending.steps.forEachIndexed { idx, step ->
                                Text(
                                    text = "${idx + 1}. ${step.description}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = "Say \"Yes\" or \"Confirm\" or tap below:",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { AssistantStateBus.onCancelPendingAction?.invoke() },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralDanger)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                                Button(
                                    onClick = { AssistantStateBus.onConfirmPendingAction?.invoke() },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldSafe,
                                        contentColor = ObsidianBg
                                    )
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Confirm", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // AI Chat / Multimodal Code Solution Card
                    if (overlayState.chatResponse != null || overlayState.codeSolution != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianBg)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${settings.assistantName} Response",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ElectricCyan
                                )
                                IconButton(
                                    onClick = { AssistantStateBus.dismissFloatingSolution() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Dismiss response",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            overlayState.chatResponse?.let { resp ->
                                Text(
                                    text = resp,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    modifier = Modifier
                                        .heightIn(max = 140.dp)
                                        .verticalScroll(rememberScrollState())
                                )
                            }

                            overlayState.codeSolution?.let { code ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 170.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF06090F))
                                        .border(1.dp, ElevatedOutline, RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = code,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = ElectricCyan
                                    )
                                }

                                Button(
                                    onClick = {
                                        onCopyCode(code)
                                        copiedCode = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = ObsidianBg
                                    )
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Copy code",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (copiedCode) "Copied to Clipboard!" else "Copy Code",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (overlayState.lastTranscript.isNotBlank() && pending == null) {
                        Text(
                            text = "Heard: \"${overlayState.lastTranscript}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 11.sp,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private class OverlayLifecycleOwner : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val viewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(Bundle())
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }

    fun onResume() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
    }
}
