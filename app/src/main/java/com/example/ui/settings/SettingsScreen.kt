package com.example.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.settings.AppSettings
import com.example.settings.SettingsViewModel
import com.example.settings.ThemeMode
import com.example.ui.music.MusicPlayerThemeSheet
import com.example.ui.music.labelRes
import com.example.ui.music.resolvePalette
import com.example.ui.theme.AmbientGlassBackdrop
import com.example.ui.theme.ArtworkPalette
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReduceMotion
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = LocalIsDarkTheme.current
    val reduceMotion = LocalReduceMotion.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var showClearDialog by remember { mutableStateOf(false) }
    var showClearMusicDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showPlayerThemeSheet by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf(reduceMotion) }
    val snackbarHostState = remember { SnackbarHostState() }
    val clearedText = stringResource(R.string.settings_history_cleared)
    val musicClearedText = stringResource(R.string.settings_music_cleared)
    val resetDoneText = stringResource(R.string.settings_reset_done)
    val notificationRationale = stringResource(R.string.settings_notification_rationale)

    LaunchedEffect(Unit) { revealed = true }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsViewModel.SettingsEvent.HistoryCleared -> {
                    snackbarHostState.showSnackbar(clearedText)
                }
                SettingsViewModel.SettingsEvent.MusicLibraryCleared -> {
                    snackbarHostState.showSnackbar(musicClearedText)
                }
                SettingsViewModel.SettingsEvent.PreferencesReset -> {
                    snackbarHostState.showSnackbar(resetDoneText)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassBackdrop(darkTheme = darkTheme)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding(),
                ) { data ->
                    Snackbar(
                        shape = RoundedCornerShape(16.dp),
                        containerColor = if (darkTheme) Color(0xE0202634) else Color(0xECFFFFFF),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(data.visuals.message)
                    }
                }
            },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    },
                    navigationIcon = {
                        Box(modifier = Modifier.padding(start = 8.dp)) {
                            GlassCircleSurface(
                                onClick = onBack,
                                darkGlass = darkTheme,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("settings_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item(key = "appearance") {
                        StaggeredGlassBlock(visible = revealed, delayMs = 0) {
                            PreferenceGroup(
                                title = stringResource(R.string.settings_section_appearance),
                                darkTheme = darkTheme,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_theme_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_theme_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val modes = listOf(
                                        ThemeMode.SYSTEM to R.string.settings_theme_system,
                                        ThemeMode.LIGHT to R.string.settings_theme_light,
                                        ThemeMode.DARK to R.string.settings_theme_dark,
                                    )
                                    SingleChoiceSegmentedButtonRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                    ) {
                                        modes.forEachIndexed { index, (mode, labelRes) ->
                                            SegmentedButton(
                                                selected = settings.themeMode == mode,
                                                onClick = { viewModel.setThemeMode(mode) },
                                                shape = SegmentedButtonDefaults.itemShape(
                                                    index = index,
                                                    count = modes.size,
                                                ),
                                                modifier = Modifier.testTag("setting_theme_${mode.name.lowercase()}"),
                                            ) {
                                                Text(stringResource(labelRes))
                                            }
                                        }
                                    }
                                }
                                GroupDivider(darkTheme)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showPlayerThemeSheet = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("setting_music_player_theme_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Palette,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.settings_music_theme_title),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.settings_music_theme_subtitle,
                                                stringResource(settings.musicPlayerTheme.labelRes()),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "playback") {
                        StaggeredGlassBlock(visible = revealed, delayMs = 40) {
                            PreferenceGroup(
                                title = stringResource(R.string.settings_section_playback),
                                darkTheme = darkTheme,
                            ) {
                                SwitchPreferenceRow(
                                    title = stringResource(R.string.settings_resume_title),
                                    subtitle = stringResource(R.string.settings_resume_subtitle),
                                    checked = settings.resumePlayback,
                                    onCheckedChange = viewModel::setResumePlayback,
                                    testTag = "setting_resume_switch",
                                )
                                GroupDivider(darkTheme)
                                SwitchPreferenceRow(
                                    title = stringResource(R.string.settings_loop_title),
                                    subtitle = stringResource(R.string.settings_loop_subtitle),
                                    checked = settings.loopByDefault,
                                    onCheckedChange = viewModel::setLoopByDefault,
                                    testTag = "setting_loop_switch",
                                )
                                GroupDivider(darkTheme)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_skip_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_skip_subtitle, settings.skipDurationSec),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    SingleChoiceSegmentedButtonRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                    ) {
                                        AppSettings.SKIP_DURATION_OPTIONS.forEachIndexed { index, seconds ->
                                            SegmentedButton(
                                                selected = settings.skipDurationSec == seconds,
                                                onClick = { viewModel.setSkipDurationSec(seconds) },
                                                shape = SegmentedButtonDefaults.itemShape(
                                                    index = index,
                                                    count = AppSettings.SKIP_DURATION_OPTIONS.size,
                                                ),
                                                modifier = Modifier.testTag("setting_skip_${seconds}s"),
                                            ) {
                                                Text("${seconds}s")
                                            }
                                        }
                                    }
                                }
                                GroupDivider(darkTheme)
                                SwitchPreferenceRow(
                                    title = stringResource(R.string.settings_background_audio_title),
                                    subtitle = stringResource(R.string.settings_background_audio_subtitle),
                                    checked = settings.backgroundAudio,
                                    onCheckedChange = { enabled ->
                                        viewModel.setBackgroundAudio(enabled)
                                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (!granted) {
                                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        }
                                    },
                                    testTag = "setting_background_audio_switch",
                                )
                            }
                        }
                    }

                    item(key = "controls") {
                        StaggeredGlassBlock(visible = revealed, delayMs = 60) {
                            PreferenceGroup(
                                title = stringResource(R.string.settings_section_controls),
                                darkTheme = darkTheme,
                            ) {
                                SwitchPreferenceRow(
                                    title = stringResource(R.string.settings_gestures_title),
                                    subtitle = stringResource(R.string.settings_gestures_subtitle),
                                    checked = settings.gesturesEnabled,
                                    onCheckedChange = viewModel::setGesturesEnabled,
                                    testTag = "setting_gestures_switch",
                                )
                                GroupDivider(darkTheme)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_auto_hide_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_auto_hide_subtitle,
                                            settings.controlsAutoHideSec,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    SingleChoiceSegmentedButtonRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                    ) {
                                        AppSettings.AUTO_HIDE_OPTIONS.forEachIndexed { index, seconds ->
                                            SegmentedButton(
                                                selected = settings.controlsAutoHideSec == seconds,
                                                onClick = { viewModel.setControlsAutoHideSec(seconds) },
                                                shape = SegmentedButtonDefaults.itemShape(
                                                    index = index,
                                                    count = AppSettings.AUTO_HIDE_OPTIONS.size,
                                                ),
                                                modifier = Modifier.testTag("setting_auto_hide_${seconds}s"),
                                            ) {
                                                Text(stringResource(R.string.settings_auto_hide_value, seconds))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "subtitles") {
                        StaggeredGlassBlock(visible = revealed, delayMs = 110) {
                            PreferenceGroup(
                                title = stringResource(R.string.settings_section_subtitles),
                                darkTheme = darkTheme,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(76.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF0E121A)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_subtitle_preview),
                                            color = Color.White,
                                            fontSize = settings.subtitleSizeSp.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = settings.subtitleBgOpacity))
                                                .padding(horizontal = 12.dp, vertical = 4.dp),
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_subtitle_size_title),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.settings_subtitle_size_value,
                                                settings.subtitleSizeSp.roundToInt(),
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Slider(
                                        value = settings.subtitleSizeSp,
                                        onValueChange = viewModel::setSubtitleSizeSp,
                                        valueRange = AppSettings.MIN_SUBTITLE_SIZE_SP..AppSettings.MAX_SUBTITLE_SIZE_SP,
                                        modifier = Modifier.testTag("setting_subtitle_size_slider"),
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_subtitle_opacity_title),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.settings_subtitle_opacity_value,
                                                (settings.subtitleBgOpacity * 100f).roundToInt(),
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Slider(
                                        value = settings.subtitleBgOpacity,
                                        onValueChange = viewModel::setSubtitleBgOpacity,
                                        valueRange = 0f..1f,
                                        modifier = Modifier.testTag("setting_subtitle_opacity_slider"),
                                    )
                                }
                            }
                        }
                    }

                    item(key = "history") {
                        StaggeredGlassBlock(visible = revealed, delayMs = 160) {
                            PreferenceGroup(
                                title = stringResource(R.string.settings_section_history),
                                darkTheme = darkTheme,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showClearDialog = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("setting_clear_history_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.settings_clear_history_title),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_clear_history_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                GroupDivider(darkTheme)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showClearMusicDialog = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("setting_clear_music_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LibraryMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.settings_clear_music_title),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_clear_music_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                GroupDivider(darkTheme)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showResetDialog = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("setting_reset_preferences_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.RestartAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.settings_reset_title),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_reset_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.backgroundAudio) {
                        item(key = "note") {
                            Text(
                                text = notificationRationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPlayerThemeSheet) {
        val currentPalette = settings.musicPlayerTheme.resolvePalette(ArtworkPalette.DefaultDark)
        MusicPlayerThemeSheet(
            selected = settings.musicPlayerTheme,
            artworkPalette = ArtworkPalette.DefaultDark,
            sheetColor = if (darkTheme) Color(0xF0151923) else Color(0xF2151923),
            accentColor = currentPalette.primary,
            onSelect = { theme ->
                viewModel.setMusicPlayerTheme(theme)
                showPlayerThemeSheet = false
            },
            onDismiss = { showPlayerThemeSheet = false },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = if (darkTheme) Color(0xEC1E2330) else Color(0xF5FFFFFF),
            title = { Text(stringResource(R.string.settings_clear_history_dialog_title)) },
            text = { Text(stringResource(R.string.settings_clear_history_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearRecentHistory()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_clear_history_button"),
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            shape = RoundedCornerShape(22.dp),
        )
    }

    if (showClearMusicDialog) {
        AlertDialog(
            onDismissRequest = { showClearMusicDialog = false },
            containerColor = if (darkTheme) Color(0xEC1E2330) else Color(0xF5FFFFFF),
            title = { Text(stringResource(R.string.settings_clear_music_dialog_title)) },
            text = { Text(stringResource(R.string.settings_clear_music_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearMusicLibrary()
                        showClearMusicDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_clear_music_button"),
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearMusicDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            shape = RoundedCornerShape(22.dp),
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = if (darkTheme) Color(0xEC1E2330) else Color(0xF5FFFFFF),
            title = { Text(stringResource(R.string.settings_reset_dialog_title)) },
            text = { Text(stringResource(R.string.settings_reset_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetPreferences()
                        showResetDialog = false
                    },
                    modifier = Modifier.testTag("confirm_reset_preferences_button"),
                ) {
                    Text(stringResource(R.string.action_reset))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            shape = RoundedCornerShape(22.dp),
        )
    }
}

@Composable
private fun StaggeredGlassBlock(
    visible: Boolean,
    delayMs: Int,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(
            tween(
                durationMillis = if (reduceMotion) 0 else 320,
                delayMillis = if (reduceMotion) 0 else delayMs,
            )
        ) + slideInVertically(GlassMotion.SlideSpring) { it / 6 },
    ) {
        content()
    }
}

@Composable
private fun PreferenceGroup(
    title: String,
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 6.dp),
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            darkTheme = darkTheme,
        ) {
            Column(content = { content() })
        }
    }
}

@Composable
private fun SwitchPreferenceRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun GroupDivider(darkTheme: Boolean) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFF241F31).copy(alpha = 0.08f),
    )
}
