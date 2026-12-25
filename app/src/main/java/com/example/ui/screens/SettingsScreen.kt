package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppSettings
import com.example.model.BubbleColorPreset
import com.example.model.ThemeMode
import com.example.model.TranslationDirection
import com.example.model.TranslationStyle
import com.example.ui.theme.GradientEmerald
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    isCaptureActive: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestCapturePermission: () -> Unit,
    onThemeModeChanged: (ThemeMode) -> Unit,
    onDefaultDirectionChanged: (TranslationDirection) -> Unit,
    onTranslationStyleChanged: (TranslationStyle) -> Unit,
    onBubbleSizeChanged: (Int) -> Unit,
    onBubbleOpacityChanged: (Float) -> Unit,
    onBubbleColorChanged: (BubbleColorPreset) -> Unit,
    onAutoSnapChanged: (Boolean) -> Unit,
    onReelsIntervalChanged: (Int) -> Unit,
    onFullScreenDefaultChanged: (Boolean) -> Unit,
    onSaveHistoryChanged: (Boolean) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Permissions, bubble look, Reels scan & privacy",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Permissions Dashboard
            item {
                SectionCard(title = "Permissions Dashboard", icon = Icons.Rounded.Shield) {
                    PermissionRow(
                        title = "Display over other apps",
                        subtitle = "Required for the movable floating translate button",
                        granted = hasOverlayPermission,
                        actionLabel = "Grant",
                        onAction = onRequestOverlayPermission
                    )
                    Spacer(Modifier.height(10.dp))
                    PermissionRow(
                        title = "Notifications",
                        subtitle = "Shows quick Show/Hide & Stop controls",
                        granted = hasNotificationPermission,
                        actionLabel = "Allow",
                        onAction = onRequestNotificationPermission
                    )
                    Spacer(Modifier.height(10.dp))
                    PermissionRow(
                        title = "Screen Capture (MediaProjection)",
                        subtitle = "Reads visible screen text when you tap translate",
                        granted = isCaptureActive,
                        actionLabel = "Start",
                        onAction = onRequestCapturePermission
                    )
                }
            }

            // Floating Bubble Customizer
            item {
                SectionCard(title = "Floating Bubble", icon = Icons.Rounded.Palette) {
                    // Live Preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        val sizeDp = settings.bubbleSizeDp.dp
                        Box(
                            modifier = Modifier
                                .size(sizeDp)
                                .alpha(settings.bubbleOpacity)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(settings.bubbleColorPreset.startHex),
                                            Color(settings.bubbleColorPreset.endHex)
                                        )
                                    )
                                )
                                .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "A↔अ",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (settings.bubbleSizeDp >= 60) 13.sp else 11.5.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Color Style", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BubbleColorPreset.entries.forEach { preset ->
                            val selected = preset == settings.bubbleColorPreset
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(preset.startHex), Color(preset.endHex))
                                        )
                                    )
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface
                                        else Color.White.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    )
                                    .clickable { onBubbleColorChanged(preset) }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Bubble Size: ${settings.bubbleSizeDp} dp",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.bubbleSizeDp.toFloat(),
                        onValueChange = { onBubbleSizeChanged(it.roundToInt()) },
                        valueRange = 48f..72f,
                        steps = 5
                    )

                    Text(
                        text = "Opacity: ${(settings.bubbleOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.bubbleOpacity,
                        onValueChange = onBubbleOpacityChanged,
                        valueRange = 0.45f..1.0f
                    )

                    ToggleRow(
                        title = "Auto-snap to screen edge",
                        subtitle = "Keep the bubble tucked neatly after dragging",
                        checked = settings.autoSnapToEdge,
                        onCheckedChange = onAutoSnapChanged
                    )
                }
            }

            // Translation & Theme Preferences
            item {
                SectionCard(title = "Language & Appearance", icon = Icons.Rounded.Translate) {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChanged(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Default Direction", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TranslationDirection.entries.forEach { dir ->
                            FilterChip(
                                selected = settings.defaultDirection == dir,
                                onClick = { onDefaultDirectionChanged(dir) },
                                label = { Text(dir.shortLabel) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Translation Tone", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TranslationStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.translationStyle == style,
                                onClick = { onTranslationStyleChanged(style) },
                                label = { Text(style.label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    ToggleRow(
                        title = "Full-screen overlay by default",
                        subtitle = "Show translated text anchored over detected screen areas",
                        checked = settings.fullScreenOverlayDefault,
                        onCheckedChange = onFullScreenDefaultChanged
                    )
                }
            }

            // Reels Auto-Scan
            item {
                SectionCard(title = "Instagram Reels Auto-Scan", icon = Icons.Rounded.ClosedCaption) {
                    Text(
                        text = "Scan Interval: every ${settings.reelsCaptureIntervalSec} seconds",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = settings.reelsCaptureIntervalSec.toFloat(),
                        onValueChange = { onReelsIntervalChanged(it.roundToInt()) },
                        valueRange = 2f..10f,
                        steps = 7
                    )
                    Text(
                        text = "Detects changing visible captions and text inside videos only. Unchanged frames are skipped to save battery. No live audio translation is captured.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Privacy & Accessibility Disclosure
            item {
                SectionCard(title = "Privacy & Security", icon = Icons.Rounded.PrivacyTip) {
                    ToggleRow(
                        title = "Save translation history locally",
                        subtitle = "Turn off if you don't want translations recorded on device",
                        checked = settings.saveHistoryEnabled,
                        onCheckedChange = onSaveHistoryChanged
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "• ScreenLingo never writes screenshots to storage — OCR runs strictly in memory and frames are recycled immediately.\n" +
                            "• No Accessibility Service permission is required, reducing security exposure.\n" +
                            "• Banking and DRM-protected apps using FLAG_SECURE are respected and handled gracefully.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (granted) GradientEmerald else Color(0xFFFBBF24),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!granted) {
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
