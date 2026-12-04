package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.fetchPinterestImageByKeyword
import com.example.data.fetchVideoFromLink
import com.example.model.FetchState
import com.example.model.Layer1State
import com.example.model.VideoPlatform
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Dedicated ViewModel for Layer 1 (Background Estetik).
 * Strictly isolated from Layer 3's random watermark feature so Layer 1 never changes on randomize.
 */
class Layer1ViewModel(application: Application) : AndroidViewModel(application) {

    private val allowedPlatforms = setOf(
        VideoPlatform.PINTEREST,
        VideoPlatform.TIKTOK,
        VideoPlatform.INSTAGRAM,
        VideoPlatform.DIRECT_VIDEO,
    )

    private val _uiState = MutableStateFlow(Layer1State())
    val uiState: StateFlow<Layer1State> = _uiState.asStateFlow()

    private val recentlyUsedPinterestUrls = mutableSetOf<String>()
    private var fetchJob: Job? = null

    fun onUrlChanged(url: String) {
        _uiState.update { it.copy(urlInput = url) }
    }

    fun onPinterestKeywordChanged(keyword: String) {
        _uiState.update { it.copy(pinterestKeyword = keyword) }
    }

    fun pasteLink(clipboardText: String?) {
        val text = clipboardText?.trim().orEmpty()
        if (text.isNotEmpty()) {
            _uiState.update { it.copy(urlInput = text) }
        } else {
            _uiState.update {
                it.copy(errorDialogMessage = "Clipboard kosong. Salin link Pinterest, TikTok, atau Instagram terlebih dahulu.")
            }
        }
    }

    fun fetchVideo() {
        val url = _uiState.value.urlInput.trim()
        if (url.isEmpty()) {
            _uiState.update {
                it.copy(
                    fetchState = FetchState.Error("Link belum diisi."),
                    errorDialogMessage = "Masukkan atau paste link video Pinterest / TikTok / Instagram terlebih dahulu.",
                )
            }
            return
        }

        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    fetchState = FetchState.Loading(0.05f, "Menghubungkan..."),
                    errorDialogMessage = null,
                )
            }

            val result = fetchVideoFromLink(
                url = url,
                context = getApplication(),
                allowedPlatforms = allowedPlatforms,
                filePrefix = "layer1_bg",
                onProgress = { progress, message ->
                    _uiState.update { state ->
                        state.copy(fetchState = FetchState.Loading(progress, message))
                    }
                },
            )

            result.fold(
                onSuccess = { fetchedVideo ->
                    _uiState.update {
                        it.copy(
                            fetchState = FetchState.Success(fetchedVideo),
                            fetchedVideo = fetchedVideo,
                            errorDialogMessage = null,
                        )
                    }
                },
                onFailure = { error ->
                    val errorMsg = error.message ?: "Terjadi kesalahan saat mengambil video dari link."
                    _uiState.update {
                        it.copy(
                            fetchState = FetchState.Error(errorMsg),
                            errorDialogMessage = errorMsg,
                        )
                    }
                },
            )
        }
    }

    fun generateFromPinterest() {
        val keyword = _uiState.value.pinterestKeyword.trim().ifEmpty { "foto estetik" }
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pinterestKeyword = keyword,
                    fetchState = FetchState.Loading(0.05f, "Mencari \"$keyword\" di Pinterest..."),
                    errorDialogMessage = null,
                )
            }

            val result = fetchPinterestImageByKeyword(
                keyword = keyword,
                context = getApplication(),
                recentlyUsedUrls = recentlyUsedPinterestUrls.toSet(),
                onProgress = { progress, message ->
                    _uiState.update { state ->
                        state.copy(fetchState = FetchState.Loading(progress, message))
                    }
                },
            )

            result.fold(
                onSuccess = { fetchedPhoto ->
                    recentlyUsedPinterestUrls.add(fetchedPhoto.sourceUrl)
                    if (recentlyUsedPinterestUrls.size > 30) {
                        recentlyUsedPinterestUrls.clear()
                    }
                    _uiState.update {
                        it.copy(
                            urlInput = fetchedPhoto.sourceUrl,
                            fetchState = FetchState.Success(fetchedPhoto),
                            fetchedVideo = fetchedPhoto,
                            errorDialogMessage = null,
                        )
                    }
                },
                onFailure = { error ->
                    val errorMsg = error.message ?: "Gagal mengambil foto estetik dari Pinterest."
                    _uiState.update {
                        it.copy(
                            fetchState = FetchState.Error(errorMsg),
                            errorDialogMessage = errorMsg,
                        )
                    }
                },
            )
        }
    }

    fun onOpacityChanged(opacity: Float) {
        _uiState.update { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
    }

    fun onBlurChanged(blurRadius: Float) {
        _uiState.update { it.copy(blurRadius = blurRadius.coerceIn(0f, 25f)) }
    }

    fun dismissErrorDialog() {
        _uiState.update { it.copy(errorDialogMessage = null) }
    }
}
