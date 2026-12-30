package com.example.ui.music

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DiscFull
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.settings.AccentColorOption
import com.example.settings.MusicPlayerTheme
import com.example.ui.theme.ArtworkGlassBackdrop
import com.example.ui.theme.ArtworkPalette
import com.example.ui.theme.DecodedArtworkBackdrop
import com.example.ui.theme.GlassSheet
import com.example.ui.theme.LocalIsAmoledTheme
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.PlayerOnControlMuted

@StringRes
fun MusicPlayerTheme.labelRes(): Int = when (this) {
    MusicPlayerTheme.CLASSIC -> R.string.music_theme_classic
    MusicPlayerTheme.CD -> R.string.music_theme_cd
    MusicPlayerTheme.VINYL -> R.string.music_theme_vinyl
    MusicPlayerTheme.CASSETTE -> R.string.music_theme_cassette
    MusicPlayerTheme.VISUALIZER -> R.string.music_theme_visualizer
    MusicPlayerTheme.MINIMAL -> R.string.music_theme_minimal
}

@StringRes
fun MusicPlayerTheme.descriptionRes(): Int = when (this) {
    MusicPlayerTheme.CLASSIC -> R.string.music_theme_classic_desc
    MusicPlayerTheme.CD -> R.string.music_theme_cd_desc
    MusicPlayerTheme.VINYL -> R.string.music_theme_vinyl_desc
    MusicPlayerTheme.CASSETTE -> R.string.music_theme_cassette_desc
    MusicPlayerTheme.VISUALIZER -> R.string.music_theme_visualizer_desc
    MusicPlayerTheme.MINIMAL -> R.string.music_theme_minimal_desc
}

fun MusicPlayerTheme.icon(): ImageVector = when (this) {
    MusicPlayerTheme.CLASSIC -> Icons.Outlined.Image
    MusicPlayerTheme.CD -> Icons.Outlined.DiscFull
    MusicPlayerTheme.VINYL -> Icons.Outlined.Album
    MusicPlayerTheme.CASSETTE -> Icons.Outlined.VideoLibrary
    MusicPlayerTheme.VISUALIZER -> Icons.Outlined.Equalizer
    MusicPlayerTheme.MINIMAL -> Icons.Outlined.TextFields
}

@StringRes
fun AccentColorOption.labelRes(): Int = when (this) {
    AccentColorOption.BLUE -> R.string.accent_blue
    AccentColorOption.PURPLE -> R.string.accent_purple
    AccentColorOption.GREEN -> R.string.accent_green
    AccentColorOption.ORANGE -> R.string.accent_orange
    AccentColorOption.RED -> R.string.accent_red
    AccentColorOption.ARTWORK -> R.string.accent_artwork
}

/**
 * Resolves the active song player palette for the chosen theme.
 * All 6 themes blend harmonically with the active artwork palette while maintaining
 * crisp contrast, and honor an optional user accent color override.
 */
fun MusicPlayerTheme.resolvePalette(
    artworkPalette: ArtworkPalette,
    accentOverride: Color? = null,
): ArtworkPalette {
    val base = when (this) {
        MusicPlayerTheme.CLASSIC -> artworkPalette
        MusicPlayerTheme.CD -> ArtworkPalette(
            primary = artworkPalette.primary,
            secondary = Color(0xFF7DD3FC),
            deepBase = Color(0xFF0A101B),
            lightTint = Color(0xFFEDF5FD),
            hasArtwork = artworkPalette.hasArtwork,
        )
        MusicPlayerTheme.VINYL -> ArtworkPalette(
            primary = artworkPalette.primary,
            secondary = Color(0xFFB88746),
            deepBase = Color(0xFF0E0C0A),
            lightTint = Color(0xFFF6F1E7),
            hasArtwork = artworkPalette.hasArtwork,
        )
        MusicPlayerTheme.CASSETTE -> ArtworkPalette(
            primary = artworkPalette.primary,
            secondary = Color(0xFFE07A5F),
            deepBase = Color(0xFF14110F),
            lightTint = Color(0xFFF5EFE6),
            hasArtwork = artworkPalette.hasArtwork,
        )
        MusicPlayerTheme.VISUALIZER -> ArtworkPalette(
            primary = artworkPalette.primary,
            secondary = artworkPalette.secondary,
            deepBase = Color(0xFF070C14),
            lightTint = Color(0xFFE8F4FC),
            hasArtwork = artworkPalette.hasArtwork,
        )
        MusicPlayerTheme.MINIMAL -> ArtworkPalette(
            primary = artworkPalette.primary,
            secondary = artworkPalette.secondary,
            deepBase = Color(0xFF050507),
            lightTint = Color(0xFFF4F5F7),
            hasArtwork = artworkPalette.hasArtwork,
        )
    }
    return if (accentOverride != null) {
        base.copy(primary = accentOverride)
    } else {
        base
    }
}

/**
 * Full-screen backdrop tailored to the chosen Now Playing theme and AMOLED setting.
 */
@Composable
fun MusicThemeBackdrop(
    theme: MusicPlayerTheme,
    backdrop: DecodedArtworkBackdrop,
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
) {
    val isAmoled = LocalIsAmoledTheme.current
    if (isAmoled) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        ArtworkGlassBackdrop(
            backdrop = backdrop,
            palette = palette,
            darkTheme = true,
            intensity = theme.artworkBlendAlpha,
        )

        if (theme == MusicPlayerTheme.VINYL) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.5f, size.height * 0.34f)
                val maxR = size.maxDimension * 0.65f
                val step = 18.dp.toPx()
                var r = 120.dp.toPx()
                while (r < maxR) {
                    drawCircle(
                        color = palette.primary.copy(alpha = 0.045f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    r += step
                }
            }
        } else if (theme == MusicPlayerTheme.VISUALIZER) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                palette.primary.copy(alpha = 0.14f),
                                Color.Transparent,
                                palette.secondary.copy(alpha = 0.14f),
                            )
                        )
                    ),
            )
        }
    }
}

/**
 * Glassmorphic theme picker modal sheet featuring live Canvas mini previews for all 6 themes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPlayerThemeSheet(
    selected: MusicPlayerTheme,
    artworkPalette: ArtworkPalette,
    sheetColor: Color,
    accentColor: Color,
    accentOverride: Color? = null,
    onSelect: (MusicPlayerTheme) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        onDismissRequest = onDismiss,
        darkTheme = true,
        containerTint = sheetColor,
        contentColor = PlayerOnControl,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.music_theme_title),
                style = MaterialTheme.typography.titleLarge,
                color = PlayerOnControl,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            MusicPlayerTheme.entries.forEach { theme ->
                val previewPalette = theme.resolvePalette(artworkPalette, accentOverride)
                val isSelected = selected == theme
                PlayerGlassPanel(
                    shape = RoundedCornerShape(18.dp),
                    accentGlow = isSelected,
                    accentTint = if (isSelected) previewPalette.primary else accentColor,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(theme) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("music_theme_option_${theme.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Live animated Canvas mini preview
                        Box(
                            modifier = Modifier.size(56.dp),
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
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(theme.labelRes()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) previewPalette.primary else PlayerOnControl,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(theme.descriptionRes()),
                                style = MaterialTheme.typography.bodySmall,
                                color = PlayerOnControlMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(previewPalette.primary.copy(alpha = 0.22f))
                                    .border(1.dp, previewPalette.primary.copy(alpha = 0.65f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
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
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
