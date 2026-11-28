package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.AssistantSettings
import com.example.data.ListeningState
import com.example.data.PermissionStatus
import com.example.data.PlannedAction
import com.example.data.SafetyMode
import com.example.ui.components.InAppConfirmationCard
import com.example.ui.components.SafetyModeSwitchCard
import com.example.ui.components.VoiceTelemetryHero
import com.example.ui.theme.AmberAutonomous
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CobaltIndigo
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedOutline
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CommandCenterScreen(
    settings: AssistantSettings,
    listeningState: ListeningState,
    serviceRunning: Boolean,
    statusBanner: String,
    lastTranscript: String,
    permissionStatus: PermissionStatus,
    pendingAction: PlannedAction?,
    onToggleService: () -> Unit,
    onSpeakNow: () -> Unit,
    onSafetyModeChange: (SafetyMode) -> Unit,
    onSubmitCommand: (String) -> Unit,
    onConfirmAction: (PlannedAction) -> Unit,
    onCancelAction: () -> Unit,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    var commandText by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            VoiceTelemetryHero(
                assistantName = settings.assistantName,
                wakePhrase = settings.wakePhrase,
                listeningState = listeningState,
                statusBanner = statusBanner,
                serviceRunning = serviceRunning,
                onMicTap = onSpeakNow
            )

            // First-launch setup nudge if core permissions missing
            if (!permissionStatus.allGranted) {
                Surface(
                    color = SlateSurfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    onClick = onOpenPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmberAutonomous.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .testTag("setup_banner_button")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = AmberAutonomous
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Setup Checklist: ${permissionStatus.grantedCount}/6 Ready",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Tap to grant Microphone, Overlay, Accessibility, and Screen Capture.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Two Safety Modes Switch
            SafetyModeSwitchCard(
                safetyMode = settings.safetyMode,
                onModeChange = onSafetyModeChange
            )

            // In-App Confirmation Card if pending action exists
            if (pendingAction != null) {
                InAppConfirmationCard(
                    pendingAction = pendingAction,
                    onConfirm = { onConfirmAction(pendingAction) },
                    onCancel = onCancelAction
                )
            }

            // Primary Wake-Word Foreground Service Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onToggleService,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp)
                        .testTag("toggle_wake_service_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (serviceRunning) CoralDanger else ElectricCyan,
                        contentColor = if (serviceRunning) TextPrimary else ObsidianBg
                    )
                ) {
                    Icon(
                        imageVector = if (serviceRunning) Icons.Default.Stop else Icons.Default.Hearing,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (serviceRunning) "Stop Listening" else "Start Wake Word",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onSpeakNow,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("speak_command_button"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Ask Now")
                }
            }

            // Manual Command Bar (works offline or with Gemini)
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElevatedOutline, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Send Voice or Text Command",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        placeholder = {
                            Text(
                                "e.g. \"Open YouTube\" or \"See my screen and solve my coding problem\"",
                                color = TextSecondary
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandText.isNotBlank()) {
                                    onSubmitCommand(commandText)
                                    commandText = ""
                                }
                            }
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    if (commandText.isNotBlank()) {
                                        onSubmitCommand(commandText)
                                        commandText = ""
                                    }
                                },
                                modifier = Modifier.testTag("send_command_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send command",
                                    tint = ElectricCyan
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = ElevatedOutline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("command_input_field")
                    )

                    if (lastTranscript.isNotBlank()) {
                        Text(
                            text = "Last input: \"$lastTranscript\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Quick Action Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Voice Intents",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickCommandChip(
                        label = "Open YouTube",
                        icon = Icons.Default.Smartphone,
                        onClick = { onSubmitCommand("Open YouTube") }
                    )
                    QuickCommandChip(
                        label = "Read Screen",
                        icon = Icons.Default.Visibility,
                        onClick = { onSubmitCommand("Do what is written on screen") }
                    )
                    QuickCommandChip(
                        label = "Solve Screen Code",
                        icon = Icons.Default.Code,
                        onClick = { onSubmitCommand("See my screen and solve my coding problem") }
                    )
                    QuickCommandChip(
                        label = "Search Compose Docs",
                        icon = Icons.Default.Search,
                        onClick = { onSubmitCommand("Search Jetpack Compose Material 3") }
                    )
                }
            }

            // Engine Mode Telemetry Card
            Surface(
                color = SlateSurfaceVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (settings.geminiApiKey.isBlank()) {
                                "Offline Hybrid Engine Active"
                            } else {
                                "Gemini 2.5 Flash Connected"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (settings.geminiApiKey.isBlank()) EmeraldSafe else CobaltIndigo
                        )
                        Text(
                            text = if (settings.geminiApiKey.isBlank()) {
                                "App launch, close, search, Play Store & ML Kit screen OCR work offline. Add a free Gemini key in Settings for multimodal AI."
                            } else {
                                "Full conversational AI + multimodal coding problem solver enabled."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun QuickCommandChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, color = TextPrimary) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp)
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = CarbonSurface
        ),
        border = AssistChipDefaults.assistChipBorder(
            enabled = true,
            borderColor = ElevatedOutline
        )
    )
}
