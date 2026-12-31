package com.example.ui.streams

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.torrent.AddTorrentResult
import com.example.torrent.TorrentDownloadEntity
import com.example.torrent.TorrentLinkParser
import com.example.torrent.TorrentMediaFile
import com.example.torrent.TorrentRepository
import com.example.torrent.TorrentDownloadService
import com.example.torrent.TorrentStatus
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassDialog
import java.io.File
import kotlinx.coroutines.launch

@Composable
internal fun rememberTorrentUiController(
    torrentRepository: TorrentRepository,
    incomingTorrentLink: String?,
    onIncomingTorrentConsumed: () -> Unit,
    onShowMessage: (String) -> Unit,
): TorrentUiState {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val downloads by torrentRepository.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val liveDiagnostics by TorrentDownloadService.liveDiagnostics.collectAsStateWithLifecycle()

    var urlInput by rememberSaveable { mutableStateOf("") }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var pendingDownloadAfterPermission by remember { mutableStateOf<String?>(null) }
    var torrentToDelete by remember { mutableStateOf<TorrentDownloadEntity?>(null) }
    var torrentFilesToPick by remember { mutableStateOf<Pair<TorrentDownloadEntity, List<TorrentMediaFile>>?>(null) }

    val startDownload: (String) -> Unit = { raw ->
        focusManager.clearFocus()
        scope.launch {
            when (val result = torrentRepository.addTorrentLink(raw)) {
                is AddTorrentResult.Started -> {
                    urlInput = ""
                    inlineError = null
                    onShowMessage(
                        context.getString(
                            if (result.alreadyExists) R.string.torrent_exists_toast else R.string.torrent_started_toast
                        )
                    )
                }
                is AddTorrentResult.Failed -> {
                    inlineError = result.message
                    onShowMessage(result.message)
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        val pending = pendingDownloadAfterPermission
        pendingDownloadAfterPermission = null
        if (!pending.isNullOrBlank()) {
            startDownload(pending)
        }
    }

    val submitDownload: (String) -> Unit = { raw ->
        val trimmed = raw.trim()
        val parsed = TorrentLinkParser.parse(trimmed)
        if (parsed is com.example.torrent.TorrentSource.Invalid) {
            inlineError = parsed.reason
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadAfterPermission = trimmed
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startDownload(trimmed)
        }
    }

    LaunchedEffect(incomingTorrentLink) {
        val link = incomingTorrentLink?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        urlInput = link
        inlineError = null
        onIncomingTorrentConsumed()
    }

    return TorrentUiState(
        downloads = downloads,
        liveDiagnostics = liveDiagnostics,
        urlInput = urlInput,
        inlineError = inlineError,
        torrentToDelete = torrentToDelete,
        torrentFilesToPick = torrentFilesToPick,
        onUrlInputChanged = {
            urlInput = it
            inlineError = null
        },
        onSubmitDownload = { submitDownload(urlInput) },
        onPause = torrentRepository::pause,
        onResume = torrentRepository::resume,
        onRetry = torrentRepository::retry,
        onRequestDelete = { torrentToDelete = it },
        onDismissDelete = { torrentToDelete = null },
        onConfirmDelete = { entity, deleteFiles ->
            torrentToDelete = null
            torrentRepository.remove(entity.id, deleteFiles)
            onShowMessage(context.getString(R.string.torrent_removed_toast, entity.title))
        },
        onShowFiles = { entity, files -> torrentFilesToPick = entity to files },
        onDismissFiles = { torrentFilesToPick = null },
    )
}

internal data class TorrentUiState(
    val downloads: List<TorrentDownloadEntity>,
    val liveDiagnostics: Map<Long, String> = emptyMap(),
    val urlInput: String,
    val inlineError: String?,
    val torrentToDelete: TorrentDownloadEntity?,
    val torrentFilesToPick: Pair<TorrentDownloadEntity, List<TorrentMediaFile>>?,
    val onUrlInputChanged: (String) -> Unit,
    val onSubmitDownload: () -> Unit,
    val onPause: (Long) -> Unit,
    val onResume: (Long) -> Unit,
    val onRetry: (TorrentDownloadEntity) -> Unit,
    val onRequestDelete: (TorrentDownloadEntity) -> Unit,
    val onDismissDelete: () -> Unit,
    val onConfirmDelete: (TorrentDownloadEntity, Boolean) -> Unit,
    val onShowFiles: (TorrentDownloadEntity, List<TorrentMediaFile>) -> Unit,
    val onDismissFiles: () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.torrentSectionItems(
    uiState: TorrentUiState,
    torrentRepository: TorrentRepository,
    context: Context,
    darkTheme: Boolean,
    accent: Color,
    onPickTorrentFile: () -> Unit,
    onPlayLocalVideo: (uri: String, title: String) -> Unit,
    onPlayLocalAudio: (uri: Uri) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    item(key = "torrent_input_card") {
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent,
            unfocusedBorderColor = if (darkTheme) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.16f),
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            cursorColor = accent,
        )

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            darkTheme = darkTheme,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.torrent_header_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.torrent_header_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = uiState.onUrlInputChanged,
                    placeholder = { Text(stringResource(R.string.torrent_url_placeholder)) },
                    leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.urlInput.isNotEmpty()) {
                            IconButton(onClick = { uiState.onUrlInputChanged("") }) {
                                Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        } else {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                if (!text.isNullOrBlank()) {
                                    uiState.onUrlInputChanged(text)
                                }
                            }) {
                                Icon(
                                    Icons.Outlined.ContentPaste,
                                    contentDescription = stringResource(R.string.cd_paste_url),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { uiState.onSubmitDownload() }),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("torrent_url_input"),
                )

                uiState.inlineError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassButton(
                        onClick = uiState.onSubmitDownload,
                        primary = true,
                        darkTheme = darkTheme,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("torrent_download_button"),
                    ) {
                        Icon(Icons.Outlined.Download, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.torrent_download_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }

                    GlassButton(
                        onClick = onPickTorrentFile,
                        darkTheme = darkTheme,
                        blurEnabled = false,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("torrent_pick_file_button"),
                    ) {
                        Icon(
                            Icons.Outlined.FolderOpen,
                            null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.torrent_pick_file_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.torrent_legal_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (uiState.downloads.isEmpty()) {
        item(key = "torrent_empty") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                darkTheme = darkTheme,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = stringResource(R.string.torrent_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.torrent_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    } else {
        itemsIndexed(
            items = uiState.downloads,
            key = { _, item -> "tor_${item.id}" },
            contentType = { _, _ -> "torrent_card" },
        ) { index, entity ->
            val mediaFiles = remember(entity.mediaFilesJson) {
                torrentRepository.decodeMediaFiles(entity)
            }
            TorrentDownloadCard(
                entity = entity,
                mediaFiles = mediaFiles,
                diagnosticText = uiState.liveDiagnostics[entity.id],
                darkTheme = darkTheme,
                accent = accent,
                testTag = "torrent_item_row_$index",
                onPause = { uiState.onPause(entity.id) },
                onResume = { uiState.onResume(entity.id) },
                onRetry = { uiState.onRetry(entity) },
                onDelete = { uiState.onRequestDelete(entity) },
                onPlay = {
                    when {
                        mediaFiles.isEmpty() -> {
                            onShowMessage(context.getString(R.string.torrent_no_playable_files))
                        }
                        mediaFiles.size == 1 -> {
                            val single = mediaFiles.first()
                            val uri = Uri.fromFile(File(single.absolutePath))
                            if (single.isAudio) {
                                onPlayLocalAudio(uri)
                            } else {
                                onPlayLocalVideo(uri.toString(), single.displayName)
                            }
                        }
                        else -> uiState.onShowFiles(entity, mediaFiles)
                    }
                },
            )
        }
    }
}

@Composable
internal fun TorrentDialogsHost(
    uiState: TorrentUiState,
    darkTheme: Boolean,
    accent: Color,
    onPlayLocalVideo: (uri: String, title: String) -> Unit,
    onPlayLocalAudio: (uri: Uri) -> Unit,
) {
    uiState.torrentToDelete?.let { target ->
        GlassDialog(
            onDismissRequest = uiState.onDismissDelete,
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.torrent_delete_title)) },
            text = {
                Text(stringResource(R.string.torrent_delete_message, target.title))
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { uiState.onConfirmDelete(target, false) }) {
                        Text(stringResource(R.string.torrent_delete_keep_files))
                    }
                    TextButton(
                        onClick = { uiState.onConfirmDelete(target, true) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.torrent_delete_with_files))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = uiState.onDismissDelete) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    uiState.torrentFilesToPick?.let { (entity, files) ->
        GlassDialog(
            onDismissRequest = uiState.onDismissFiles,
            darkTheme = darkTheme,
            title = { Text(stringResource(R.string.torrent_files_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    files.forEach { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                                )
                                .clickable {
                                    uiState.onDismissFiles()
                                    val uri = Uri.fromFile(File(file.absolutePath))
                                    if (file.isAudio) {
                                        onPlayLocalAudio(uri)
                                    } else {
                                        onPlayLocalVideo(uri.toString(), file.displayName)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (file.isAudio) Icons.Outlined.AudioFile else Icons.Outlined.Movie,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = TorrentLinkParser.formatBytes(file.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = stringResource(R.string.cd_torrent_play, file.displayName),
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = uiState.onDismissFiles) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TorrentDownloadCard(
    entity: TorrentDownloadEntity,
    mediaFiles: List<TorrentMediaFile>,
    diagnosticText: String?,
    darkTheme: Boolean,
    accent: Color,
    testTag: String,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit,
) {
    val status = entity.parsedStatus
    val pct = (entity.progress * 100f).toInt().coerceIn(0, 100)
    val statusLabel = when (status) {
        TorrentStatus.QUEUED -> stringResource(R.string.torrent_status_queued)
        TorrentStatus.FETCHING_METADATA -> stringResource(R.string.torrent_status_metadata)
        TorrentStatus.DOWNLOADING -> stringResource(R.string.torrent_status_downloading)
        TorrentStatus.PAUSED -> stringResource(R.string.torrent_status_paused)
        TorrentStatus.COMPLETED -> stringResource(R.string.torrent_status_completed)
        TorrentStatus.ERROR -> stringResource(R.string.torrent_status_error)
    }
    val statusColor = when (status) {
        TorrentStatus.COMPLETED -> Color(0xFF16A34A)
        TorrentStatus.ERROR -> MaterialTheme.colorScheme.error
        TorrentStatus.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> accent
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        darkTheme = darkTheme,
        blurEnabled = false,
        elevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when (status) {
                            TorrentStatus.COMPLETED -> Icons.Outlined.Movie
                            TorrentStatus.ERROR -> Icons.Outlined.ErrorOutline
                            TorrentStatus.PAUSED -> Icons.Outlined.Pause
                            else -> Icons.Outlined.Download
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(statusLabel)
                            if (status == TorrentStatus.DOWNLOADING) {
                                append(" · $pct%")
                                if (entity.downloadSpeedBps > 0L) {
                                    append(" · ${TorrentLinkParser.formatSpeed(entity.downloadSpeedBps)}")
                                }
                            } else if (status == TorrentStatus.COMPLETED && entity.totalBytes > 0L) {
                                append(" · ${TorrentLinkParser.formatBytes(entity.totalBytes)}")
                            } else if (status == TorrentStatus.PAUSED && entity.totalBytes > 0L) {
                                append(" · $pct%")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_torrent_remove, entity.title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (status == TorrentStatus.FETCHING_METADATA || status == TorrentStatus.QUEUED) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = accent,
                    trackColor = if (darkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f),
                )
                if (!diagnosticText.isNullOrBlank()) {
                    Text(
                        text = diagnosticText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (status == TorrentStatus.DOWNLOADING || status == TorrentStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { entity.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = statusColor,
                    trackColor = if (darkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f),
                )
            }

            if (status == TorrentStatus.DOWNLOADING || status == TorrentStatus.PAUSED) {
                val statsLine = buildString {
                    append(TorrentLinkParser.formatBytes(entity.downloadedBytes))
                    if (entity.totalBytes > 0L) {
                        append(" / ${TorrentLinkParser.formatBytes(entity.totalBytes)}")
                    }
                    if (status == TorrentStatus.DOWNLOADING) {
                        if (entity.seeds > 0) {
                            append(" · ${entity.seeds} seeds · ${entity.peers} peers")
                        } else {
                            append(" · ${entity.peers} peers")
                        }
                        if (entity.downloadSpeedBps > 0L && entity.remainingBytes > 0L) {
                            append(" · ETA ${TorrentLinkParser.formatEta(entity.remainingBytes, entity.downloadSpeedBps)}")
                        }
                    }
                }
                Text(
                    text = statsLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (status == TorrentStatus.ERROR && !entity.errorMessage.isNullOrBlank()) {
                Text(
                    text = entity.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (status) {
                    TorrentStatus.COMPLETED -> {
                        GlassButton(
                            onClick = onPlay,
                            primary = true,
                            darkTheme = darkTheme,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (mediaFiles.size > 1) {
                                    stringResource(R.string.torrent_action_choose_file, mediaFiles.size)
                                } else {
                                    stringResource(R.string.torrent_action_play)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                    TorrentStatus.DOWNLOADING, TorrentStatus.FETCHING_METADATA, TorrentStatus.QUEUED -> {
                        GlassButton(
                            onClick = onPause,
                            darkTheme = darkTheme,
                            blurEnabled = false,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.Pause, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.torrent_action_pause),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    TorrentStatus.PAUSED -> {
                        GlassButton(
                            onClick = onResume,
                            primary = true,
                            darkTheme = darkTheme,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.torrent_action_resume),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                    TorrentStatus.ERROR -> {
                        GlassButton(
                            onClick = onRetry,
                            primary = true,
                            darkTheme = darkTheme,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Outlined.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.action_retry),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}
