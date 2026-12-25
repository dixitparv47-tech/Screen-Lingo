package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppSettings
import com.example.model.TranslationDirection
import com.example.service.OverlayServiceState
import com.example.ui.theme.GradientCyan
import com.example.ui.theme.GradientEmerald
import com.example.ui.theme.GradientIndigo

@Composable
fun DashboardScreen(
    settings: AppSettings,
    overlayState: OverlayServiceState,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    historyCount: Int,
    favoritesCount: Int,
    onStartFloating: () -> Unit,
    onStopFloating: () -> Unit,
    onToggleBubbleVisibility: () -> Unit,
    onToggleMinimizeBubble: () -> Unit,
    onToggleReelsScan: () -> Unit,
    onTriggerScanNow: () -> Unit,
    onOpenQuickDirection: (TranslationDirection, Boolean) -> Unit,
    onOpenHistory: (Boolean) -> Unit,
    onOpenSettings: () -> Unit
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(GradientCyan, GradientIndigo)
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "ScreenLingo",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Floating Screen & Chat Translator",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (overlayState.isRunning) {
                            GradientEmerald.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = if (overlayState.isRunning) GradientEmerald.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(999.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (overlayState.isRunning) GradientEmerald
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (overlayState.isRunning) "LIVE" else "OFF",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (overlayState.isRunning) GradientEmerald
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Hero Launch Card
            item {
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF090D16)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    GradientCyan.copy(alpha = 0.4f),
                                    GradientIndigo.copy(alpha = 0.2f),
                                    Color.Transparent
                                )
                            ),
                            shape = RoundedCornerShape(26.dp)
                        )
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.hero_translate_bg_1798032775202),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.85f,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xE8070B12),
                                            Color(0xB8070B12),
                                            Color(0x40070B12)
                                        )
                                    )
                                )
                        )
                        Column(modifier = Modifier.padding(20.dp)) {
                            Surface(
                                color = GradientCyan.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = GradientCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Natural Hindi ↔ English AI",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (overlayState.isRunning) {
                                    "Floating bubble\nis active over apps"
                                } else {
                                    "Translate any app\nin one tap"
                                },
                                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 25.sp),
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Instagram Reels, WhatsApp, YouTube, Telegram & browsers — without leaving your app.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1)
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            if (overlayState.isRunning) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onTriggerScanNow,
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = GradientCyan,
                                            contentColor = Color(0xFF031926)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .testTag("scan_now_button")
                                    ) {
                                        Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Scan Screen", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = onStopFloating,
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = Color(0xFFFDA4AF)
                                        ),
                                        modifier = Modifier
                                            .height(50.dp)
                                            .testTag("stop_floating_button")
                                    ) {
                                        Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stop")
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(gradientBrush)
                                        .clickable(onClick = onStartFloating)
                                        .testTag("start_floating_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = Color(0xFF031926),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Start Floating Translator",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF031926)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live Bubble Controls when running
            item {
                AnimatedVisibility(visible = overlayState.isRunning) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Floating Bubble Controls",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onToggleBubbleVisibility,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (overlayState.isBubbleHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (overlayState.isBubbleHidden) "Show" else "Hide", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = onToggleMinimizeBubble,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Minimize, null, Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (overlayState.isBubbleMinimized) "Expand" else "Mini", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = onToggleReelsScan,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.ClosedCaption, null, Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (overlayState.isReelsAutoActive) "Pause" else "Reels", maxLines = 1)
                                }
                            }
                            overlayState.statusMessage?.let {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Permission Readiness Banner (if missing)
            if (!hasOverlayPermission || !hasNotificationPermission) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSettings)
                            .testTag("permission_banner_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Permissions needed for floating mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildString {
                                        if (!hasOverlayPermission) append("Display over other apps")
                                        if (!hasOverlayPermission && !hasNotificationPermission) append(" • ")
                                        if (!hasNotificationPermission) append("Notifications")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Open Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Primary Quick Actions Grid
            item {
                Text(
                    text = "Quick Translate",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickModeCard(
                            title = "English → Hindi",
                            subtitle = "Natural Reels & DMs",
                            icon = Icons.Rounded.Translate,
                            accent = GradientCyan,
                            modifier = Modifier.weight(1f).testTag("card_en_to_hi"),
                            onClick = { onOpenQuickDirection(TranslationDirection.EN_TO_HI, false) }
                        )
                        QuickModeCard(
                            title = "Hindi → English",
                            subtitle = "Fluent replies & chats",
                            icon = Icons.Rounded.ChatBubbleOutline,
                            accent = GradientIndigo,
                            modifier = Modifier.weight(1f).testTag("card_hi_to_en"),
                            onClick = { onOpenQuickDirection(TranslationDirection.HI_TO_EN, false) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickModeCard(
                            title = "Reply Translator",
                            subtitle = "Hindi draft → English",
                            icon = Icons.Rounded.AutoAwesome,
                            accent = GradientEmerald,
                            modifier = Modifier.weight(1f).testTag("card_reply_translator"),
                            onClick = { onOpenQuickDirection(TranslationDirection.HI_TO_EN, true) }
                        )
                        QuickModeCard(
                            title = "Reels Auto-Scan",
                            subtitle = "Captions every ${settings.reelsCaptureIntervalSec}s",
                            icon = Icons.Rounded.ClosedCaption,
                            accent = Color(0xFFFB923C),
                            modifier = Modifier.weight(1f).testTag("card_reels_scan"),
                            onClick = {
                                if (overlayState.isRunning) onToggleReelsScan() else onStartFloating()
                            }
                        )
                    }
                }
            }

            // History & Favorites Row
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatShortcutCard(
                        title = "History",
                        value = "$historyCount",
                        icon = Icons.Rounded.History,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("card_history_shortcut"),
                        onClick = { onOpenHistory(false) }
                    )
                    StatShortcutCard(
                        title = "Favorites",
                        value = "$favoritesCount",
                        icon = Icons.Rounded.Star,
                        accent = Color(0xFFFBBF24),
                        modifier = Modifier.weight(1f).testTag("card_favorites_shortcut"),
                        onClick = { onOpenHistory(true) }
                    )
                    StatShortcutCard(
                        title = "Settings",
                        value = settings.bubbleColorPreset.label,
                        icon = Icons.Rounded.Settings,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f).testTag("card_settings_shortcut"),
                        onClick = onOpenSettings
                    )
                }
            }

            // Supported Apps Strip
            item {
                Column {
                    Text(
                        text = "Works smoothly over",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Instagram Reels", "WhatsApp", "YouTube", "Telegram", "Facebook", "Chrome").forEach { app ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    RoundedCornerShape(999.dp)
                                )
                            ) {
                                Text(
                                    text = app,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Privacy Footnote
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = GradientEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Screenshots are processed in memory only and never stored. Reels mode reads visible screen text only.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun QuickModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatShortcutCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
