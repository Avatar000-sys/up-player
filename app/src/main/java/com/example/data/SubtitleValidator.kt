package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class ValidatedSubtitle(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
)

object SubtitleValidator {
    private val SRT_TIMESTAMP_REGEX = Regex("""\d{2}:\d{2}:\d{2}[,.]\d{3}\s*-->\s*\d{2}:\d{2}:\d{2}[,.]\d{3}""")
    private val VTT_TIMESTAMP_REGEX = Regex("""(\d{2}:)?\d{2}:\d{2}\.\d{3}\s*-->\s*(\d{2}:)?\d{2}:\d{2}\.\d{3}""")

    suspend fun validate(context: Context, uri: Uri): ValidatedSubtitle? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = resolveDisplayName(context, uri)
        val lowerName = displayName.lowercase()
        val mimeHint = resolver.getType(uri)?.lowercase().orEmpty()

        val sampleLines = try {
            resolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                    buildList<String> {
                        var lineCount = 0
                        var line = reader.readLine()
                        while (line != null && lineCount < 60) {
                            add(line.removePrefix("\uFEFF"))
                            lineCount++
                            line = reader.readLine()
                        }
                    }
                }
            } ?: return@withContext null
        } catch (_: Exception) {
            return@withContext null
        }

        if (sampleLines.all { it.isBlank() }) return@withContext null

        val firstNonBlank = sampleLines.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val contentJoined = sampleLines.joinToString("\n")

        val isVtt = firstNonBlank.startsWith("WEBVTT") ||
            ((lowerName.endsWith(".vtt") || mimeHint.contains("vtt")) && VTT_TIMESTAMP_REGEX.containsMatchIn(contentJoined))

        val isSrt = SRT_TIMESTAMP_REGEX.containsMatchIn(contentJoined) &&
            !firstNonBlank.startsWith("WEBVTT")

        val mimeType = when {
            isVtt -> MimeTypes.TEXT_VTT
            isSrt -> MimeTypes.APPLICATION_SUBRIP
            else -> return@withContext null
        }

        ValidatedSubtitle(
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
        )
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "subtitles"
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "subtitles"
        }
    }
}
