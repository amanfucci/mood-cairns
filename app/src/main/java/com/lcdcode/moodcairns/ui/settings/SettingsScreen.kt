package com.lcdcode.moodcairns.ui.settings


import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.security.ScreenCaptureGate
import com.lcdcode.moodcairns.ui.common.rememberSkeletonDateFormat
import com.lcdcode.moodcairns.ui.common.UiText
import com.lcdcode.moodcairns.ui.common.asString
import java.time.Duration
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onChangePin: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showUnsafeExportWarning by remember { mutableStateOf(false) }
    var showScreenshotWarning by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }

    if (showLanguagePicker) {
        LanguagePickerDialog(onDismiss = { showLanguagePicker = false })
    }

    if (showUnsafeExportWarning) {
        UnsafeExportWarningDialog(
            onConfirm = {
                viewModel.setAllowUnsafeExports(true)
                showUnsafeExportWarning = false
            },
            onDismiss = { showUnsafeExportWarning = false },
        )
    }

    if (showScreenshotWarning) {
        ScreenshotWarningDialog(
            onConfirm = {
                viewModel.setScreenshotsAllowed(true)
                showScreenshotWarning = false
            },
            onDismiss = { showScreenshotWarning = false },
        )
    }

    // Setting or removing a PIN happens on another screen; refresh on return so
    // the Security section reflects the current mode.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.common_loading))
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionHeader(stringResource(R.string.settings_section_language)) }
            item { LanguageSettingRow(onClick = { showLanguagePicker = true }) }

            item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
            item { SectionHeader(stringResource(R.string.settings_section_security)) }
            if (state.pinSet) {
                item {
                    LockTimeoutSection(
                        selectedMs = state.lockTimeoutMs,
                        onSelect = viewModel::setLockTimeout,
                    )
                }
                item {
                    BiometricUnlockRow(
                        enabled = state.biometricEnabled,
                        onDisable = viewModel::disableBiometric,
                        onEnrollmentFinished = viewModel::refresh,
                    )
                }
                item {
                    OutlinedButton(onClick = onChangePin, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_change_pin))
                    }
                }
                item {
                    OutlinedButton(onClick = viewModel::lockNow, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_lock_now))
                    }
                }
            } else {
                item {
                    Text(
                        stringResource(R.string.settings_no_pin_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item {
                    OutlinedButton(onClick = onChangePin, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_set_pin))
                    }
                }
            }

            item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
            item { SectionHeader(stringResource(R.string.settings_section_journal)) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.settings_journal_enabled),
                        modifier = Modifier.weight(1f),
                    )
                    // Hiding never deletes anything, so no confirmation either way.
                    Switch(
                        checked = state.journalEnabled,
                        onCheckedChange = viewModel::setJournalEnabled,
                    )
                }
            }
            item {
                Text(
                    stringResource(R.string.settings_journal_enabled_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
            item { SectionHeader(stringResource(R.string.settings_section_danger_zone)) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.settings_allow_unsafe_exports),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.allowUnsafeExports,
                        onCheckedChange = { checked ->
                            // Enabling exposes plaintext data, so gate it behind a
                            // warning; disabling is always safe and immediate.
                            if (checked) showUnsafeExportWarning = true
                            else viewModel.setAllowUnsafeExports(false)
                        },
                    )
                }
            }
            item {
                Text(
                    stringResource(R.string.settings_unsafe_exports_summary_plaintext),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.settings_allow_screenshots),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.screenshotsRemainingMs > 0L,
                        onCheckedChange = { checked ->
                            if (checked) showScreenshotWarning = true
                            else viewModel.setScreenshotsAllowed(false)
                        },
                    )
                }
            }
            item {
                Text(
                    screenshotsSummary(state.screenshotsRemainingMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.settings_backup_reminder),
                        modifier = Modifier.weight(1f),
                    )
                    // Losing a reminder loses no data, so no confirmation either way.
                    Switch(
                        checked = state.backupReminderEnabled,
                        onCheckedChange = viewModel::setBackupReminderEnabled,
                    )
                }
            }
            item {
                Text(
                    stringResource(R.string.settings_backup_reminder_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UnsafeExportWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_unsafe_exports_dialog_title)) },
        text = { Text(stringResource(R.string.settings_unsafe_exports_dialog_body_plaintext)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_enable)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun ScreenshotWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val minutes = ScreenCaptureGate.ALLOW_DURATION_MINUTES
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_screenshots_dialog_title)) },
        text = {
            Text(pluralStringResource(R.plurals.settings_screenshots_dialog_body, minutes, minutes))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_enable)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/** "Allowed until <time>" while the opt-out is open, else the feature description. */
@Composable
private fun screenshotsSummary(remainingMs: Long): String {
    val timeFmt = rememberSkeletonDateFormat("jm")
    if (remainingMs <= 0L) {
        val minutes = ScreenCaptureGate.ALLOW_DURATION_MINUTES
        return pluralStringResource(R.plurals.settings_allow_screenshots_summary, minutes, minutes)
    }
    val expiresAt = remember(remainingMs) { LocalTime.now().plus(Duration.ofMillis(remainingMs)) }
    return stringResource(R.string.settings_screenshots_allowed_until, timeFmt.format(expiresAt))
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LockTimeoutSection(selectedMs: Long, onSelect: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.settings_auto_lock_label),
            style = MaterialTheme.typography.labelMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LOCK_TIMEOUT_OPTIONS_MS.forEach { ms ->
                FilterChip(
                    selected = ms == selectedMs,
                    onClick = { onSelect(ms) },
                    label = { Text(lockTimeoutLabel(ms).asString()) },
                )
            }
        }
    }
}

private val LOCK_TIMEOUT_OPTIONS_MS = listOf(0L, 30_000L, 60_000L, 300_000L, 900_000L)
private const val MS_PER_SECOND = 1_000L
private const val MS_PER_MINUTE = 60_000L

/** Chip label for an auto-lock timeout: "Immediate", whole minutes, or seconds. */
internal fun lockTimeoutLabel(timeoutMs: Long): UiText = when {
    timeoutMs == 0L -> UiText.Res(R.string.settings_auto_lock_immediate)
    timeoutMs % MS_PER_MINUTE == 0L ->
        UiText.Plural(R.plurals.common_duration_minutes_short, (timeoutMs / MS_PER_MINUTE).toInt())
    else ->
        UiText.Plural(R.plurals.common_duration_seconds_short, (timeoutMs / MS_PER_SECOND).toInt())
}
