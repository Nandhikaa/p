package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.WatermarkRepository
import com.example.data.fetchVideoFromLink
import com.example.export.ExportConfig
import com.example.export.FFmpegExporter
import com.example.model.ExportResolution
import com.example.model.ExportState
import com.example.model.FetchState
import com.example.model.Layer1State
import com.example.model.Layer2State
import com.example.model.Layer3State
import com.example.model.VideoCropSpec
import com.example.model.VideoPlatform
import com.example.model.WatermarkPosition
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Main VideoEditorViewModel managing Layer 2 (Main Content), Layer 3 (Local Watermark + Randomizer),
 * synchronized real-time ExoPlayer preview state, and HD/FHD MP4 export.
 */
class VideoEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val watermarkRepository = WatermarkRepository(application)
    private val exporter = FFmpegExporter(application)

    private val layer2AllowedPlatforms = setOf(
        VideoPlatform.TIKTOK,
        VideoPlatform.INSTAGRAM,
        VideoPlatform.DIRECT_VIDEO,
    )

    private val _layer2State = MutableStateFlow(Layer2State())
    val layer2State: StateFlow<Layer2State> = _layer2State.asStateFlow()

    private val _layer3State = MutableStateFlow(Layer3State())
    val layer3State: StateFlow<Layer3State> = _layer3State.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _restartPreviewSignal = MutableStateFlow(0)
    val restartPreviewSignal: StateFlow<Int> = _restartPreviewSignal.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private var layer2FetchJob: Job? = null
    private var exportJob: Job? = null

    init {
        viewModelScope.launch {
            watermarkRepository.watermarksFlow.collectLatest { items ->
                _layer3State.update { current ->
                    val preservedSelection = current.selectedWatermarkId
                        ?.takeIf { id -> items.any { it.id == id } }
                        ?: items.firstOrNull()?.id
                    current.copy(
                        watermarks = items,
                        selectedWatermarkId = preservedSelection,
                    )
                }
            }
        }
    }

    // --- Layer 2: Video Konten Utama (Paste Link Only) ---

    fun onLayer2UrlChanged(url: String) {
        _layer2State.update { it.copy(urlInput = url) }
    }

    fun pasteLayer2Link(clipboardText: String?) {
        val text = clipboardText?.trim().orEmpty()
        if (text.isNotEmpty()) {
            _layer2State.update { it.copy(urlInput = text) }
        } else {
            _layer2State.update {
                it.copy(errorDialogMessage = "Clipboard kosong. Salin link TikTok atau Instagram terlebih dahulu.")
            }
        }
    }

    fun fetchLayer2Video() {
        val url = _layer2State.value.urlInput.trim()
        if (url.isEmpty()) {
            _layer2State.update {
                it.copy(
                    fetchState = FetchState.Error("Link belum diisi."),
                    errorDialogMessage = "Masukkan atau paste link video TikTok / Instagram terlebih dahulu.",
                )
            }
            return
        }

        layer2FetchJob?.cancel()
        layer2FetchJob = viewModelScope.launch {
            _layer2State.update {
                it.copy(
                    fetchState = FetchState.Loading(0.05f, "Menghubungkan..."),
                    errorDialogMessage = null,
                )
            }

            val result = fetchVideoFromLink(
                url = url,
                context = getApplication(),
                allowedPlatforms = layer2AllowedPlatforms,
                filePrefix = "layer2_main",
                onProgress = { progress, message ->
                    _layer2State.update { state ->
                        state.copy(fetchState = FetchState.Loading(progress, message))
                    }
                },
            )

            result.fold(
                onSuccess = { fetchedVideo ->
                    _layer2State.update {
                        it.copy(
                            fetchState = FetchState.Success(fetchedVideo),
                            fetchedVideo = fetchedVideo,
                            errorDialogMessage = null,
                        )
                    }
                },
                onFailure = { error ->
                    val errorMsg = error.message ?: "Terjadi kesalahan saat mengambil video dari link."
                    _layer2State.update {
                        it.copy(
                            fetchState = FetchState.Error(errorMsg),
                            errorDialogMessage = errorMsg,
                        )
                    }
                },
            )
        }
    }

    fun onLayer2SizeChanged(sizePercent: Float) {
        _layer2State.update { it.copy(sizePercent = sizePercent.coerceIn(0.70f, 0.90f)) }
    }

    fun onLayer2CropTopChanged(value: Float) {
        _layer2State.update { state ->
            val maxAllowed = (0.60f - state.crop.bottom).coerceIn(0f, 0.30f)
            state.copy(crop = state.crop.copy(top = value.coerceIn(0f, maxAllowed)))
        }
    }

    fun onLayer2CropBottomChanged(value: Float) {
        _layer2State.update { state ->
            val maxAllowed = (0.60f - state.crop.top).coerceIn(0f, 0.30f)
            state.copy(crop = state.crop.copy(bottom = value.coerceIn(0f, maxAllowed)))
        }
    }

    fun onLayer2CropLeftChanged(value: Float) {
        _layer2State.update { state ->
            val maxAllowed = (0.60f - state.crop.right).coerceIn(0f, 0.30f)
            state.copy(crop = state.crop.copy(left = value.coerceIn(0f, maxAllowed)))
        }
    }

    fun onLayer2CropRightChanged(value: Float) {
        _layer2State.update { state ->
            val maxAllowed = (0.60f - state.crop.left).coerceIn(0f, 0.30f)
            state.copy(crop = state.crop.copy(right = value.coerceIn(0f, maxAllowed)))
        }
    }

    fun applyLayer2CropPreset(crop: VideoCropSpec) {
        _layer2State.update { it.copy(crop = crop) }
    }

    fun dismissLayer2ErrorDialog() {
        _layer2State.update { it.copy(errorDialogMessage = null) }
    }

    // --- Layer 3: Watermark Lokal (PNG / Video Transparan) ---

    fun addLocalWatermarks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = watermarkRepository.importWatermarks(uris)
            if (added.isNotEmpty()) {
                _layer3State.update { current ->
                    current.copy(selectedWatermarkId = added.last().id)
                }
                _snackbarMessage.tryEmit("${added.size} watermark berhasil ditambahkan ke daftar.")
            } else {
                _snackbarMessage.tryEmit("Gagal membaca file watermark yang dipilih.")
            }
        }
    }

    fun selectWatermark(id: String) {
        _layer3State.update { it.copy(selectedWatermarkId = id) }
    }

    fun removeWatermark(id: String) {
        viewModelScope.launch {
            watermarkRepository.removeWatermark(id)
        }
    }

    fun onLayer3SizeChanged(sizePercent: Float) {
        _layer3State.update { it.copy(sizePercent = sizePercent.coerceIn(0.25f, 0.60f)) }
    }

    fun onWatermarkPositionSelected(position: WatermarkPosition) {
        _layer3State.update { it.copy(position = position) }
    }

    /**
     * FITUR RANDOM (HANYA LAYER 3):
     * 1) Picks random watermark from local folder list
     * 2) Moves to random centered 20% vertical zone [Tengah-Atas (20%) / Tengah-Bawah (20%)]
     * 3) Sets random size between 25% and 60%
     * Layer 1 & Layer 2 are NEVER modified.
     */
    fun randomizeWatermark() {
        val current = _layer3State.value
        val items = current.watermarks

        val nextWatermarkId = when {
            items.isEmpty() -> null
            items.size == 1 -> items.first().id
            else -> {
                val others = items.filter { it.id != current.selectedWatermarkId }
                others[Random.nextInt(others.size)].id
            }
        }

        // Only Tengah-Atas (20%) or Tengah-Bawah (20%), randomized cleanly
        val allPositions = WatermarkPosition.entries
        val nextPosition = allPositions[Random.nextInt(allPositions.size)]

        // Random integer percent between 25 and 60 inclusive
        val nextSizePercent = Random.nextInt(25, 61) / 100f

        _layer3State.update {
            it.copy(
                selectedWatermarkId = nextWatermarkId,
                position = nextPosition,
                sizePercent = nextSizePercent,
            )
        }

        if (items.isEmpty()) {
            _snackbarMessage.tryEmit(
                "Posisi (${nextPosition.label}) & ukuran (${(nextSizePercent * 100).toInt()}%) diacak. Pilih watermark lokal terlebih dahulu."
            )
        }
    }

    // --- Preview Playback Controls ---

    fun startSyncedPreview(layer1State: Layer1State) {
        val hasL2 = _layer2State.value.fetchedVideo != null
        val hasL1Video = layer1State.fetchedVideo != null && !layer1State.fetchedVideo.isImage
        if (!hasL2 && !hasL1Video) {
            _snackbarMessage.tryEmit("Fetch video Layer 2 (Konten Utama) terlebih dahulu untuk memutar Preview.")
            return
        }
        _restartPreviewSignal.update { it + 1 }
        _isPlaying.value = true
    }

    fun togglePlayPause(layer1State: Layer1State) {
        val hasL2 = _layer2State.value.fetchedVideo != null
        val hasL1Video = layer1State.fetchedVideo != null && !layer1State.fetchedVideo.isImage
        if (!hasL2 && !hasL1Video) {
            _snackbarMessage.tryEmit("Fetch video Layer 2 (Konten Utama) terlebih dahulu untuk memutar Preview.")
            return
        }
        _isPlaying.update { !it }
    }

    fun setPlaying(playing: Boolean) {
        _isPlaying.value = playing
    }

    // --- Export HD / FHD MP4 ---

    fun exportVideo(resolution: ExportResolution, layer1State: Layer1State) {
        val l1Video = layer1State.fetchedVideo
        val l2Video = _layer2State.value.fetchedVideo

        if (l2Video == null) {
            _exportState.value = ExportState.Error(
                "Video Layer 2 (Konten Utama) wajib di-fetch terlebih dahulu karena durasi & audio video output mengikuti Layer 2."
            )
            return
        }

        // Pause live ExoPlayer instances so hardware codecs are free for export
        _isPlaying.value = false

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportState.Exporting(
                resolution = resolution,
                progress = 0.01f,
                statusText = "Menyiapkan encoder ${resolution.label} (30fps)...",
            )

            val config = ExportConfig(
                resolution = resolution,
                layer1VideoPath = l1Video?.localFilePath,
                layer1IsImage = l1Video?.isImage == true,
                layer1Opacity = layer1State.opacity,
                layer1BlurRadius = layer1State.blurRadius,
                layer2VideoPath = l2Video.localFilePath,
                layer2SizePercent = _layer2State.value.sizePercent,
                layer2Crop = _layer2State.value.crop,
                layer3Watermark = _layer3State.value.activeWatermark,
                layer3Position = _layer3State.value.position,
                layer3SizePercent = _layer3State.value.sizePercent,
            )

            try {
                val result = exporter.exportCompositeVideo(
                    config = config,
                    onProgress = { progress, status ->
                        _exportState.value = ExportState.Exporting(
                            resolution = resolution,
                            progress = progress.coerceIn(0f, 1f),
                            statusText = status,
                        )
                    },
                )

                result.fold(
                    onSuccess = { exported ->
                        _exportState.value = ExportState.Success(
                            resolution = resolution,
                            galleryUri = exported.galleryUri,
                            displayName = exported.displayName,
                        )
                    },
                    onFailure = { err ->
                        if (err is CancellationException) {
                            _exportState.value = ExportState.Idle
                        } else {
                            _exportState.value = ExportState.Error(
                                err.message ?: "Gagal merender video MP4."
                            )
                        }
                    },
                )
            } catch (_: CancellationException) {
                _exportState.value = ExportState.Idle
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _exportState.value = ExportState.Idle
    }

    fun dismissExportState() {
        _exportState.value = ExportState.Idle
    }
}
