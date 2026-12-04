package com.example.ui.components

import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.example.R
import com.example.model.Layer1State
import com.example.model.Layer2State
import com.example.model.Layer3State
import com.example.model.VideoCropSpec
import com.example.model.WatermarkPosition
import com.example.model.WatermarkType
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.VividAmber
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun ReelsPreviewPanel(
    layer1State: Layer1State,
    layer2State: Layer2State,
    layer3State: Layer3State,
    isPlaying: Boolean,
    restartSignal: Int,
    onPreviewClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForcePause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // Dedicated ExoPlayers for each video layer so they composite cleanly in real time
    val layer1Player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f // Layer 1 is background only (muted)
        }
    }
    val layer2Player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 1f // Audio ALWAYS comes from Layer 2
        }
    }
    val layer3VideoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f // Watermark video is muted
        }
    }

    var layer1VideoSize by remember { mutableStateOf(VideoSize.UNKNOWN) }
    var layer2VideoSize by remember { mutableStateOf(VideoSize.UNKNOWN) }
    var layer3VideoSize by remember { mutableStateOf(VideoSize.UNKNOWN) }

    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }

    // Track natural video sizes for pixel-accurate center crop & aspect ratio fit
    DisposableEffect(layer1Player, layer2Player, layer3VideoPlayer) {
        val l1Listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                layer1VideoSize = videoSize
            }
        }
        val l2Listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                layer2VideoSize = videoSize
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                // Keep all layers strictly synced to Layer 2's loop duration
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    if (layer1Player.mediaItemCount > 0) layer1Player.seekTo(0L)
                    if (layer3VideoPlayer.mediaItemCount > 0) layer3VideoPlayer.seekTo(0L)
                }
            }
        }
        val l3Listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                layer3VideoSize = videoSize
            }
        }
        layer1Player.addListener(l1Listener)
        layer2Player.addListener(l2Listener)
        layer3VideoPlayer.addListener(l3Listener)

        onDispose {
            layer1Player.removeListener(l1Listener)
            layer2Player.removeListener(l2Listener)
            layer3VideoPlayer.removeListener(l3Listener)
            layer1Player.release()
            layer2Player.release()
            layer3VideoPlayer.release()
        }
    }

    // Pause players cleanly when app goes to background
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        onForcePause()
        layer1Player.playWhenReady = false
        layer2Player.playWhenReady = false
        layer3VideoPlayer.playWhenReady = false
    }

    // Load Layer 1 media into ExoPlayer only when it is a video (images render via Coil)
    val l1Media = layer1State.fetchedVideo
    val l1Path = l1Media?.localFilePath
    val l1IsImage = l1Media?.isImage == true
    LaunchedEffect(l1Path, l1IsImage) {
        if (l1Path != null && !l1IsImage && File(l1Path).exists()) {
            layer1Player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(l1Path))))
            layer1Player.prepare()
            layer1Player.playWhenReady = isPlaying
        } else {
            layer1Player.clearMediaItems()
        }
    }

    // Load Layer 2 media when fetched
    val l2Path = layer2State.fetchedVideo?.localFilePath
    LaunchedEffect(l2Path) {
        if (l2Path != null && File(l2Path).exists()) {
            layer2Player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(l2Path))))
            layer2Player.prepare()
            layer2Player.playWhenReady = isPlaying
        } else {
            layer2Player.clearMediaItems()
        }
    }

    // Load Layer 3 watermark video when active watermark is a video
    val activeWatermark = layer3State.activeWatermark
    val l3VideoPath = activeWatermark?.takeIf { it.type == WatermarkType.VIDEO }?.filePath
    LaunchedEffect(l3VideoPath) {
        if (l3VideoPath != null && File(l3VideoPath).exists()) {
            layer3VideoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(l3VideoPath))))
            layer3VideoPlayer.prepare()
            layer3VideoPlayer.playWhenReady = isPlaying
        } else {
            layer3VideoPlayer.clearMediaItems()
        }
    }

    // Sync play/pause across all 3 layers
    LaunchedEffect(isPlaying) {
        layer1Player.playWhenReady = isPlaying
        layer2Player.playWhenReady = isPlaying
        layer3VideoPlayer.playWhenReady = isPlaying
    }

    // Handle [PREVIEW] restart-from-zero signal
    LaunchedEffect(restartSignal) {
        if (restartSignal > 0) {
            if (l1Path != null && !l1IsImage) layer1Player.seekTo(0L)
            if (l2Path != null) layer2Player.seekTo(0L)
            if (l3VideoPath != null) layer3VideoPlayer.seekTo(0L)
            layer1Player.playWhenReady = !l1IsImage
            layer2Player.playWhenReady = true
            layer3VideoPlayer.playWhenReady = true
        }
    }

    // Timeline duration STRICTLY follows Layer 2
    LaunchedEffect(isPlaying, l2Path) {
        while (true) {
            if (l2Path != null) {
                val dur = layer2Player.duration.coerceAtLeast(0L)
                totalDurationMs = if (dur > 0L) dur else (layer2State.fetchedVideo?.durationMs ?: 0L)
                currentPositionMs = layer2Player.currentPosition.coerceAtLeast(0L)
            } else {
                totalDurationMs = 0L
                currentPositionMs = 0L
            }
            delay(150L)
        }
    }

    val hasAnyVideo = l1Path != null || l2Path != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(StudioSurfaceElevated.copy(alpha = 0.7f), StudioVoid),
                )
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Locked 9:16 Reels Composite Canvas
        Box(
            modifier = Modifier
                .heightIn(min = 210.dp, max = 330.dp)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            ElectricCoral.copy(alpha = 0.7f),
                            VividAmber.copy(alpha = 0.5f),
                            LuminousCyan.copy(alpha = 0.7f),
                        )
                    ),
                    shape = RoundedCornerShape(18.dp),
                )
                .clickable(onClick = onTogglePlayPause)
                .testTag("reels_preview_canvas"),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val canvasW = maxWidth
                val canvasH = maxHeight

                // LAYER 1: Fullscreen 9:16 Center-Crop + Opacity + Blur (Video or Pinterest Photo)
                if (l1Path != null) {
                    val blurDp = layer1State.blurRadius.dp
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(layer1State.opacity)
                            .then(if (layer1State.blurRadius >= 0.5f) Modifier.blur(blurDp) else Modifier),
                    ) {
                        if (l1IsImage) {
                            AsyncImage(
                                model = File(l1Path),
                                contentDescription = stringResource(R.string.cd_layer1_photo_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("preview_layer1_photo"),
                            )
                        } else {
                            CenterCropExoVideoView(
                                player = layer1Player,
                                videoSize = layer1VideoSize,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                // LAYER 2: Centered Main Video (70% - 90%), FIXED center + live Anti-Watermark Crop
                if (l2Path != null) {
                    val crop = layer2State.crop
                    val l2WidthRatio = layer2State.sizePercent.coerceIn(0.70f, 0.90f)
                    val baseAspect = computeAspectRatio(
                        videoSize = layer2VideoSize,
                        fallbackW = layer2State.fetchedVideo?.width ?: 9,
                        fallbackH = layer2State.fetchedVideo?.height ?: 16,
                    )
                    val croppedAspect = (baseAspect * (crop.visibleWidthFraction / crop.visibleHeightFraction))
                        .coerceIn(0.25f, 3.0f)

                    val maxL2W = canvasW * l2WidthRatio
                    val maxL2H = canvasH * l2WidthRatio
                    val (fitW, fitH) = fitDimensions(maxL2W.value, maxL2H.value, croppedAspect)

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(width = fitW.dp, height = fitH.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                    ) {
                        CroppedExoVideoView(
                            player = layer2Player,
                            crop = crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // LAYER 3: Watermark (PNG or Video) — horizontally centered at 20% top or 20% bottom
                if (activeWatermark != null) {
                    val wmAlignment = when (layer3State.position) {
                        WatermarkPosition.TOP_CENTER -> BiasAlignment(0f, -0.60f)
                        WatermarkPosition.BOTTOM_CENTER -> BiasAlignment(0f, 0.60f)
                    }
                    val wmWidth = canvasW * layer3State.sizePercent.coerceIn(0.25f, 0.60f)
                    val wmMaxHeight = canvasH * 0.35f

                    Box(
                        modifier = Modifier
                            .align(wmAlignment)
                            .width(wmWidth)
                            .heightIn(max = wmMaxHeight)
                            .testTag("preview_watermark_layer"),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (activeWatermark.type) {
                            WatermarkType.IMAGE_PNG -> {
                                AsyncImage(
                                    model = File(activeWatermark.filePath),
                                    contentDescription = stringResource(R.string.cd_watermark_preview),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            WatermarkType.VIDEO -> {
                                val wmAspect = computeAspectRatio(layer3VideoSize, 16, 9)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(wmAspect),
                                ) {
                                    FitExoVideoView(
                                        player = layer3VideoPlayer,
                                        transparent = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }

                // Empty State Overlay when no video fetched yet
                if (!hasAnyVideo) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(Color(0xFF1A2233), Color(0xFF0A0D12)),
                                )
                            )
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ElectricCoral.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ElectricCoral.copy(alpha = 0.45f)),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Movie,
                                    contentDescription = null,
                                    tint = ElectricCoral,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.preview_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.preview_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // Top-left 9:16 badge inside preview
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.reels_aspect_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }

                // Top-right Audio indicator when Layer 2 is active
                if (l2Path != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.58f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = stringResource(R.string.cd_audio_indicator),
                                tint = EmeraldReady,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "L2",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldReady,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Timeline progress bar + Preview / Play-Pause controls
        val progress = if (totalDurationMs > 0L) {
            (currentPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = ElectricCoral,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Live Timestamp
            Text(
                text = "${formatDuration(currentPositionMs)} / ${formatDuration(totalDurationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Play / Pause Icon Button (48dp touch target)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("play_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = if (isPlaying) ElectricCoral else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // [PREVIEW] Button — plays all 3 layers synced from start
                Button(
                    onClick = onPreviewClick,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCoral,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("preview_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Replay else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.preview_button),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterCropExoVideoView(
    player: ExoPlayer,
    videoSize: VideoSize,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = true
                player.setVideoTextureView(this)
            }
        },
        update = { textureView ->
            player.setVideoTextureView(textureView)
            applyCenterCropTransform(textureView, videoSize)
        },
    )
}

@Composable
private fun CroppedExoVideoView(
    player: ExoPlayer,
    crop: VideoCropSpec,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = true
                tag = crop
                player.setVideoTextureView(this)
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val currentCrop = (v.tag as? VideoCropSpec) ?: VideoCropSpec()
                    applyEdgeCropTransform(v as TextureView, currentCrop)
                }
            }
        },
        update = { textureView ->
            textureView.tag = crop
            player.setVideoTextureView(textureView)
            applyEdgeCropTransform(textureView, crop)
        },
    )
}

@Composable
private fun FitExoVideoView(
    player: ExoPlayer,
    transparent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = !transparent
                player.setVideoTextureView(this)
            }
        },
        update = { textureView ->
            textureView.isOpaque = !transparent
            player.setVideoTextureView(textureView)
        },
    )
}

private fun applyEdgeCropTransform(textureView: TextureView, crop: VideoCropSpec) {
    val tw = textureView.width.toFloat()
    val th = textureView.height.toFloat()
    if (tw <= 0f || th <= 0f) return

    val scaleX = 1f / crop.visibleWidthFraction
    val scaleY = 1f / crop.visibleHeightFraction
    val dx = -crop.left * tw * scaleX
    val dy = -crop.top * th * scaleY

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY)
        postTranslate(dx, dy)
    }
    textureView.setTransform(matrix)
}

private fun applyCenterCropTransform(textureView: TextureView, videoSize: VideoSize) {
    val vw = videoSize.width.toFloat()
    val vh = videoSize.height.toFloat()
    val tw = textureView.width.toFloat()
    val th = textureView.height.toFloat()
    if (vw <= 0f || vh <= 0f || tw <= 0f || th <= 0f) return

    val videoRatio = vw / vh
    val viewRatio = tw / th

    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, tw / 2f, th / 2f)
    }
    textureView.setTransform(matrix)
}

private fun computeAspectRatio(videoSize: VideoSize, fallbackW: Int, fallbackH: Int): Float {
    val w = if (videoSize.width > 0) videoSize.width else fallbackW
    val h = if (videoSize.height > 0) videoSize.height else fallbackH
    return if (w > 0 && h > 0) (w.toFloat() / h.toFloat()).coerceIn(0.25f, 3.0f) else 9f / 16f
}

private fun fitDimensions(maxW: Float, maxH: Float, aspectRatio: Float): Pair<Float, Float> {
    if (maxW <= 0f || maxH <= 0f) return 0f to 0f
    val boxRatio = maxW / maxH
    return if (aspectRatio > boxRatio) {
        maxW to (maxW / aspectRatio)
    } else {
        (maxH * aspectRatio) to maxH
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
