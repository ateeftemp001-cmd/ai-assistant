package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PermissionStatus
import com.example.ui.theme.AmberAutonomous
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedOutline
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PermissionsChecklistScreen(
    status: PermissionStatus,
    onRequestMic: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestMediaProjection: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Permissions & Setup",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Grant each permission once using the one-tap deep links below for hands-free voice, floating overlay, and screen automation.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElevatedOutline, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Assistant Readiness",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${status.grantedCount} / 6",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (status.allGranted) EmeraldSafe else ElectricCyan
                        )
                    }
                    LinearProgressIndicator(
                        progress = { status.grantedCount / 6f },
                        color = if (status.allGranted) EmeraldSafe else ElectricCyan,
                        trackColor = SlateSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            PermissionItemCard(
                title = "1. Microphone (RECORD_AUDIO)",
                description = "Required for continuous wake-word detection and voice commands.",
                granted = status.recordAudio,
                icon = Icons.Default.Mic,
                buttonTag = "perm_mic_button",
                onAction = onRequestMic
            )

            PermissionItemCard(
                title = "2. Floating Overlay (SYSTEM_ALERT_WINDOW)",
                description = "Displays the draggable voice pill, safety confirmation card, and Copy Code modal over other apps.",
                granted = status.overlay,
                icon = Icons.Default.Layers,
                buttonTag = "perm_overlay_button",
                onAction = onRequestOverlay
            )

            PermissionItemCard(
                title = "3. Accessibility Service",
                description = "Reads UI tree text, taps coordinates, swipes Recents to close apps, and types text.",
                granted = status.accessibility,
                icon = Icons.Default.AccessibilityNew,
                buttonTag = "perm_accessibility_button",
                onAction = onRequestAccessibility
            )

            PermissionItemCard(
                title = "4. Screen Capture (MediaProjection)",
                description = "Captures screen pixels for ML Kit offline OCR and multimodal Gemini coding problem solving.",
                granted = status.mediaProjection,
                icon = Icons.Default.ScreenshotMonitor,
                buttonTag = "perm_projection_button",
                actionLabel = if (status.mediaProjection) "Active" else "Capture",
                onAction = onRequestMediaProjection
            )

            PermissionItemCard(
                title = "5. Notifications (POST_NOTIFICATIONS)",
                description = "Keeps the foreground listening notification visible and reliable.",
                granted = status.notifications,
                icon = Icons.Default.NotificationsActive,
                buttonTag = "perm_notifications_button",
                onAction = onRequestNotifications
            )

            PermissionItemCard(
                title = "6. Battery Optimization Exemption",
                description = "Prevents Android from killing the continuous wake-word service while idle.",
                granted = status.batteryOptimizationIgnored,
                icon = Icons.Default.BatteryChargingFull,
                buttonTag = "perm_battery_button",
                onAction = onRequestBatteryOptimization
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PermissionItemCard(
    title: String,
    description: String,
    granted: Boolean,
    icon: ImageVector,
    buttonTag: String,
    actionLabel: String = if (granted) "Granted" else "Grant",
    onAction: () -> Unit
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (granted) EmeraldSafe.copy(alpha = 0.5f) else ElevatedOutline,
                RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background((if (granted) EmeraldSafe else AmberAutonomous).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) Icons.Default.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) EmeraldSafe else AmberAutonomous
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            Button(
                onClick = onAction,
                enabled = !granted,
                modifier = Modifier.testTag(buttonTag),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBg,
                    disabledContainerColor = EmeraldSafe.copy(alpha = 0.2f),
                    disabledContentColor = EmeraldSafe
                )
            ) {
                Text(
                    text = actionLabel,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
