package com.example.model

enum class VideoPlatform(val displayName: String) {
    PINTEREST("Pinterest"),
    TIKTOK("TikTok"),
    INSTAGRAM("Instagram"),
    DIRECT_VIDEO("Direct Video"),
}

/**
 * Watermark positions: horizontally centered, near top 20% or bottom 20% only.
 */
enum class WatermarkPosition(val label: String) {
    TOP_CENTER("Tengah-Atas (20%)"),
    BOTTOM_CENTER("Tengah-Bawah (20%)"),
}

enum class WatermarkType {
    IMAGE_PNG,
    VIDEO,
}

data class WatermarkItem(
    val id: String,
    val displayName: String,
    val filePath: String,
    val type: WatermarkType,
)

/**
 * Edge crop percentages (0.0f..0.30f each) for trimming out source watermarks from input video links.
 */
data class VideoCropSpec(
    val top: Float = 0f,
    val bottom: Float = 0f,
    val left: Float = 0f,
    val right: Float = 0f,
) {
    val isActive: Boolean
        get() = top > 0.005f || bottom > 0.005f || left > 0.005f || right > 0.005f

    val visibleWidthFraction: Float
        get() = (1f - left - right).coerceAtLeast(0.40f)

    val visibleHeightFraction: Float
        get() = (1f - top - bottom).coerceAtLeast(0.40f)
}

enum class ExportResolution(
    val width: Int,
    val height: Int,
    val bitrateBps: Int,
    val label: String,
    val fileTag: String,
) {
    HD(
        width = 720,
        height = 1280,
        bitrateBps = 8_000_000,
        label = "HD 720×1280",
        fileTag = "HD_720p",
    ),
    FHD(
        width = 1080,
        height = 1920,
        bitrateBps = 16_000_000,
        label = "FHD 1080×1920",
        fileTag = "FHD_1080p",
    ),
}

data class FetchedVideo(
    val sourceUrl: String,
    val localFilePath: String,
    val platform: VideoPlatform,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val isImage: Boolean = false,
)

sealed interface FetchState {
    data object Idle : FetchState
    data class Loading(val progress: Float = 0f, val message: String = "Mengambil media...") : FetchState
    data class Success(val video: FetchedVideo) : FetchState
    data class Error(val message: String) : FetchState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(
        val resolution: ExportResolution,
        val progress: Float,
        val statusText: String,
    ) : ExportState

    data class Success(
        val resolution: ExportResolution,
        val galleryUri: String,
        val displayName: String,
    ) : ExportState

    data class Error(val message: String) : ExportState
}

data class Layer1State(
    val urlInput: String = "",
    val pinterestKeyword: String = "foto estetik",
    val fetchState: FetchState = FetchState.Idle,
    val fetchedVideo: FetchedVideo? = null,
    val opacity: Float = 1.0f,
    val blurRadius: Float = 0f,
    val errorDialogMessage: String? = null,
)

data class Layer2State(
    val urlInput: String = "",
    val fetchState: FetchState = FetchState.Idle,
    val fetchedVideo: FetchedVideo? = null,
    val sizePercent: Float = 0.80f,
    val crop: VideoCropSpec = VideoCropSpec(),
    val errorDialogMessage: String? = null,
)

data class Layer3State(
    val watermarks: List<WatermarkItem> = emptyList(),
    val selectedWatermarkId: String? = null,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_CENTER,
    val sizePercent: Float = 0.35f,
) {
    val activeWatermark: WatermarkItem?
        get() = watermarks.firstOrNull { it.id == selectedWatermarkId } ?: watermarks.firstOrNull()
}
