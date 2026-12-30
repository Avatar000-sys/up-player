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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.VideoLibrary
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DeviceMediaPermissions
import com.example.data.MediaFolderEntity
import com.example.settings.AccentColorOption
import com.example.settings.AppSettings
import com.example.settings.GlassIntensity
import com.example.settings.MusicPlayerTheme
import com.example.settings.SettingsViewModel
import com.example.settings.ThemeMode
import com.example.ui.folders.ScanProgressBanner
import com.example.ui.music.MusicPlayerThemeSheet
import com.example.ui.music.NowPlayingThemeStage
import com.example.ui.music.descriptionRes
import com.example.ui.music.labelRes
import com.example.ui.music.resolvePalette
import com.example.ui.theme.AmbientGlassBackdrop
import com.example.ui.theme.ArtworkPalette
import com.example.ui.theme.GlassBackdropHost
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassCircleSurface
import com.example.ui.theme.GlassDialog
import com.example.ui.theme.GlassMotion
import com.example.ui.theme.LocalAccentOverride
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalReduceMotion
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onScanDeviceStorage: (() -> Unit)? = null,
    onAddSongs: (() -> Unit)? = null,
    onAddVideos: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val darkTheme = LocalIsDarkTheme.current
    val reduceMotion = LocalReduceMotion.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()

    var showClearDialog by remember { mutableStateOf(false) }
    var showClearMusicDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showPlayerThemeSheet by remember { mutableStateOf(false) }
    var folderToRemove by remember { mutableStateOf<MediaFolderEntity?>(null) }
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

    val addFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.importFolder(uri)
        }
    }

    val devicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val status = DeviceMediaPermissions.statusFromResult(results)
        if (status.anyGranted) {
            viewModel.scanDeviceStorage(
                includeAudio = status.audioGranted,
                includeVideo = status.videoGranted,
            )
        } else {
            android.widget.Toast.makeText(
                context,
                R.string.device_scan_permission_denied,
                android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }

    val triggerDeviceScan: () -> Unit = {
        if (onScanDeviceStorage != null) {
            onScanDeviceStorage()
        } else {
            val status = DeviceMediaPermissions.currentStatus(context)
            if (status.anyGranted) {
                viewModel.scanDeviceStorage(
                    includeAudio = status.audioGranted,
                    includeVideo = status.videoGranted,
                )
            } else {
                devicePermissionLauncher.launch(DeviceMediaPermissions.requiredPermissions())
            }
        }
    }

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
                is SettingsViewModel.SettingsEvent.FolderRemoved -> {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.settings_folders_removed, event.folderName)
                    )
                }
            }
        }
    }

    GlassBackdropHost(
        modifier = Modifier.fillMaxSize(),
        background = { AmbientGlassBackdrop(darkTheme = darkTheme) },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) { data ->
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        darkTheme = darkTheme,
                    ) {
                        Text(
                            text = data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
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
                                        ThemeMode.AMOLED to R.string.settings_theme_amoled,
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
                                                Text(
                                                    text = stringResource(labelRes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                                GroupDivider(darkTheme)
                                // Accent Color Swatches (Blue, Purple, Green, Orange, Red, Artwork)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_accent_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_accent_subtitle,
                                            stringResource(settings.accentColorOption.labelRes()),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        AccentColorOption.entries.forEach { option ->
                                            val isSelected = settings.accentColorOption == option
                                            val label = stringResource(option.labelRes())
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (option.hexArgb != null) {
                                                                Brush.linearGradient(
                                                                    listOf(Color(option.hexArgb), Color(option.hexArgb).copy(alpha = 0.78f))
                                                                )
                                                            } else {
                                                                Brush.sweepGradient(
                                                                    listOf(
                                                                        Color(0xFF3584E4),
                                                                        Color(0xFF8B5CF6),
                                                                        Color(0xFFEC4899),
                                                                        Color(0xFFF97316),
                                                                        Color(0xFF10B981),
                                                                        Color(0xFF3584E4),
                                                                    )
                                                                )
                                                            }
                                                        )
                                                        .border(
                                                            width = if (isSelected) 2.5.dp else 1.dp,
                                                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.45f),
                                                            shape = CircleShape,
                                                        )
                                                        .clickable { viewModel.setAccentColorOption(option) }
                                                        .testTag("setting_accent_${option.name.lowercase()}"),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    when {
                                                        isSelected -> Icon(
                                                            imageVector = Icons.Outlined.Check,
                                                            contentDescription = stringResource(R.string.cd_accent_option, label),
                                                            tint = Color.White,
                                                            modifier = Modifier.size(22.dp),
                                                        )
                                                        option == AccentColorOption.ARTWORK -> Icon(
                                                            imageVector = Icons.Outlined.AutoAwesome,
                                                            contentDescription = stringResource(R.string.cd_accent_option, label),
                                                            tint = Color.White,
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                                GroupDivider(darkTheme)
                                // Glass intensity slider: Clear / Balanced / Frosted
                                val intensityLabel = when (settings.glassIntensity) {
                                    GlassIntensity.CLEAR -> stringResource(R.string.glass_intensity_clear)
                                    GlassIntensity.BALANCED -> stringResource(R.string.glass_intensity_balanced)
                                    GlassIntensity.FROSTED -> stringResource(R.string.glass_intensity_frosted)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.settings_glass_intensity_title),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = stringResource(R.string.settings_glass_intensity_subtitle),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            text = intensityLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Slider(
                                        value = settings.glassIntensity.ordinal.toFloat(),
                                        onValueChange = { raw ->
                                            viewModel.setGlassIntensity(GlassIntensity.fromSliderIndex(raw.roundToInt()))
                                        },
                                        valueRange = 0f..2f,
                                        steps = 1,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("setting_glass_intensity_slider"),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.glass_intensity_clear),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = stringResource(R.string.glass_intensity_balanced),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = stringResource(R.string.glass_intensity_frosted),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                GroupDivider(darkTheme)
                                // Reduce transparency switch (solid surfaces)
                                SwitchPreferenceRow(
                                    title = stringResource(R.string.settings_reduce_transparency_title),
                                    subtitle = stringResource(R.string.settings_reduce_transparency_subtitle),
                                    checked = settings.reduceTransparency,
                                    onCheckedChange = viewModel::setReduceTransparency,
                                    testTag = "setting_reduce_transparency_switch",
                                )
                                GroupDivider(darkTheme)
                                // Now Playing Themes with live Canvas previews
                                val accentOverride = LocalAccentOverride.current
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.settings_music_theme_title),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = stringResource(R.string.settings_now_playing_themes_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            onClick = { showPlayerThemeSheet = true },
                                            modifier = Modifier.testTag("setting_music_player_theme_row"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Palette,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    val themeRows = remember { MusicPlayerTheme.entries.chunked(2) }
                                    themeRows.forEach { rowThemes ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            rowThemes.forEach { theme ->
                                                val isSelected = settings.musicPlayerTheme == theme
                                                val previewPalette = theme.resolvePalette(ArtworkPalette.DefaultDark, accentOverride)
                                                val cardShape = RoundedCornerShape(16.dp)
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(cardShape)
                                                        .background(
                                                            if (darkTheme) Color(0xFF141720) else Color(0xFF1A1E29)
                                                        )
                                                        .border(
                                                            width = if (isSelected) 2.dp else 1.dp,
                                                            color = if (isSelected) {
                                                                previewPalette.primary
                                                            } else {
                                                                Color.White.copy(alpha = 0.14f)
                                                            },
                                                            shape = cardShape,
                                                        )
                                                        .clickable { viewModel.setMusicPlayerTheme(theme) }
                                                        .padding(10.dp)
                                                        .testTag("settings_theme_preview_${theme.name.lowercase()}"),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(1.2f),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        NowPlayingThemeStage(
                                                            theme = theme,
                                                            title = "Preview",
                                                            artist = "P.U Player",
                                                            artworkBitmap = null,
                                                            isPlaying = true,
                                                            progressFraction = 0.42f,
                                                            audioBands = FloatArray(12),
                                                            accentColor = previewPalette.primary,
                                                            secondaryColor = previewPalette.secondary,
                                                            deepBaseColor = previewPalette.deepBase,
                                                            isPreview = true,
                                                            modifier = Modifier.fillMaxSize(0.88f),
                                                        )
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                    ) {
                                                        Text(
                                                            text = stringResource(theme.labelRes()),
                                                            style = MaterialTheme.typography.labelLarge,
                                                            color = if (isSelected) previewPalette.primary else Color.White,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (isSelected) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Check,
                                                                contentDescription = null,
                                                                tint = previewPalette.primary,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "folders") {
                        StaggeredGlassBlock(visible = revealed, delayMs = 24) {
                            PreferenceGroup(
                                title = stringResource(R.string.settings_section_folders),
                                darkTheme = darkTheme,
                            ) {
                                if (scanProgress.isScanning || scanProgress.isEnriching) {
                                    ScanProgressBanner(
                                        progress = scanProgress,
                                        darkTheme = darkTheme,
                                        onCancel = viewModel::cancelFolderScan,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                    GroupDivider(darkTheme)
                                }
                                if (folders.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.settings_folders_empty),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    )
                                } else {
                                    folders.forEachIndexed { index, folder ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                                                .testTag("settings_folder_row_${folder.displayName}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FolderOpen,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = folder.displayName,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                )
                                                Text(
                                                    text = stringResource(
                                                        R.string.folder_item_counts,
                                                        folder.audioCount,
                                                        folder.videoCount,
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            androidx.compose.material3.IconButton(
                                                onClick = { viewModel.rescanFolder(folder.treeUri) },
                                                modifier = Modifier.testTag("settings_rescan_folder_${index}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Refresh,
                                                    contentDescription = stringResource(R.string.cd_rescan_folder, folder.displayName),
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                            androidx.compose.material3.IconButton(
                                                onClick = { folderToRemove = folder },
                                                modifier = Modifier.testTag("settings_remove_folder_${index}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = stringResource(R.string.cd_remove_folder, folder.displayName),
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                        GroupDivider(darkTheme)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { triggerDeviceScan() }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("settings_scan_device_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.settings_scan_device_storage),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_scan_device_storage_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                GroupDivider(darkTheme)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { addFolderLauncher.launch(null) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("settings_add_folder_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CreateNewFolder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_folders_add),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (onAddSongs != null) {
                                    GroupDivider(darkTheme)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onAddSongs() }
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                            .testTag("settings_add_songs_button"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.LibraryMusic,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.settings_add_songs_title),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = stringResource(R.string.settings_add_songs_subtitle),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (onAddVideos != null) {
                                    GroupDivider(darkTheme)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onAddVideos() }
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                            .testTag("settings_add_videos_button"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.VideoLibrary,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.settings_add_videos_title),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = stringResource(R.string.settings_add_videos_subtitle),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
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
                                GroupDivider(darkTheme)
                                SwitchPreferenceRow(
                                    title = stringResource(R.string.settings_auto_rotate_title),
                                    subtitle = stringResource(R.string.settings_auto_rotate_subtitle),
                                    checked = settings.autoRotateVideo,
                                    onCheckedChange = viewModel::setAutoRotateVideo,
                                    testTag = "setting_auto_rotate_switch",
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
        val accentOverride = LocalAccentOverride.current
        val currentPalette = settings.musicPlayerTheme.resolvePalette(ArtworkPalette.DefaultDark, accentOverride)
        MusicPlayerThemeSheet(
            selected = settings.musicPlayerTheme,
            artworkPalette = ArtworkPalette.DefaultDark,
            sheetColor = if (darkTheme) Color(0xF0151923) else Color(0xF2151923),
            accentColor = currentPalette.primary,
            accentOverride = accentOverride,
            onSelect = { theme ->
                viewModel.setMusicPlayerTheme(theme)
                showPlayerThemeSheet = false
            },
            onDismiss = { showPlayerThemeSheet = false },
        )
    }

    folderToRemove?.let { target ->
        GlassDialog(
            onDismissRequest = { folderToRemove = null },
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.settings_folders_remove_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_folders_remove_message,
                        target.displayName,
                        target.totalCount,
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeFolder(target)
                        folderToRemove = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_remove_folder_button"),
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showClearDialog) {
        GlassDialog(
            onDismissRequest = { showClearDialog = false },
            darkTheme = darkTheme,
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
        )
    }

    if (showClearMusicDialog) {
        GlassDialog(
            onDismissRequest = { showClearMusicDialog = false },
            darkTheme = darkTheme,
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
        )
    }

    if (showResetDialog) {
        GlassDialog(
            onDismissRequest = { showResetDialog = false },
            darkTheme = darkTheme,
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
