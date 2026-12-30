package com.example.ui.folders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FolderScanProgress
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.LocalGlassAccent

@Composable
fun ScanProgressBanner(
    progress: FolderScanProgress,
    darkTheme: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalGlassAccent.current
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("folder_scan_progress_banner"),
        shape = RoundedCornerShape(20.dp),
        darkTheme = darkTheme,
        elevation = if (darkTheme) 0.dp else 10.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = accent,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (progress.isScanning) {
                        stringResource(
                            R.string.folder_scan_progress_title,
                            progress.folderName.ifBlank { "folder" },
                        )
                    } else {
                        stringResource(
                            R.string.folder_scan_enriching,
                            progress.enrichedCount,
                            progress.totalToEnrich.coerceAtLeast(1),
                        )
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (progress.isScanning) {
                    Text(
                        text = stringResource(R.string.folder_scan_files_found, progress.filesFound),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (progress.isScanning) {
                GlassButton(
                    onClick = onCancel,
                    darkTheme = darkTheme,
                    blurEnabled = false,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("folder_scan_cancel_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
