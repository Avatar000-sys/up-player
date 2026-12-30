package com.example.data

data class VideoInfo(
    val name: String,
    val sizeBytes: Long? = null,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val mimeType: String? = null,
)

data class TrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean,
    val isExternal: Boolean = false,
)

enum class VideoScaleMode {
    FIT,
    FILL,
}

enum class VideoErrorKind {
    UNSUPPORTED_CODEC,
    CORRUPT_FILE,
    FILE_NOT_FOUND,
    PERMISSION_REVOKED,
    INVALID_SUBTITLE,
    NETWORK_ERROR,
    UNKNOWN,
}

data class VideoError(
    val kind: VideoErrorKind,
    val title: String,
    val message: String,
    val uri: String? = null,
    val canOfferRemoveFromRecent: Boolean = false,
)

object PlaybackSpeeds {
    val ALL = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    fun format(speed: Float): String {
        return when (speed) {
            1.0f -> "1×"
            2.0f -> "2×"
            0.5f -> "0.5×"
            0.75f -> "0.75×"
            1.25f -> "1.25×"
            1.5f -> "1.5×"
            else -> "${speed}×"
        }
    }
}
