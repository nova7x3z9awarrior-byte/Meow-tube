package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserSettings
import com.example.data.model.CURATED_INSTANCES
import com.example.data.model.SponsorCategory
import com.example.data.repository.formatDuration
import com.example.ui.theme.DeArrowGold
import com.example.ui.theme.SponsorEmerald
import com.example.ui.theme.ThemePreference

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    instanceTestStatus: String?,
    onSetSponsorBlockEnabled: (Boolean) -> Unit,
    onToggleSponsorCategory: (SponsorCategory) -> Unit,
    onSetDeArrowEnabled: (Boolean) -> Unit,
    onSetReturnDislikeEnabled: (Boolean) -> Unit,
    onSetHideShorts: (Boolean) -> Unit,
    onSetAutoplayNext: (Boolean) -> Unit,
    onSetBackgroundPlayback: (Boolean) -> Unit,
    onSetAutoPip: (Boolean) -> Unit,
    onSetDefaultSpeed: (Float) -> Unit,
    onSetThemePreference: (ThemePreference) -> Unit,
    onSelectInstance: (String) -> Unit,
    onTestInstance: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var customInstanceInput by remember(settings.instanceBaseUrl) {
        mutableStateOf(settings.instanceBaseUrl)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "You & Extensions",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // SponsorBlock Impact Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SponsorEmerald.copy(alpha = 0.22f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = SponsorEmerald,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(28.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SponsorBlock Shield",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${settings.segmentsSkippedCount} segments skipped · ${formatDuration(settings.secondsSavedTotal.toInt())} saved",
                                style = MaterialTheme.typography.labelMedium,
                                color = SponsorEmerald
                            )
                        }
                    }
                }
            }
        }

        // Community Extensions Section
        item {
            SettingsSectionCard(title = "Community Extensions") {
                SettingToggleRow(
                    icon = Icons.Rounded.Shield,
                    title = "SponsorBlock Auto-Skip",
                    subtitle = "Automatically skip sponsored intros, promos, and outros",
                    checked = settings.sponsorBlockEnabled,
                    onCheckedChange = onSetSponsorBlockEnabled,
                    testTag = "toggle_sponsorblock"
                )

                if (settings.sponsorBlockEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    ) {
                        SponsorCategory.entries.forEach { cat ->
                            val enabled = settings.enabledSponsorCategories.contains(cat)
                            FilterChip(
                                selected = enabled,
                                onClick = { onToggleSponsorCategory(cat) },
                                label = { Text(cat.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = cat.color.copy(alpha = 0.22f),
                                    selectedLabelColor = cat.color
                                )
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingToggleRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "DeArrow Clean Titles",
                    subtitle = "Replace sensationalized titles with community summaries",
                    checked = settings.deArrowEnabled,
                    onCheckedChange = onSetDeArrowEnabled,
                    iconTint = DeArrowGold,
                    testTag = "toggle_dearrow"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingToggleRow(
                    icon = Icons.Outlined.ThumbDown,
                    title = "Return YouTube Dislike",
                    subtitle = "Show community-restored dislike counts and ratio bar",
                    checked = settings.returnDislikeEnabled,
                    onCheckedChange = onSetReturnDislikeEnabled,
                    testTag = "toggle_return_dislike"
                )
            }
        }

        // Feed & Playback Section
        item {
            SettingsSectionCard(title = "Feed & Playback") {
                SettingToggleRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Distraction-Free (Hide Shorts)",
                    subtitle = "Filter vertical Shorts out of Home, Search, and Subscriptions",
                    checked = settings.hideShorts,
                    onCheckedChange = onSetHideShorts,
                    testTag = "toggle_hide_shorts"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingToggleRow(
                    icon = Icons.Rounded.Headphones,
                    title = "Background Playback",
                    subtitle = "Keep audio playing via MediaSession when leaving the app",
                    checked = settings.backgroundPlayback,
                    onCheckedChange = onSetBackgroundPlayback,
                    testTag = "toggle_background_play"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingToggleRow(
                    icon = Icons.Rounded.PictureInPictureAlt,
                    title = "Auto Picture-in-Picture",
                    subtitle = "Enter floating PiP window on home gesture while playing",
                    checked = settings.autoPip,
                    onCheckedChange = onSetAutoPip,
                    testTag = "toggle_auto_pip"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SettingToggleRow(
                    icon = Icons.Rounded.PlayCircleOutline,
                    title = "Autoplay Next in Queue",
                    subtitle = "Automatically start the next related or queued video",
                    checked = settings.autoplayNext,
                    onCheckedChange = onSetAutoplayNext,
                    testTag = "toggle_autoplay"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Default Playback Speed",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            FilterChip(
                                selected = settings.defaultPlaybackSpeed == speed,
                                onClick = { onSetDefaultSpeed(speed) },
                                label = { Text("${speed}x") }
                            )
                        }
                    }
                }
            }
        }

        // Theme Preference
        item {
            SettingsSectionCard(title = "Appearance") {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Theme Mode",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = settings.themePreference == pref,
                                onClick = { onSetThemePreference(pref) },
                                label = {
                                    Text(
                                        when (pref) {
                                            ThemePreference.DARK -> "Obsidian Dark"
                                            ThemePreference.LIGHT -> "Crisp Light"
                                            ThemePreference.SYSTEM -> "System"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("theme_chip_${pref.name}")
                            )
                        }
                    }
                }
            }
        }

        // Backend Instances
        item {
            SettingsSectionCard(title = "Privacy Backend Instance") {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Invidious / Piped API Node",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "NewTube fetches feeds without Google trackers or ad SDKs. If one instance is slow, pick another or enter your own.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    CURATED_INSTANCES.forEach { instance ->
                        val isSelected = settings.instanceBaseUrl.equals(instance.baseUrl, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    customInstanceInput = instance.baseUrl
                                    onSelectInstance(instance.baseUrl)
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    customInstanceInput = instance.baseUrl
                                    onSelectInstance(instance.baseUrl)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = instance.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = instance.baseUrl.trimEnd('/'),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Active instance",
                                    tint = SponsorEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customInstanceInput,
                        onValueChange = { customInstanceInput = it },
                        label = { Text("Custom Instance URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_instance_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onSelectInstance(customInstanceInput) },
                            modifier = Modifier.testTag("apply_instance_button")
                        ) {
                            Text("Apply")
                        }
                        OutlinedButton(
                            onClick = { onTestInstance(customInstanceInput) },
                            modifier = Modifier.testTag("test_instance_button")
                        ) {
                            Text("Test Connection")
                        }
                    }
                    if (instanceTestStatus != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = instanceTestStatus,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = if (instanceTestStatus.startsWith("Connected")) {
                                SponsorEmerald
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
