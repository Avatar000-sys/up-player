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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.settings.MusicPlayerTheme
import com.example.ui.theme.ArtworkGlassBackdrop
import com.example.ui.theme.ArtworkPalette
import com.example.ui.theme.DecodedArtworkBackdrop
import com.example.ui.theme.PlayerGlassPanel
import com.example.ui.theme.PlayerOnControl
import com.example.ui.theme.PlayerOnControlMuted

@StringRes
fun MusicPlayerTheme.labelRes(): Int = when (this) {
    MusicPlayerTheme.ARTWORK_GLASS -> R.string.music_theme_artwork_glass
    MusicPlayerTheme.VINYL_NOIR -> R.string.music_theme_vinyl_noir
    MusicPlayerTheme.AURORA_BOREALIS -> R.string.music_theme_aurora
    MusicPlayerTheme.SUNSET_VELVET -> R.string.music_theme_sunset
    MusicPlayerTheme.OCEANIC_GLASS -> R.string.music_theme_oceanic
    MusicPlayerTheme.MIDNIGHT_NEON -> R.string.music_theme_neon
    MusicPlayerTheme.PURE_OBSIDIAN -> R.string.music_theme_obsidian
}

@StringRes
fun MusicPlayerTheme.descriptionRes(): Int = when (this) {
    MusicPlayerTheme.ARTWORK_GLASS -> R.string.music_theme_artwork_glass_desc
    MusicPlayerTheme.VINYL_NOIR -> R.string.music_theme_vinyl_noir_desc
    MusicPlayerTheme.AURORA_BOREALIS -> R.string.music_theme_aurora_desc
    MusicPlayerTheme.SUNSET_VELVET -> R.string.music_theme_sunset_desc
    MusicPlayerTheme.OCEANIC_GLASS -> R.string.music_theme_oceanic_desc
    MusicPlayerTheme.MIDNIGHT_NEON -> R.string.music_theme_neon_desc
    MusicPlayerTheme.PURE_OBSIDIAN -> R.string.music_theme_obsidian_desc
}

fun MusicPlayerTheme.icon(): ImageVector = when (this) {
    MusicPlayerTheme.ARTWORK_GLASS -> Icons.Outlined.Image
    MusicPlayerTheme.VINYL_NOIR -> Icons.Outlined.Album
    MusicPlayerTheme.AURORA_BOREALIS -> Icons.Outlined.AutoAwesome
    MusicPlayerTheme.SUNSET_VELVET -> Icons.Outlined.WbTwilight
    MusicPlayerTheme.OCEANIC_GLASS -> Icons.Outlined.WaterDrop
    MusicPlayerTheme.MIDNIGHT_NEON -> Icons.Outlined.ElectricBolt
    MusicPlayerTheme.PURE_OBSIDIAN -> Icons.Outlined.DarkMode
}

/**
 * Resolves the active song player palette for the chosen theme.
 * ARTWORK_GLASS reflects the song banner colors directly; all other themes apply
 * a curated high-contrast palette suited to frosted glass controls.
 */
fun MusicPlayerTheme.resolvePalette(artworkPalette: ArtworkPalette): ArtworkPalette = when (this) {
    MusicPlayerTheme.ARTWORK_GLASS -> artworkPalette
    MusicPlayerTheme.VINYL_NOIR -> ArtworkPalette(
        primary = Color(0xFFE5C07B),
        secondary = Color(0xFFB87B3A),
        deepBase = Color(0xFF0E0C0A),
        lightTint = Color(0xFFF6F1E7),
        hasArtwork = artworkPalette.hasArtwork,
    )
    MusicPlayerTheme.AURORA_BOREALIS -> ArtworkPalette(
        primary = Color(0xFF2CEAA3),
        secondary = Color(0xFF4E7FFF),
        deepBase = Color(0xFF071516),
        lightTint = Color(0xFFE8FBF5),
        hasArtwork = artworkPalette.hasArtwork,
    )
    MusicPlayerTheme.SUNSET_VELVET -> ArtworkPalette(
        primary = Color(0xFFFF7A59),
        secondary = Color(0xFFD9468F),
        deepBase = Color(0xFF1A0C12),
        lightTint = Color(0xFFFDF0EC),
        hasArtwork = artworkPalette.hasArtwork,
    )
    MusicPlayerTheme.OCEANIC_GLASS -> ArtworkPalette(
        primary = Color(0xFF38BDF8),
        secondary = Color(0xFF2563EB),
        deepBase = Color(0xFF061121),
        lightTint = Color(0xFFEAF6FE),
        hasArtwork = artworkPalette.hasArtwork,
    )
    MusicPlayerTheme.MIDNIGHT_NEON -> ArtworkPalette(
        primary = Color(0xFFFF4DCA),
        secondary = Color(0xFF00E5FF),
        deepBase = Color(0xFF0B0616),
        lightTint = Color(0xFFF9ECFD),
        hasArtwork = artworkPalette.hasArtwork,
    )
    MusicPlayerTheme.PURE_OBSIDIAN -> ArtworkPalette(
        primary = Color(0xFFE2E8F0),
        secondary = Color(0xFF64748B),
        deepBase = Color(0xFF000000),
        lightTint = Color(0xFFF1F5F9),
        hasArtwork = false,
    )
}

/**
 * Full-screen backdrop tailored to the chosen Songs Player theme.
 */
@Composable
fun MusicThemeBackdrop(
    theme: MusicPlayerTheme,
    backdrop: DecodedArtworkBackdrop,
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
) {
    if (theme.isPureBlack) {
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

        if (theme == MusicPlayerTheme.VINYL_NOIR) {
            // Subtle large turntable concentric grooves across the background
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
        } else if (theme == MusicPlayerTheme.MIDNIGHT_NEON) {
            // Crisp dual neon corner glow vignette
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.primary.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                            center = Offset(0f, 0f),
                            radius = 900f,
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.secondary.copy(alpha = 0.20f),
                                Color.Transparent,
                            ),
                            center = Offset(1200f, 2200f),
                            radius = 900f,
                        ),
                    ),
            )
        }
    }
}

/**
 * Vinyl groove & gold spindle overlay rendered over the circular album disc in Vinyl Noir mode.
 */
@Composable
fun VinylDiscOverlay(
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension / 2f
        val grooveRatios = floatArrayOf(0.95f, 0.90f, 0.85f, 0.80f, 0.75f, 0.70f)
        grooveRatios.forEachIndexed { idx, ratio ->
            drawCircle(
                color = Color.Black.copy(alpha = if (idx % 2 == 0) 0.26f else 0.16f),
                radius = outerR * ratio,
                center = center,
                style = Stroke(width = 1.4.dp.toPx()),
            )
        }
        // Dark vinyl outer sheen band
        drawCircle(
            brush = Brush.sweepGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.10f),
                    0.18f to Color.Transparent,
                    0.50f to Color.White.copy(alpha = 0.08f),
                    0.68f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = 0.10f),
                ),
                center = center,
            ),
            radius = outerR * 0.96f,
            center = center,
            style = Stroke(width = outerR * 0.24f),
        )
        // Center turntable spindle ring
        drawCircle(
            color = Color(0xFF14110E),
            radius = outerR * 0.13f,
            center = center,
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.75f),
            radius = outerR * 0.13f,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.92f),
            radius = outerR * 0.045f,
            center = center,
        )
    }
}

/**
 * Glassmorphic theme picker modal sheet with live gradient swatch previews.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPlayerThemeSheet(
    selected: MusicPlayerTheme,
    artworkPalette: ArtworkPalette,
    sheetColor: Color,
    accentColor: Color,
    onSelect: (MusicPlayerTheme) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor,
        contentColor = PlayerOnControl,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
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
                val preview = theme.resolvePalette(artworkPalette)
                val isSelected = selected == theme
                PlayerGlassPanel(
                    shape = RoundedCornerShape(18.dp),
                    accentGlow = isSelected,
                    accentTint = if (isSelected) preview.primary else accentColor,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(theme) }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("music_theme_option_${theme.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Miniature live gradient preview swatch
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(if (theme.usesVinylDisc) CircleShape else RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = if (theme.isPureBlack) {
                                            listOf(Color(0xFF000000), Color(0xFF1E293B))
                                        } else {
                                            listOf(preview.primary, preview.secondary, preview.deepBase)
                                        },
                                    ),
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = if (isSelected) 0.72f else 0.28f),
                                    shape = if (theme.usesVinylDisc) CircleShape else RoundedCornerShape(14.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = theme.icon(),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(theme.labelRes()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) preview.primary else PlayerOnControl,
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
                                    .background(preview.primary.copy(alpha = 0.22f))
                                    .border(1.dp, preview.primary.copy(alpha = 0.65f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = preview.primary,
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
