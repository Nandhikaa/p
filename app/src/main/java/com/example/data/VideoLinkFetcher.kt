package com.example.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.example.model.FetchedVideo
import com.example.model.VideoPlatform
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class VideoFetchException(message: String, cause: Throwable? = null) : Exception(message, cause)

private const val MOBILE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

private const val MAX_DOWNLOAD_BYTES = 150L * 1024L * 1024L

private val sharedHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
}

/**
 * Standalone function to fetch and cache a video from Pinterest, TikTok, or Instagram links
 * (or direct MP4 CDN links). Always returns a Result and never throws unhandled exceptions.
 */
suspend fun fetchVideoFromLink(
    url: String,
    context: Context,
    allowedPlatforms: Set<VideoPlatform>,
    filePrefix: String = "video",
    onProgress: (Float, String) -> Unit = { _, _ -> },
): Result<FetchedVideo> = withContext(Dispatchers.IO) {
    runCatching {
        val cleanedUrl = extractFirstHttpUrl(url)
            ?: throw VideoFetchException("URL tidak valid. Pastikan link diawali dengan https://")

        val platform = detectPlatform(cleanedUrl)
            ?: throw VideoFetchException(
                "Platform link tidak didukung. Gunakan link dari ${
                    allowedPlatforms.filter { it != VideoPlatform.DIRECT_VIDEO }
                        .joinToString(" / ") { it.displayName }
                }."
            )

        if (platform !in allowedPlatforms) {
            val allowedNames = allowedPlatforms
                .filter { it != VideoPlatform.DIRECT_VIDEO }
                .joinToString(" / ") { it.displayName }
            throw VideoFetchException(
                "Link ${platform.displayName} tidak diizinkan di layer ini. Gunakan link $allowedNames."
            )
        }

        onProgress(0.12f, "Menganalisis link ${platform.displayName}...")
        ensureActive()

        // Pinterest STRICTLY fetches photos only (never video)
        if (platform == VideoPlatform.PINTEREST) {
            val imageUrl = resolvePinterestPhotoUrl(cleanedUrl)
                ?: throw VideoFetchException(
                    "Foto tidak ditemukan dari link Pinterest. Pastikan link pin valid dan publik."
                )

            onProgress(0.40f, "Mengunduh foto Pinterest...")
            ensureActive()

            val outputDir = File(context.cacheDir, "fetched_videos").apply { mkdirs() }
            val hash = sha256Short("${filePrefix}_pin_${cleanedUrl}_${System.currentTimeMillis()}")
            val targetFile = File(outputDir, "${filePrefix}_pin_$hash.jpg")

            downloadBinaryToFile(
                streamUrl = imageUrl,
                referer = "https://www.pinterest.com/",
                targetFile = targetFile,
                onProgress = { dlProgress ->
                    onProgress(0.40f + dlProgress * 0.50f, "Mengunduh foto ${(dlProgress * 100).toInt()}%...")
                },
            )

            onProgress(0.94f, "Memvalidasi foto Pinterest...")
            ensureActive()

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(targetFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                targetFile.delete()
                throw VideoFetchException("File yang diambil dari Pinterest bukan foto yang valid.")
            }

            onProgress(1f, "Selesai")
            return@runCatching FetchedVideo(
                sourceUrl = cleanedUrl,
                localFilePath = targetFile.absolutePath,
                platform = VideoPlatform.PINTEREST,
                durationMs = 0L, // Duration always follows Layer 2
                width = bounds.outWidth,
                height = bounds.outHeight,
                isImage = true,
            )
        }

        val resolvedMedia = when (platform) {
            VideoPlatform.DIRECT_VIDEO -> ResolvedVideoStream(cleanedUrl, null)
            VideoPlatform.TIKTOK -> resolveTikTokVideoUrl(cleanedUrl)
            VideoPlatform.INSTAGRAM -> resolveInstagramVideoUrl(cleanedUrl)
            VideoPlatform.PINTEREST -> null
        } ?: throw VideoFetchException(
            "Video tidak ditemukan dari link ${platform.displayName}. Pastikan postingan bersifat publik dan berisi video."
        )

        onProgress(0.35f, "Mengunduh video ${platform.displayName}...")
        ensureActive()

        val outputDir = File(context.cacheDir, "fetched_videos").apply { mkdirs() }
        val hash = sha256Short("${filePrefix}_${cleanedUrl}_${System.currentTimeMillis()}")
        val targetFile = File(outputDir, "${filePrefix}_$hash.mp4")

        downloadVideoToFile(
            streamUrl = resolvedMedia.videoUrl,
            referer = resolvedMedia.referer,
            targetFile = targetFile,
            onProgress = { dlProgress ->
                onProgress(0.35f + dlProgress * 0.58f, "Mengunduh video ${(dlProgress * 100).toInt()}%...")
            },
        )

        onProgress(0.95f, "Memvalidasi file video...")
        ensureActive()

        val metadata = inspectVideoMetadata(targetFile)
        if (metadata == null || metadata.durationMs <= 0L || metadata.width <= 0 || metadata.height <= 0) {
            targetFile.delete()
            throw VideoFetchException("File yang diunduh bukan video MP4 yang valid atau rusak.")
        }

        onProgress(1f, "Selesai")
        FetchedVideo(
            sourceUrl = cleanedUrl,
            localFilePath = targetFile.absolutePath,
            platform = platform,
            durationMs = metadata.durationMs,
            width = metadata.width,
            height = metadata.height,
        )
    }.recoverCatching { throwable ->
        if (throwable is VideoFetchException) {
            throw throwable
        }
        val detail = throwable.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Periksa koneksi internet atau coba link lain."
        throw VideoFetchException("Gagal memproses link: $detail", throwable)
    }
}

/**
 * Generates a Layer 1 background photo directly from Pinterest search results for the given
 * keyword (default: "foto estetik"). Avoids recently picked URLs so repeated taps cycle images.
 */
suspend fun fetchPinterestImageByKeyword(
    keyword: String = "foto estetik",
    context: Context,
    recentlyUsedUrls: Set<String> = emptySet(),
    onProgress: (Float, String) -> Unit = { _, _ -> },
): Result<FetchedVideo> = withContext(Dispatchers.IO) {
    runCatching {
        val cleanKeyword = keyword.trim().ifEmpty { "foto estetik" }
        onProgress(0.12f, "Mencari \"$cleanKeyword\" di Pinterest...")
        ensureActive()

        val imageCandidates = searchPinterestImageUrls(cleanKeyword)
        if (imageCandidates.isEmpty()) {
            throw VideoFetchException(
                "Tidak menemukan foto Pinterest untuk kata kunci \"$cleanKeyword\". Periksa koneksi internet lalu coba lagi."
            )
        }

        val freshCandidates = imageCandidates.filterNot { it in recentlyUsedUrls }
        val pool = if (freshCandidates.isNotEmpty()) freshCandidates else imageCandidates
        val chosenUrl = pool.random()

        onProgress(0.45f, "Mengunduh foto estetik Pinterest...")
        ensureActive()

        val outputDir = File(context.cacheDir, "fetched_videos").apply { mkdirs() }
        val hash = sha256Short("pinterest_img_${chosenUrl}_${System.currentTimeMillis()}")
        val targetFile = File(outputDir, "layer1_pin_$hash.jpg")

        downloadBinaryToFile(
            streamUrl = chosenUrl,
            referer = "https://www.pinterest.com/",
            targetFile = targetFile,
            onProgress = { dlProgress ->
                onProgress(0.45f + dlProgress * 0.45f, "Mengunduh foto ${(dlProgress * 100).toInt()}%...")
            },
        )

        onProgress(0.94f, "Memvalidasi gambar...")
        ensureActive()

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(targetFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            targetFile.delete()
            throw VideoFetchException("File gambar dari Pinterest tidak valid.")
        }

        onProgress(1f, "Selesai")
        FetchedVideo(
            sourceUrl = chosenUrl,
            localFilePath = targetFile.absolutePath,
            platform = VideoPlatform.PINTEREST,
            durationMs = 0L, // Duration strictly follows Layer 2
            width = bounds.outWidth,
            height = bounds.outHeight,
            isImage = true,
        )
    }.recoverCatching { throwable ->
        if (throwable is VideoFetchException) {
            throw throwable
        }
        val detail = throwable.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Periksa koneksi internet Anda."
        throw VideoFetchException("Gagal generate foto dari Pinterest: $detail", throwable)
    }
}

internal fun extractPinterestImageUrlsFromPayload(payload: String): List<String> {
    if (payload.isBlank()) return emptyList()
    val normalized = payload
        .replace("\\u002F", "/")
        .replace("\\u002f", "/")
        .replace("\\/", "/")
    val highResRegex = Regex(
        """https?://i\.pinimg\.com/(?:originals|736x|564x|474x)/[^"'\s<>\\]+?\.(?:jpg|jpeg|png|webp)""",
        RegexOption.IGNORE_CASE,
    )
    return highResRegex.findAll(normalized)
        .map { it.value.trim() }
        .map { url ->
            // Upgrade 474x thumbnails to crisp 736x portrait resolution
            url.replace("/474x/", "/736x/")
        }
        .filter { url ->
            !url.contains("75x75", ignoreCase = true) &&
                !url.contains("30x30", ignoreCase = true) &&
                !url.contains("avatar", ignoreCase = true)
        }
        .distinct()
        .toList()
}

private fun searchPinterestImageUrls(keyword: String): List<String> {
    val encoded = URLEncoder.encode(keyword, "UTF-8")
    val collected = linkedSetOf<String>()

    // Strategy 1: Pinterest BaseSearchResource JSON API
    runCatching {
        val dataJson = """{"options":{"query":"$keyword","scope":"pins","page_size":25},"context":{}}"""
        val apiUrl = "https://www.pinterest.com/resource/BaseSearchResource/get/" +
            "?source_url=${URLEncoder.encode("/search/pins/?q=$encoded", "UTF-8")}" +
            "&data=${URLEncoder.encode(dataJson, "UTF-8")}"

        val req = Request.Builder()
            .url(apiUrl)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("X-Pinterest-AppState", "active")
            .header("Referer", "https://www.pinterest.com/search/pins/?q=$encoded")
            .build()

        sharedHttpClient.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                collected.addAll(extractPinterestImageUrlsFromPayload(body))
            }
        }
    }

    if (collected.size >= 5) return collected.toList()

    // Strategy 2: Pinterest Indonesia & Global Search HTML pages
    val searchPages = listOf(
        "https://id.pinterest.com/search/pins/?q=$encoded&rs=typed",
        "https://www.pinterest.com/search/pins/?q=$encoded&rs=typed",
    )
    for (pageUrl in searchPages) {
        val html = fetchPageHtml(pageUrl, DESKTOP_USER_AGENT)?.second
            ?: fetchPageHtml(pageUrl, MOBILE_USER_AGENT)?.second
            ?: continue
        collected.addAll(extractPinterestImageUrlsFromPayload(html))
        if (collected.size >= 8) break
    }

    return collected.toList()
}

private fun downloadBinaryToFile(
    streamUrl: String,
    referer: String?,
    targetFile: File,
    onProgress: (Float) -> Unit,
) {
    val reqBuilder = Request.Builder()
        .url(streamUrl)
        .header("User-Agent", DESKTOP_USER_AGENT)
        .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
    if (!referer.isNullOrBlank()) {
        reqBuilder.header("Referer", referer)
    }

    sharedHttpClient.newCall(reqBuilder.build()).execute().use { response ->
        if (!response.isSuccessful) {
            throw VideoFetchException("Gagal mengunduh gambar Pinterest (HTTP ${response.code}).")
        }
        val body = response.body ?: throw VideoFetchException("Respons gambar kosong.")
        val totalBytes = body.contentLength()
        body.byteStream().use { input ->
            FileOutputStream(targetFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    downloaded += bytesRead
                    if (totalBytes > 0L) {
                        onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                    }
                }
                output.flush()
            }
        }
    }
}

private data class ResolvedVideoStream(
    val videoUrl: String,
    val referer: String?,
)

private data class VideoMeta(
    val durationMs: Long,
    val width: Int,
    val height: Int,
)

internal fun extractFirstHttpUrl(rawInput: String): String? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    val matched = urlRegex.find(trimmed)?.value?.trimEnd('.', ',', ';', ')', ']', '}')
    if (matched != null) return matched
    // Allow user pasting without scheme (e.g., www.tiktok.com/...)
    if (!trimmed.contains(" ") && trimmed.contains(".")) {
        val withScheme = "https://$trimmed"
        return runCatching {
            val uri = URI(withScheme)
            if (!uri.host.isNullOrBlank()) withScheme else null
        }.getOrNull()
    }
    return null
}

internal fun detectPlatform(url: String): VideoPlatform? {
    val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
    val lowerUrl = url.lowercase()
    return when {
        host.contains("tiktok.com") || host.contains("tiktokcdn") -> VideoPlatform.TIKTOK
        host.contains("instagram.com") || host.contains("instagr.am") || host.contains("ddinstagram.com") || host.contains("cdninstagram.com") -> VideoPlatform.INSTAGRAM
        host.contains("pinterest.") || host == "pin.it" || host.endsWith(".pin.it") || host.contains("pinimg.com") -> VideoPlatform.PINTEREST
        lowerUrl.contains(".mp4") || lowerUrl.contains(".mov") || lowerUrl.contains(".webm") -> VideoPlatform.DIRECT_VIDEO
        else -> null
    }
}

private fun resolveTikTokVideoUrl(url: String): ResolvedVideoStream? {
    // Strategy 1: Direct video stream check
    if (isDirectVideoUrl(url)) {
        return ResolvedVideoStream(url, "https://www.tiktok.com/")
    }

    // Strategy 2: TikWM public JSON metadata API (returns clean HD MP4 without watermark)
    runCatching {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val apiRequest = Request.Builder()
            .url("https://www.tikwm.com/api/?url=$encoded&hd=1")
            .header("User-Agent", MOBILE_USER_AGENT)
            .header("Accept", "application/json")
            .build()

        sharedHttpClient.newCall(apiRequest).execute().use { response ->
            if (response.isSuccessful) {
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                if (json.optInt("code", -1) == 0) {
                    val data = json.optJSONObject("data")
                    val candidate = listOfNotNull(
                        data?.optString("hdplay")?.takeIf { it.startsWith("http") },
                        data?.optString("play")?.takeIf { it.startsWith("http") },
                        data?.optString("wmplay")?.takeIf { it.startsWith("http") },
                    ).firstOrNull()
                    if (candidate != null) {
                        return ResolvedVideoStream(candidate, "https://www.tiktok.com/")
                    }
                }
            }
        }
    }

    // Strategy 3: Parse TikTok HTML page & embedded rehydration JSON
    val htmlResult = fetchPageHtml(url, DESKTOP_USER_AGENT) ?: return null
    val html = htmlResult.second
    val patterns = listOf(
        Regex(""""playAddr"\s*:\s*"(https?:[^"]+)""""),
        Regex(""""downloadAddr"\s*:\s*"(https?:[^"]+)""""),
        Regex("""<meta[^>]+property=["']og:video["'][^>]+content=["'](https?:[^"']+)["']""", RegexOption.IGNORE_CASE),
    )
    for (pattern in patterns) {
        val match = pattern.find(html)?.groupValues?.getOrNull(1)
        if (!match.isNullOrBlank()) {
            val unescaped = unescapeJsonUrl(match)
            if (unescaped.startsWith("http")) {
                return ResolvedVideoStream(unescaped, htmlResult.first)
            }
        }
    }
    return null
}

private fun resolvePinterestPhotoUrl(url: String): String? {
    val lower = url.lowercase()
    if (lower.contains("i.pinimg.com") &&
        (lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") || lower.contains(".webp"))
    ) {
        return url.replace("/236x/", "/736x/").replace("/474x/", "/736x/")
    }

    val htmlResult = fetchPageHtml(url, DESKTOP_USER_AGENT)
        ?: fetchPageHtml(url, MOBILE_USER_AGENT)
        ?: return null
    val html = htmlResult.second

    // Prefer og:image / originals / 736x photo URLs from the Pin page (photo only, never video)
    val ogImagePatterns = listOf(
        Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["'](https?:[^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""<meta[^>]+name=["']twitter:image:src["'][^>]+content=["'](https?:[^"']+)["']""", RegexOption.IGNORE_CASE),
    )
    for (pattern in ogImagePatterns) {
        val candidate = pattern.find(html)?.groupValues?.getOrNull(1)?.let(::unescapeJsonUrl)
        if (!candidate.isNullOrBlank() && candidate.contains("pinimg.com", ignoreCase = true)) {
            return candidate.replace("/236x/", "/736x/").replace("/474x/", "/736x/")
        }
    }

    val extractedImages = extractPinterestImageUrlsFromPayload(html)
    return extractedImages.firstOrNull { it.contains("/originals/", ignoreCase = true) }
        ?: extractedImages.firstOrNull { it.contains("/736x/", ignoreCase = true) }
        ?: extractedImages.firstOrNull()
}

private fun resolveInstagramVideoUrl(url: String): ResolvedVideoStream? {
    if (isDirectVideoUrl(url)) {
        return ResolvedVideoStream(url, "https://www.instagram.com/")
    }

    val candidatePages = buildList {
        // Extract shortcode if present to try the public captioned embed endpoint first
        val shortcode = Regex("""instagram\.com/(?:reel|reels|p|tv)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
            .find(url)?.groupValues?.getOrNull(1)
        if (shortcode != null) {
            add("https://www.instagram.com/reel/$shortcode/embed/captioned/")
            add("https://www.instagram.com/p/$shortcode/embed/captioned/")
            add("https://www.ddinstagram.com/reel/$shortcode/")
        }
        add(url)
    }

    val videoPatterns = listOf(
        Regex(""""video_url"\s*:\s*"(https?:[^"]+)""""),
        Regex(""""playable_url_quality_hd"\s*:\s*"(https?:[^"]+)""""),
        Regex(""""playable_url"\s*:\s*"(https?:[^"]+)""""),
        Regex(""""contentUrl"\s*:\s*"(https?:[^"]+?\.mp4[^"]*)""""),
        Regex("""<meta[^>]+property=["']og:video:secure_url["'][^>]+content=["'](https?:[^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""<meta[^>]+property=["']og:video["'][^>]+content=["'](https?:[^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""<video[^>]+src=["'](https?:[^"']+)["']""", RegexOption.IGNORE_CASE),
    )

    for (pageUrl in candidatePages) {
        val htmlResult = fetchPageHtml(pageUrl, MOBILE_USER_AGENT) ?: continue
        val html = htmlResult.second
        for (pattern in videoPatterns) {
            val match = pattern.find(html)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank()) {
                val unescaped = unescapeJsonUrl(match)
                if (unescaped.startsWith("http") && !unescaped.contains("static.cdninstagram.com/rsrc")) {
                    return ResolvedVideoStream(unescaped, "https://www.instagram.com/")
                }
            }
        }
    }

    return null
}

private fun isDirectVideoUrl(url: String): Boolean {
    val lower = url.lowercase()
    if (lower.substringBefore("?").endsWith(".mp4") ||
        lower.substringBefore("?").endsWith(".mov") ||
        lower.substringBefore("?").endsWith(".webm")
    ) {
        return true
    }
    return runCatching {
        val headReq = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", MOBILE_USER_AGENT)
            .build()
        sharedHttpClient.newCall(headReq).execute().use { resp ->
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            resp.isSuccessful && contentType.startsWith("video/")
        }
    }.getOrDefault(false)
}

private fun fetchPageHtml(url: String, userAgent: String): Pair<String, String>? {
    return runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9,id;q=0.8")
            .build()
        sharedHttpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) null else (response.request.url.toString() to body)
        }
    }.getOrNull()
}

private fun downloadVideoToFile(
    streamUrl: String,
    referer: String?,
    targetFile: File,
    onProgress: (Float) -> Unit,
) {
    val reqBuilder = Request.Builder()
        .url(streamUrl)
        .header("User-Agent", MOBILE_USER_AGENT)
        .header("Accept", "*/*")
    if (!referer.isNullOrBlank()) {
        reqBuilder.header("Referer", referer)
    }

    sharedHttpClient.newCall(reqBuilder.build()).execute().use { response ->
        if (!response.isSuccessful) {
            throw VideoFetchException("Server menolak unduhan video (HTTP ${response.code}).")
        }
        val contentType = response.header("Content-Type").orEmpty().lowercase()
        if (contentType.contains("text/html")) {
            throw VideoFetchException("Link mengarah ke halaman web, bukan stream video langsung.")
        }

        val body = response.body ?: throw VideoFetchException("Respons video kosong.")
        val totalBytes = body.contentLength()
        if (totalBytes > MAX_DOWNLOAD_BYTES) {
            throw VideoFetchException("Ukuran video terlalu besar (maksimal 150 MB).")
        }

        body.byteStream().use { input ->
            FileOutputStream(targetFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    downloaded += bytesRead
                    if (downloaded > MAX_DOWNLOAD_BYTES) {
                        throw VideoFetchException("Ukuran video melebihi batas 150 MB.")
                    }
                    if (totalBytes > 0L) {
                        onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                    }
                }
                output.flush()
            }
        }
    }
}

private fun inspectVideoMetadata(file: File): VideoMeta? {
    if (!file.exists() || file.length() < 1024L) return null
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val (w, h) = if (rotation == 90 || rotation == 270) rawHeight to rawWidth else rawWidth to rawHeight
        VideoMeta(durationMs = duration, width = w, height = h)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun unescapeJsonUrl(raw: String): String {
    return raw
        .replace("\\u002F", "/")
        .replace("\\u002f", "/")
        .replace("\\u0026", "&")
        .replace("\\/", "/")
        .replace("&amp;", "&")
        .trim()
}

private fun sha256Short(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.take(8).joinToString("") { "%02x".format(it) }
}
