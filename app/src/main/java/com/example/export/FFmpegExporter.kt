package com.example.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.example.model.ExportResolution
import com.example.model.VideoCropSpec
import com.example.model.WatermarkItem
import com.example.model.WatermarkPosition
import com.example.model.WatermarkType
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class ExportConfig(
    val resolution: ExportResolution,
    val layer1VideoPath: String?,
    val layer1IsImage: Boolean = false,
    val layer1Opacity: Float,
    val layer1BlurRadius: Float,
    val layer2VideoPath: String?,
    val layer2SizePercent: Float,
    val layer2Crop: VideoCropSpec = VideoCropSpec(),
    val layer3Watermark: WatermarkItem?,
    val layer3Position: WatermarkPosition,
    val layer3SizePercent: Float,
)

data class ExportedMediaResult(
    val galleryUri: String,
    val displayName: String,
)

/**
 * Hardware-accelerated 3-Layer 9:16 Video Compositor & MP4 Exporter using Android MediaCodec,
 * EGL14/OpenGL ES 2.0 surface rendering, and MediaMuxer.
 *
 * Output specs:
 * - HD: 720x1280 @ 30fps, 8 Mbps H.264
 * - FHD: 1080x1920 @ 30fps, 16 Mbps H.264
 * - Audio track muxed directly from Layer 2 (main content video)
 * - Saved directly to Android Gallery via MediaStore (Movies/AutoEditTool)
 */
class FFmpegExporter(private val context: Context) {

    companion object {
        private const val TARGET_FPS = 30
        private const val I_FRAME_INTERVAL_SEC = 1
        private const val CODEC_TIMEOUT_US = 10_000L
        private const val MAX_EXPORT_DURATION_MS = 300_000L
    }

    suspend fun exportCompositeVideo(
        config: ExportConfig,
        onProgress: (Float, String) -> Unit,
    ): Result<ExportedMediaResult> = withContext(Dispatchers.Default) {
        val tempOutputFile = File(
            context.cacheDir,
            "export_${config.resolution.fileTag}_${System.currentTimeMillis()}.mp4",
        )

        var layer1Retriever: MediaMetadataRetriever? = null
        var layer1StaticImage: Bitmap? = null
        var layer2Retriever: MediaMetadataRetriever? = null
        var layer3VideoRetriever: MediaMetadataRetriever? = null
        var staticWatermarkBitmap: Bitmap? = null
        var compositeBitmap: Bitmap? = null
        var encoder: MediaCodec? = null
        var eglRenderer: EglSurfaceTextureRenderer? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val outWidth = config.resolution.width
            val outHeight = config.resolution.height

            // 1. Open MediaMetadataRetrievers (or decode static Pinterest image) for loaded layers
            val l1Path = config.layer1VideoPath?.takeIf { File(it).exists() }
            val l2Path = config.layer2VideoPath?.takeIf { File(it).exists() }
                ?: throw IllegalStateException("Video Layer 2 wajib di-fetch karena durasi output mengikuti Layer 2.")

            var l1DurationUs = 0L
            if (l1Path != null) {
                if (config.layer1IsImage) {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val rawPhoto = BitmapFactory.decodeFile(l1Path, opts)
                        ?: throw IllegalStateException("Gagal memuat foto Layer 1.")
                    layer1StaticImage = if (config.layer1BlurRadius >= 1f) {
                        applyFastBlur(rawPhoto, config.layer1BlurRadius).also {
                            if (it !== rawPhoto) rawPhoto.recycle()
                        }
                    } else {
                        rawPhoto
                    }
                } else {
                    layer1Retriever = MediaMetadataRetriever().apply { setDataSource(l1Path) }
                    val durMs = layer1Retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 5_000L
                    l1DurationUs = max(durMs, 500L) * 1_000L
                }
            }

            layer2Retriever = MediaMetadataRetriever().apply { setDataSource(l2Path) }
            val l2DurMs = layer2Retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (l2DurMs <= 0L) {
                throw IllegalStateException("Durasi video Layer 2 tidak valid.")
            }
            val l2DurationUs = l2DurMs * 1_000L

            var l3DurationUs = 0L
            val watermark = config.layer3Watermark
            if (watermark != null && File(watermark.filePath).exists()) {
                when (watermark.type) {
                    WatermarkType.IMAGE_PNG -> {
                        val opts = BitmapFactory.Options().apply {
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                        staticWatermarkBitmap = BitmapFactory.decodeFile(watermark.filePath, opts)
                    }
                    WatermarkType.VIDEO -> {
                        layer3VideoRetriever = MediaMetadataRetriever().apply {
                            setDataSource(watermark.filePath)
                        }
                        val durMs = layer3VideoRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 3_000L
                        l3DurationUs = max(durMs, 500L) * 1_000L
                    }
                }
            }

            // Total duration STRICTLY follows Layer 2 video duration
            val totalDurationUs = min(l2DurationUs, MAX_EXPORT_DURATION_MS * 1_000L)
            val totalFrames = max(1, ((totalDurationUs / 1_000_000.0) * TARGET_FPS).roundToInt())
            val frameIntervalUs = 1_000_000L / TARGET_FPS

            // 2. Probe Layer 2 audio track (audio MUST come from Layer 2)
            val layer2AudioTrackInfo = l2Path?.let { probeCompatibleAudioTrack(it) }

            // 3. Configure H.264 MediaCodec video encoder (30fps, high bitrate)
            val videoFormat = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                outWidth,
                outHeight,
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, config.resolution.bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, TARGET_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL_SEC)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface: Surface = encoder.createInputSurface()
            encoder.start()

            eglRenderer = EglSurfaceTextureRenderer(inputSurface, outWidth, outHeight)
            val activeMuxer = MediaMuxer(
                tempOutputFile.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
            )
            muxer = activeMuxer

            var videoTrackIndex = -1
            var audioTrackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            compositeBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(compositeBitmap)
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val layer1Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (config.layer1Opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            }

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    when {
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) {
                                throw IllegalStateException("Output format changed twice")
                            }
                            videoTrackIndex = activeMuxer.addTrack(encoder.outputFormat)
                            if (layer2AudioTrackInfo != null) {
                                audioTrackIndex = activeMuxer.addTrack(layer2AudioTrackInfo.format)
                            }
                            activeMuxer.start()
                            muxerStarted = true
                        }
                        outputIndex >= 0 -> {
                            val encodedData = encoder.getOutputBuffer(outputIndex)
                                ?: throw IllegalStateException("Encoder output buffer was null")
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                activeMuxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outputIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            // 4. Composite & encode frame-by-frame at exact 30fps
            for (frameIdx in 0 until totalFrames) {
                ensureActive()
                val ptsUs = frameIdx * frameIntervalUs
                val ptsNs = ptsUs * 1_000L

                canvas.drawColor(Color.BLACK)

                // LAYER 1: Fullscreen 9:16 Center Crop + Blur + Opacity (Video or Pinterest Photo)
                if (config.layer1Opacity > 0.01f) {
                    if (layer1StaticImage != null) {
                        drawCenterCropped(canvas, layer1StaticImage, outWidth, outHeight, layer1Paint)
                    } else if (layer1Retriever != null) {
                        val l1TimeUs = if (l1DurationUs > 0L) ptsUs % l1DurationUs else 0L
                        val l1Raw = extractFrameScaled(layer1Retriever, l1TimeUs, outWidth, outHeight)
                        if (l1Raw != null) {
                            val processed = if (config.layer1BlurRadius >= 1f) {
                                applyFastBlur(l1Raw, config.layer1BlurRadius).also {
                                    if (it !== l1Raw) l1Raw.recycle()
                                }
                            } else {
                                l1Raw
                            }
                            drawCenterCropped(canvas, processed, outWidth, outHeight, layer1Paint)
                            processed.recycle()
                        }
                    }
                }

                // LAYER 2: Centered Main Video (70% - 90%), FIXED center + Anti-Watermark Edge Crop
                if (layer2Retriever != null) {
                    val crop = config.layer2Crop
                    val reqW = ((outWidth * config.layer2SizePercent.coerceIn(0.70f, 0.90f)) / crop.visibleWidthFraction).roundToInt()
                    val reqH = ((outHeight * config.layer2SizePercent.coerceIn(0.70f, 0.90f)) / crop.visibleHeightFraction).roundToInt()
                    val l2Frame = extractFrameScaled(layer2Retriever, ptsUs, reqW, reqH)
                    if (l2Frame != null) {
                        drawCenteredFitCropped(
                            canvas = canvas,
                            src = l2Frame,
                            canvasW = outWidth,
                            canvasH = outHeight,
                            sizePercent = config.layer2SizePercent,
                            crop = crop,
                            paint = bitmapPaint,
                        )
                        l2Frame.recycle()
                    }
                }

                // LAYER 3: Watermark (PNG or Video) at chosen corner & 25% - 60% size
                val wmSize = config.layer3SizePercent.coerceIn(0.25f, 0.60f)
                val wmFrame: Bitmap? = when {
                    staticWatermarkBitmap != null -> staticWatermarkBitmap
                    layer3VideoRetriever != null -> {
                        val l3TimeUs = if (l3DurationUs > 0L) ptsUs % l3DurationUs else 0L
                        val targetWmW = (outWidth * wmSize).roundToInt()
                        extractFrameScaled(layer3VideoRetriever, l3TimeUs, targetWmW, targetWmW)
                    }
                    else -> null
                }

                if (wmFrame != null) {
                    drawWatermarkAtCorner(
                        canvas = canvas,
                        watermark = wmFrame,
                        canvasW = outWidth,
                        canvasH = outHeight,
                        sizePercent = wmSize,
                        position = config.layer3Position,
                        paint = bitmapPaint,
                    )
                    if (wmFrame !== staticWatermarkBitmap) {
                        wmFrame.recycle()
                    }
                }

                // Upload composited frame to GLES surface & swap with exact 30fps PTS
                eglRenderer.drawBitmapFrame(compositeBitmap, ptsNs)
                drainEncoder(endOfStream = false)

                val videoPhaseProgress = 0.05f + ((frameIdx + 1).toFloat() / totalFrames.toFloat()) * 0.80f
                val pct = (videoPhaseProgress * 100f).roundToInt()
                onProgress(
                    videoPhaseProgress,
                    "Merender ${config.resolution.label} · Frame ${frameIdx + 1}/$totalFrames ($pct%)",
                )
            }

            // Signal end of video stream and flush encoder
            drainEncoder(endOfStream = true)

            // 5. Mux Layer 2 Audio directly into MP4
            if (muxerStarted && audioTrackIndex >= 0 && l2Path != null && layer2AudioTrackInfo != null) {
                onProgress(0.88f, "Menggabungkan audio Layer 2...")
                copyAudioTrackToMuxer(
                    sourcePath = l2Path,
                    sourceAudioTrackIndex = layer2AudioTrackInfo.trackIndex,
                    muxer = muxer,
                    muxerAudioTrackIndex = audioTrackIndex,
                    maxDurationUs = totalDurationUs,
                )
            }

            // Finalize MP4 container
            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null
            muxerStarted = false

            onProgress(0.94f, "Menyimpan MP4 ke Galeri...")
            ensureActive()

            // 6. Save finished MP4 to Android Gallery via MediaStore
            val saved = saveMp4ToGallery(tempOutputFile, config.resolution)
            onProgress(1.0f, "Selesai! Tersimpan di Galeri.")

            Result.success(saved)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { layer1Retriever?.release() }
            runCatching { layer1StaticImage?.recycle() }
            runCatching { layer2Retriever?.release() }
            runCatching { layer3VideoRetriever?.release() }
            runCatching { staticWatermarkBitmap?.recycle() }
            runCatching { compositeBitmap?.recycle() }
            runCatching { eglRenderer?.release() }
            runCatching {
                encoder?.stop()
                encoder?.release()
            }
            runCatching {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            }
            runCatching { tempOutputFile.delete() }
        }
    }

    private fun extractFrameScaled(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        targetW: Int,
        targetH: Int,
    ): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST,
                    max(targetW, 64),
                    max(targetH, 64),
                ) ?: retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    max(targetW, 64),
                    max(targetH, 64),
                )
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        }.getOrNull()
    }

    private fun drawCenterCropped(
        canvas: Canvas,
        src: Bitmap,
        dstW: Int,
        dstH: Int,
        paint: Paint,
    ) {
        val scale = max(dstW.toFloat() / src.width.toFloat(), dstH.toFloat() / src.height.toFloat())
        val dx = (dstW - src.width * scale) / 2f
        val dy = (dstH - src.height * scale) / 2f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(src, matrix, paint)
    }

    private fun drawCenteredFitCropped(
        canvas: Canvas,
        src: Bitmap,
        canvasW: Int,
        canvasH: Int,
        sizePercent: Float,
        crop: VideoCropSpec,
        paint: Paint,
    ) {
        val srcLeft = (src.width * crop.left).roundToInt().coerceIn(0, max(0, src.width - 2))
        val srcTop = (src.height * crop.top).roundToInt().coerceIn(0, max(0, src.height - 2))
        val srcRight = (src.width * (1f - crop.right)).roundToInt().coerceIn(srcLeft + 2, src.width)
        val srcBottom = (src.height * (1f - crop.bottom)).roundToInt().coerceIn(srcTop + 2, src.height)
        val srcRect = Rect(srcLeft, srcTop, srcRight, srcBottom)

        val croppedW = max(1, srcRight - srcLeft).toFloat()
        val croppedH = max(1, srcBottom - srcTop).toFloat()

        val maxW = canvasW * sizePercent
        val maxH = canvasH * sizePercent
        val scale = min(maxW / croppedW, maxH / croppedH)
        val drawW = croppedW * scale
        val drawH = croppedH * scale
        val left = (canvasW - drawW) / 2f
        val top = (canvasH - drawH) / 2f
        val dstRect = RectF(left, top, left + drawW, top + drawH)
        canvas.drawBitmap(src, srcRect, dstRect, paint)
    }

    /**
     * Draws Layer 3 watermark horizontally centered at exact 20% from top (TOP_CENTER)
     * or 20% from bottom (BOTTOM_CENTER), matching PreviewCanvas BiasAlignment(0f, ±0.60f) 1:1.
     */
    private fun drawWatermarkAtCorner(
        canvas: Canvas,
        watermark: Bitmap,
        canvasW: Int,
        canvasH: Int,
        sizePercent: Float,
        position: WatermarkPosition,
        paint: Paint,
    ) {
        val targetW = canvasW * sizePercent
        val aspect = watermark.height.toFloat() / max(1, watermark.width).toFloat()
        var drawW = targetW
        var drawH = drawW * aspect
        val maxH = canvasH * 0.35f
        if (drawH > maxH) {
            drawH = maxH
            drawW = drawH / max(0.01f, aspect)
        }

        val left = (canvasW - drawW) / 2f
        val top = when (position) {
            WatermarkPosition.TOP_CENTER -> (canvasH - drawH) * 0.20f
            WatermarkPosition.BOTTOM_CENTER -> (canvasH - drawH) * 0.80f
        }

        val dstRect = RectF(left, top, left + drawW, top + drawH)
        canvas.drawBitmap(watermark, null, dstRect, paint)
    }

    /**
     * Fast downscaled multi-pass box blur approximating Gaussian blur for Layer 1 background.
     */
    private fun applyFastBlur(source: Bitmap, radius: Float): Bitmap {
        val scaleFactor = 0.2f
        val smallW = max(16, (source.width * scaleFactor).roundToInt())
        val smallH = max(16, (source.height * scaleFactor).roundToInt())
        val scaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val working = scaled.copy(Bitmap.Config.ARGB_8888, true)
        if (scaled !== source) scaled.recycle()

        val r = max(1, (radius * 0.45f).roundToInt().coerceAtMost(14))
        val pixels = IntArray(smallW * smallH)
        val temp = IntArray(smallW * smallH)
        working.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)

        // 2 passes of separable horizontal + vertical box blur -> smooth Gaussian look
        repeat(2) {
            boxBlurHorizontal(pixels, temp, smallW, smallH, r)
            boxBlurVertical(temp, pixels, smallW, smallH, r)
        }

        working.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        return working
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val c = src[rowOffset + i.coerceIn(0, w - 1)]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until w) {
                dst[rowOffset + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val removeIdx = (x - radius).coerceIn(0, w - 1)
                val addIdx = (x + radius + 1).coerceIn(0, w - 1)
                val cOut = src[rowOffset + removeIdx]
                val cIn = src[rowOffset + addIdx]
                rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                bSum += (cIn and 0xFF) - (cOut and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val c = src[i.coerceIn(0, h - 1) * w + x]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val removeY = (y - radius).coerceIn(0, h - 1)
                val addY = (y + radius + 1).coerceIn(0, h - 1)
                val cOut = src[removeY * w + x]
                val cIn = src[addY * w + x]
                rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                bSum += (cIn and 0xFF) - (cOut and 0xFF)
            }
        }
    }

    private data class AudioTrackInfo(val trackIndex: Int, val format: MediaFormat)

    private fun probeCompatibleAudioTrack(path: String): AudioTrackInfo? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime == "audio/mp4a-latm") {
                    return AudioTrackInfo(i, fmt)
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun copyAudioTrackToMuxer(
        sourcePath: String,
        sourceAudioTrackIndex: Int,
        muxer: MediaMuxer,
        muxerAudioTrackIndex: Int,
        maxDurationUs: Long,
    ) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(sourcePath)
            extractor.selectTrack(sourceAudioTrackIndex)
            val buffer = ByteBuffer.allocateDirect(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > maxDurationUs) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = max(0L, sampleTimeUs)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(muxerAudioTrackIndex, buffer, info)
                extractor.advance()
            }
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun saveMp4ToGallery(sourceFile: File, resolution: ExportResolution): ExportedMediaResult {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "AutoEdit_${resolution.fileTag}_$stamp.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AutoEditTool")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Gagal membuat entri video di Galeri.")

            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Gagal membuka stream Galeri.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, publishValues, null, null)
                return ExportedMediaResult(
                    galleryUri = itemUri.toString(),
                    displayName = displayName,
                )
            } catch (e: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw e
            }
        } else {
            val moviesDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                "AutoEditTool",
            ).apply { mkdirs() }
            val dest = File(moviesDir, displayName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf("video/mp4"), null)
            return ExportedMediaResult(
                galleryUri = dest.toURI().toString(),
                displayName = displayName,
            )
        }
    }
}

/**
 * Minimal EGL14 + OpenGL ES 2.0 helper that uploads composited ARGB Bitmaps to a 2D texture
 * and renders a fullscreen quad to MediaCodec's input Surface with exact presentation timestamps.
 */
private class EglSurfaceTextureRenderer(
    private val surface: Surface,
    private val width: Int,
    private val height: Int,
) {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var programId: Int = 0
    private var textureId: Int = 0

    private val vertexBuffer: FloatBuffer
    private val texCoordBuffer: FloatBuffer

    init {
        val vertices = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f,
        )
        // Flip V coordinate so Android Bitmap top-left aligns with GLES top-left
        val texCoords = floatArrayOf(
            0f, 1f,
            1f, 1f,
            0f, 0f,
            1f, 0f,
        )
        vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(vertices)
                position(0)
            }
        texCoordBuffer = ByteBuffer.allocateDirect(texCoords.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(texCoords)
                position(0)
            }

        initEgl()
        initGlProgram()
    }

    private fun initEgl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            throw IllegalStateException("Gagal menginisialisasi EGL14")
        }

        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)) {
            throw IllegalStateException("Gagal memilih EGLConfig untuk encoder video")
        }

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(
            eglDisplay,
            configs[0],
            EGL14.EGL_NO_CONTEXT,
            contextAttribs,
            0,
        )
        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, surfaceAttribs, 0)

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            throw IllegalStateException("Gagal mengaktifkan konteks EGL14")
        }
    }

    private fun initGlProgram() {
        val vertexShaderCode = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord;
            }
        """.trimIndent()

        val fragmentShaderCode = """
            precision mediump float;
            varying vec2 vTexCoord;
            uniform sampler2D uTexture;
            void main() {
                gl_FragColor = texture2D(uTexture, vTexCoord);
            }
        """.trimIndent()

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexShaderCode)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentShaderCode)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vs)
        GLES20.glAttachShader(programId, fs)
        GLES20.glLinkProgram(programId)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        return shader
    }

    fun drawBitmapFrame(bitmap: Bitmap, presentationTimeNs: Long) {
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(programId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)

        val posLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        val texLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
        val samplerLoc = GLES20.glGetUniformLocation(programId, "uTexture")

        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
        GLES20.glEnableVertexAttribArray(texLoc)
        GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)
        GLES20.glUniform1i(samplerLoc, 0)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(texLoc)

        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    fun release() {
        if (textureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            textureId = 0
        }
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
        if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface !== EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext !== EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
        surface.release()
    }
}
