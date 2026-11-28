package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ListeningState
import com.example.data.PlannedAction
import com.example.data.SafetyMode
import com.example.ui.theme.AmberAutonomous
import com.example.ui.theme.AmberAutonomousContainer
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CobaltIndigo
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedOutline
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.EmeraldSafeContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.sin

@Composable
fun VoiceTelemetryHero(
    assistantName: String,
    wakePhrase: String,
    listeningState: ListeningState,
    statusBanner: String,
    serviceRunning: Boolean,
    onMicTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val stateColor = when (listeningState) {
        ListeningState.ACTIVE_COMMAND -> ElectricCyan
        ListeningState.WAKE_LISTENING -> EmeraldSafe
        ListeningState.THINKING -> CobaltIndigo
        ListeningState.SPEAKING -> ElectricCyan
        ListeningState.AWAITING_CONFIRMATION -> AmberAutonomous
        ListeningState.IDLE -> TextSecondary
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(CarbonSurface)
            .border(1.dp, ElevatedOutline, RoundedCornerShape(24.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_nova_hero),
            contentDescription = "Voice telemetry backdrop",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
                .alpha(0.32f)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = assistantName.uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Wake phrase: \"$wakePhrase\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    stateColor.copy(alpha = 0.28f + 0.16f * pulse),
                                    ObsidianBg.copy(alpha = 0.9f)
                                )
                            )
                        )
                        .border(1.5.dp, stateColor, CircleShape)
                        .clickable { onMicTap() }
                        .testTag("hero_mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Speak command now",
                        tint = stateColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Custom Canvas Waveform Visualizer
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                val barCount = 28
                val spacing = size.width / barCount
                val centerY = size.height / 2f
                val activeMultiplier = when (listeningState) {
                    ListeningState.ACTIVE_COMMAND, ListeningState.SPEAKING -> 0.85f
                    ListeningState.THINKING -> 0.65f
                    ListeningState.WAKE_LISTENING -> 0.42f
                    ListeningState.AWAITING_CONFIRMATION -> 0.52f
                    ListeningState.IDLE -> 0.15f
                }

                for (i in 0 until barCount) {
                    val phase = (i * 0.45f) + (pulse * 6.28f)
                    val amp = ((sin(phase.toDouble()).toFloat() + 1f) / 2f) * activeMultiplier + 0.12f
                    val halfHeight = (size.height * 0.44f) * amp
                    val x = i * spacing + spacing / 2f
                    drawLine(
                        color = if (i % 2 == 0) stateColor else CobaltIndigo,
                        start = Offset(x, centerY - halfHeight),
                        end = Offset(x, centerY + halfHeight),
                        strokeWidth = 4.dp.toPx()
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (serviceRunning) stateColor else TextSecondary)
                )
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun SafetyModeSwitchCard(
    safetyMode: SafetyMode,
    onModeChange: (SafetyMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isFullPermission = safetyMode == SafetyMode.FULL_PERMISSION
    val accentColor = if (isFullPermission) AmberAutonomous else EmeraldSafe
    val containerColor = if (isFullPermission) AmberAutonomousContainer else EmeraldSafeContainer

    Surface(
        color = containerColor.copy(alpha = 0.55f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFullPermission) Icons.Default.Bolt else Icons.Default.Shield,
                    contentDescription = null,
                    tint = accentColor
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFullPermission) {
                        stringResource(R.string.safety_mode_full_title)
                    } else {
                        stringResource(R.string.safety_mode_safe_title)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isFullPermission) {
                        stringResource(R.string.safety_mode_full_desc)
                    } else {
                        stringResource(R.string.safety_mode_safe_desc)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            Switch(
                checked = isFullPermission,
                onCheckedChange = { full ->
                    onModeChange(if (full) SafetyMode.FULL_PERMISSION else SafetyMode.WITH_MY_PERMISSION)
                },
                modifier = Modifier.testTag("safety_mode_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBg,
                    checkedTrackColor = AmberAutonomous,
                    uncheckedThumbColor = ObsidianBg,
                    uncheckedTrackColor = EmeraldSafe
                )
            )
        }
    }
}

@Composable
fun InAppConfirmationCard(
    pendingAction: PlannedAction,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SlateSurfaceVariant,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, AmberAutonomous, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Permission Required: ${pendingAction.title}",
                style = MaterialTheme.typography.titleMedium,
                color = AmberAutonomous
            )
            pendingAction.steps.forEachIndexed { idx, step ->
                Text(
                    text = "${idx + 1}. ${step.description}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = TextPrimary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_cancel_button"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralDanger)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_execute_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSafe,
                        contentColor = ObsidianBg
                    )
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Confirm", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
