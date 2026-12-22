package com.splitter.flaccue.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splitter.flaccue.BuildConfig
import com.splitter.flaccue.R
import com.splitter.flaccue.cue.CueEncoding
import com.splitter.flaccue.cue.PregapMode
import com.splitter.flaccue.data.AppLanguage
import com.splitter.flaccue.data.AppPreferences
import com.splitter.flaccue.data.ThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    onBack: () -> Unit,
    onCompressionChange: (Int) -> Unit,
    onTemplateChange: (String) -> Unit,
    onPregapModeChange: (PregapMode) -> Unit,
    onSaveHtoaChange: (Boolean) -> Unit,
    onEncodingChange: (CueEncoding) -> Unit,
    onPickDefaultOutputFolder: () -> Unit,
    onClearDefaultOutputFolder: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showLicensesDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- 1. Default Splitting Options ---
            SettingsSectionCard(
                icon = Icons.Outlined.Tune,
                title = stringResource(R.string.settings_section_defaults)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.compression_label, preferences.compressionLevel),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = compressionHint(preferences.compressionLevel),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = preferences.compressionLevel.toFloat(),
                        onValueChange = {
                            val next = it.roundToInt()
                            if (next != preferences.compressionLevel) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCompressionChange(next)
                            }
                        },
                        valueRange = 0f..8f,
                        steps = 7
                    )
                }

                var templateDraft by remember(preferences.filenameTemplate) {
                    mutableStateOf(preferences.filenameTemplate)
                }
                OutlinedTextField(
                    value = templateDraft,
                    onValueChange = {
                        templateDraft = it
                        onTemplateChange(it)
                    },
                    label = { Text(stringResource(R.string.template_label)) },
                    supportingText = { Text("{track:02} - {title}.flac") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                var pregapExpanded by remember { mutableStateOf(false) }
                val pregapLabel = when (preferences.pregapMode) {
                    PregapMode.APPEND_TO_PREVIOUS -> stringResource(R.string.pregap_append)
                    PregapMode.PREPEND_TO_NEXT -> stringResource(R.string.pregap_prepend)
                    PregapMode.SKIP -> stringResource(R.string.pregap_skip)
                }
                ExposedDropdownMenuBox(
                    expanded = pregapExpanded,
                    onExpandedChange = { pregapExpanded = it }
                ) {
                    OutlinedTextField(
                        value = pregapLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.pregap_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(pregapExpanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = pregapExpanded,
                        onDismissRequest = { pregapExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.pregap_append)) },
                            onClick = { onPregapModeChange(PregapMode.APPEND_TO_PREVIOUS); pregapExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.pregap_prepend)) },
                            onClick = { onPregapModeChange(PregapMode.PREPEND_TO_NEXT); pregapExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.pregap_skip)) },
                            onClick = { onPregapModeChange(PregapMode.SKIP); pregapExpanded = false }
                        )
                    }
                }

                var encodingExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = encodingExpanded,
                    onExpandedChange = { encodingExpanded = it }
                ) {
                    OutlinedTextField(
                        value = preferences.encoding.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.encoding_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(encodingExpanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = encodingExpanded,
                        onDismissRequest = { encodingExpanded = false }
                    ) {
                        CueEncoding.entries.forEach { enc ->
                            DropdownMenuItem(
                                text = { Text(enc.displayName) },
                                onClick = {
                                    onEncodingChange(enc)
                                    encodingExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.save_htoa_label),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.save_htoa_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = preferences.saveHtoa,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSaveHtoaChange(it)
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickDefaultOutputFolder,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = preferences.defaultOutputLabel
                                ?: stringResource(R.string.output_same_as_source),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (preferences.defaultOutputUri != null) {
                        IconButton(onClick = onClearDefaultOutputFolder) {
                            Icon(
                                Icons.Outlined.Clear,
                                contentDescription = stringResource(R.string.settings_clear_output)
                            )
                        }
                    }
                }
            }

            // --- 2. Appearance ---
            SettingsSectionCard(
                icon = Icons.Outlined.Palette,
                title = stringResource(R.string.settings_section_appearance)
            ) {
                Text(
                    text = stringResource(R.string.settings_theme_label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                val themeModes = listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                    ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                    ThemeMode.DARK to stringResource(R.string.settings_theme_dark)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    themeModes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = preferences.themeMode == mode,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThemeModeChange(mode)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, themeModes.size)
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_dynamic_color),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.settings_dynamic_color_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = preferences.dynamicColor,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDynamicColorChange(it)
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Text(
                    text = stringResource(R.string.settings_language_label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                val languages = listOf(
                    AppLanguage.SYSTEM to stringResource(R.string.settings_lang_system),
                    AppLanguage.RU to "RU",
                    AppLanguage.EN to "EN"
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    languages.forEachIndexed { index, (lang, label) ->
                        SegmentedButton(
                            selected = preferences.language == lang,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onLanguageChange(lang)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, languages.size)
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            // --- 3. About ---
            SettingsSectionCard(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.settings_section_about)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_version),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_license),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Apache-2.0",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = { showLicensesDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_third_party_licenses))
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showLicensesDialog) {
        ThirdPartyLicensesDialog(onDismiss = { showLicensesDialog = false })
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
private fun compressionHint(level: Int): String = when {
    level <= 2 -> stringResource(R.string.compression_fast)
    level <= 5 -> stringResource(R.string.compression_balanced)
    else -> stringResource(R.string.compression_max)
}

@Composable
private fun ThirdPartyLicensesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_third_party_licenses)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LicenseItem(
                    name = "libFLAC (xiph/flac 1.4.3)",
                    license = "BSD 3-Clause License",
                    note = "Copyright © 2000–2009 Josh Coalson, 2011–2023 Xiph.Org Foundation"
                )
                HorizontalDivider()
                LicenseItem(
                    name = "AndroidX / Jetpack Compose / DataStore",
                    license = "Apache License 2.0",
                    note = "Core, Lifecycle, Activity Compose, Material 3, DocumentFile, DataStore Preferences"
                )
                HorizontalDivider()
                LicenseItem(
                    name = "Kotlin & kotlinx.coroutines",
                    license = "Apache License 2.0",
                    note = "Copyright © JetBrains s.r.o."
                )
                HorizontalDivider()
                LicenseItem(
                    name = "JUnit 4",
                    license = "Eclipse Public License 1.0",
                    note = "Unit testing framework"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_done))
            }
        }
    )
}

@Composable
private fun LicenseItem(name: String, license: String, note: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(text = license, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(text = note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
