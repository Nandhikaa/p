package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.FetchState
import com.example.model.FetchedVideo
import com.example.model.Layer1State
import com.example.model.Layer2State
import com.example.model.Layer3State
import com.example.model.VideoCropSpec
import com.example.model.WatermarkItem
import com.example.model.WatermarkPosition
import com.example.model.WatermarkType
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VividAmber
import java.io.File
import kotlin.math.roundToInt

/**
 * LAYER 1 CARD — Background Estetik (Paste Link ONLY: Pinterest / TikTok / IG)
 * Includes Opacity & Blur sliders. Zero local upload button.
 */
@Composable
fun Layer1Card(
    state: Layer1State,
    onUrlChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onFetchClick: () -> Unit,
    onPinterestKeywordChange: (String) -> Unit,
    onGeneratePinterestClick: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLoading = state.fetchState is FetchState.Loading

    LayerCardContainer(
        badgeText = "L1",
        badgeColor = LuminousCyan,
        title = stringResource(R.string.layer1_title),
        subtitle = "Pinterest (Foto) · TikTok / IG (Video) · Fullscreen 9:16",
        fetchedVideo = state.fetchedVideo,
        modifier = modifier.testTag("layer1_card"),
    ) {
        LinkInputControls(
            urlValue = state.urlInput,
            placeholder = stringResource(R.string.layer1_hint),
            fetchState = state.fetchState,
            accentColor = LuminousCyan,
            inputTag = "layer1_url_input",
            pasteTag = "layer1_paste_button",
            fetchTag = "layer1_fetch_button",
            onUrlChange = onUrlChange,
            onPasteClick = onPasteClick,
            onFetchClick = onFetchClick,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Auto Generate Background from Pinterest by Keyword (default: "foto estetik")
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = LuminousCyan.copy(alpha = 0.07f),
            border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = LuminousCyan,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.pinterest_generate_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = LuminousCyan,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.pinterestKeyword,
                        onValueChange = onPinterestKeywordChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.pinterest_keyword_hint),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LuminousCyan,
                            unfocusedBorderColor = StudioOutline,
                            focusedContainerColor = StudioSurfaceElevated,
                            unfocusedContainerColor = StudioSurfaceElevated,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("layer1_pinterest_keyword_input"),
                    )
                    Button(
                        onClick = onGeneratePinterestClick,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LuminousCyan,
                            contentColor = Color(0xFF0A0D12),
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("layer1_generate_pinterest_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_generate_pinterest),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.fetchedVideo?.isImage == true) {
                                stringResource(R.string.generate_again_button)
                            } else {
                                stringResource(R.string.generate_pinterest_button)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Opacity Slider (0% - 100%)
        StudioSliderRow(
            icon = Icons.Filled.Opacity,
            label = stringResource(R.string.opacity_label),
            valueLabel = "${(state.opacity * 100).roundToInt()}%",
            value = state.opacity,
            valueRange = 0f..1f,
            accentColor = LuminousCyan,
            sliderTag = "layer1_opacity_slider",
            onValueChange = onOpacityChange,
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Blur Slider (0 - 25)
        StudioSliderRow(
            icon = Icons.Filled.BlurOn,
            label = stringResource(R.string.blur_label),
            valueLabel = "${state.blurRadius.roundToInt()} px",
            value = state.blurRadius,
            valueRange = 0f..25f,
            accentColor = LuminousCyan,
            sliderTag = "layer1_blur_slider",
            onValueChange = onBlurChange,
        )
    }
}

/**
 * LAYER 2 CARD — Video Konten Utama (Paste Link ONLY: TikTok / IG)
 * Includes Size slider (70% - 90%), locked center position badge, and Anti-Watermark Crop Tools.
 * Zero local upload button.
 */
@Composable
fun Layer2Card(
    state: Layer2State,
    onUrlChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onFetchClick: () -> Unit,
    onSizeChange: (Float) -> Unit,
    onCropTopChange: (Float) -> Unit,
    onCropBottomChange: (Float) -> Unit,
    onCropLeftChange: (Float) -> Unit,
    onCropRightChange: (Float) -> Unit,
    onApplyCropPreset: (VideoCropSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    var cropExpanded by rememberSaveable { mutableStateOf(false) }

    LayerCardContainer(
        badgeText = "L2",
        badgeColor = ElectricCoral,
        title = stringResource(R.string.layer2_title),
        subtitle = "TikTok · IG · Durasi & Audio Utama",
        fetchedVideo = state.fetchedVideo,
        modifier = modifier.testTag("layer2_card"),
    ) {
        LinkInputControls(
            urlValue = state.urlInput,
            placeholder = stringResource(R.string.layer2_hint),
            fetchState = state.fetchState,
            accentColor = ElectricCoral,
            inputTag = "layer2_url_input",
            pasteTag = "layer2_paste_button",
            fetchTag = "layer2_fetch_button",
            onUrlChange = onUrlChange,
            onPasteClick = onPasteClick,
            onFetchClick = onFetchClick,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Locked center position + audio/duration status chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, StudioOutline),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = null,
                        tint = ElectricCoral,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.position_fixed_center),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EmeraldContainer,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = EmeraldReady,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Master Durasi",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldReady,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Size Slider (70% - 90%)
        StudioSliderRow(
            icon = Icons.Filled.PhotoSizeSelectLarge,
            label = stringResource(R.string.size_label),
            valueLabel = "${(state.sizePercent * 100).roundToInt()}%",
            value = state.sizePercent,
            valueRange = 0.70f..0.90f,
            accentColor = ElectricCoral,
            sliderTag = "layer2_size_slider",
            onValueChange = onSizeChange,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Expandable Anti-Watermark Crop Tool for Layer 2
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (state.crop.isActive) ElectricCoral.copy(alpha = 0.08f) else StudioSurfaceElevated,
            border = BorderStroke(
                width = 1.dp,
                color = if (state.crop.isActive) ElectricCoral.copy(alpha = 0.5f) else StudioOutline,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { cropExpanded = !cropExpanded }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("layer2_crop_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Crop,
                            contentDescription = stringResource(R.string.cd_crop_tool),
                            tint = ElectricCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.crop_tool_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (state.crop.isActive) {
                                    "Atas ${(state.crop.top * 100).roundToInt()}% · Bawah ${(state.crop.bottom * 100).roundToInt()}% · Kiri ${(state.crop.left * 100).roundToInt()}% · Kanan ${(state.crop.right * 100).roundToInt()}%"
                                } else {
                                    stringResource(R.string.crop_tool_subtitle)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.crop.isActive) ElectricCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        imageVector = if (cropExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(visible = cropExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    ) {
                        // Quick Anti-Watermark Crop Presets
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            item {
                                CropPresetChip(
                                    label = "Reset 0%",
                                    onClick = { onApplyCropPreset(VideoCropSpec()) },
                                    tag = "crop_preset_reset",
                                )
                            }
                            item {
                                CropPresetChip(
                                    label = "Atas/Bawah 10%",
                                    onClick = { onApplyCropPreset(VideoCropSpec(top = 0.10f, bottom = 0.10f)) },
                                    tag = "crop_preset_tb10",
                                )
                            }
                            item {
                                CropPresetChip(
                                    label = "Anti-WM TikTok",
                                    onClick = { onApplyCropPreset(VideoCropSpec(top = 0.12f, bottom = 0.14f, left = 0.04f, right = 0.04f)) },
                                    tag = "crop_preset_tiktok",
                                )
                            }
                            item {
                                CropPresetChip(
                                    label = "Bawah 16%",
                                    onClick = { onApplyCropPreset(VideoCropSpec(bottom = 0.16f)) },
                                    tag = "crop_preset_bottom16",
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        CompactCropSlider(
                            label = "Crop Atas",
                            value = state.crop.top,
                            onValueChange = onCropTopChange,
                            tag = "crop_top_slider",
                        )
                        CompactCropSlider(
                            label = "Crop Bawah",
                            value = state.crop.bottom,
                            onValueChange = onCropBottomChange,
                            tag = "crop_bottom_slider",
                        )
                        CompactCropSlider(
                            label = "Crop Kiri",
                            value = state.crop.left,
                            onValueChange = onCropLeftChange,
                            tag = "crop_left_slider",
                        )
                        CompactCropSlider(
                            label = "Crop Kanan",
                            value = state.crop.right,
                            onValueChange = onCropRightChange,
                            tag = "crop_right_slider",
                        )
                    }
                }
            }
        }
    }
}

/**
 * LAYER 3 CARD — Watermark (Local Gallery / File Manager ONLY)
 * Supports multiple PNG / transparent video watermarks, [RANDOM WATERMARK] hero button,
 * 4-corner position pills, and Size slider (25% - 60%).
 */
@Composable
fun Layer3Card(
    state: Layer3State,
    onPickFromLocalClick: () -> Unit,
    onSelectWatermark: (String) -> Unit,
    onRemoveWatermark: (String) -> Unit,
    onRandomizeClick: () -> Unit,
    onPositionSelected: (WatermarkPosition) -> Unit,
    onSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    LayerCardContainer(
        badgeText = "L3",
        badgeColor = VividAmber,
        title = stringResource(R.string.layer3_title),
        subtitle = "Folder Lokal · PNG / Video Transparan · ${state.watermarks.size} file",
        fetchedVideo = null,
        modifier = modifier.testTag("layer3_card"),
    ) {
        // Local Gallery / File Manager Picker Button
        OutlinedButton(
            onClick = onPickFromLocalClick,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, VividAmber.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = VividAmber.copy(alpha = 0.08f),
                contentColor = VividAmber,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("pick_watermark_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = stringResource(R.string.cd_pick_watermark),
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.pick_watermark_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Saved Local Watermarks List
        if (state.watermarks.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.watermark_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("watermark_list"),
            ) {
                items(state.watermarks, key = { it.id }) { item ->
                    WatermarkThumbnailChip(
                        item = item,
                        selected = item.id == state.activeWatermark?.id,
                        onClick = { onSelectWatermark(item.id) },
                        onRemove = { onRemoveWatermark(item.id) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // [RANDOM WATERMARK] Hero Accent Button (ONLY affects Layer 3!)
        Button(
            onClick = onRandomizeClick,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = Color(0xFF0A0D12),
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(VividAmber, Color(0xFFFFB703), ElectricCoral),
                    )
                )
                .testTag("random_watermark_button"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Casino,
                    contentDescription = stringResource(R.string.cd_random_watermark),
                    tint = Color(0xFF0A0D12),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.random_watermark_button),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0A0D12),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Centered 20% Top / Bottom Position Selector Chips
        Text(
            text = "Posisi Tengah (20%): ${state.position.label}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PositionChip(
                position = WatermarkPosition.TOP_CENTER,
                selected = state.position == WatermarkPosition.TOP_CENTER,
                onClick = { onPositionSelected(WatermarkPosition.TOP_CENTER) },
                modifier = Modifier.weight(1f),
            )
            PositionChip(
                position = WatermarkPosition.BOTTOM_CENTER,
                selected = state.position == WatermarkPosition.BOTTOM_CENTER,
                onClick = { onPositionSelected(WatermarkPosition.BOTTOM_CENTER) },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Size Slider (25% - 60%)
        StudioSliderRow(
            icon = Icons.Filled.PhotoSizeSelectLarge,
            label = stringResource(R.string.size_label),
            valueLabel = "${(state.sizePercent * 100).roundToInt()}%",
            value = state.sizePercent,
            valueRange = 0.25f..0.60f,
            accentColor = VividAmber,
            sliderTag = "layer3_size_slider",
            onValueChange = onSizeChange,
        )
    }
}

@Composable
private fun LayerCardContainer(
    badgeText: String,
    badgeColor: Color,
    title: String,
    subtitle: String,
    fetchedVideo: FetchedVideo?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (fetchedVideo != null) badgeColor.copy(alpha = 0.45f) else StudioOutline,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (fetchedVideo != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldContainer,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldReady,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (fetchedVideo.isImage) {
                                    "Foto"
                                } else {
                                    "%.1fs".format(fetchedVideo.durationMs / 1000.0)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldReady,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun LinkInputControls(
    urlValue: String,
    placeholder: String,
    fetchState: FetchState,
    accentColor: Color,
    inputTag: String,
    pasteTag: String,
    fetchTag: String,
    onUrlChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onFetchClick: () -> Unit,
) {
    val isLoading = fetchState is FetchState.Loading

    OutlinedTextField(
        value = urlValue,
        onValueChange = onUrlChange,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accentColor,
            unfocusedBorderColor = StudioOutline,
            focusedContainerColor = StudioSurfaceElevated,
            unfocusedContainerColor = StudioSurfaceElevated,
        ),
        trailingIcon = {
            if (urlValue.isNotEmpty() && !isLoading) {
                IconButton(onClick = { onUrlChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Hapus link",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(inputTag),
    )

    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // [Paste Link] Button
        OutlinedButton(
            onClick = onPasteClick,
            enabled = !isLoading,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag(pasteTag),
        ) {
            Icon(
                imageVector = Icons.Filled.ContentPaste,
                contentDescription = stringResource(R.string.cd_paste_link),
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.paste_link_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        // [Fetch Video] Button
        Button(
            onClick = onFetchClick,
            enabled = !isLoading,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = Color(0xFF0A0D12),
            ),
            modifier = Modifier
                .weight(1.15f)
                .heightIn(min = 48.dp)
                .testTag(fetchTag),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Color(0xFF0A0D12),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.CloudDownload,
                    contentDescription = stringResource(R.string.cd_fetch_video),
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.fetch_video_button),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }

    if (fetchState is FetchState.Loading) {
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { fetchState.progress.coerceIn(0.05f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = accentColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = fetchState.message,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
        )
    }
}

@Composable
private fun StudioSliderRow(
    icon: ImageVector,
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    sliderTag: String,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor.copy(alpha = 0.14f),
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(sliderTag),
        )
    }
}

@Composable
private fun WatermarkThumbnailChip(
    item: WatermarkItem,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) VividAmber.copy(alpha = 0.14f) else StudioSurfaceElevated)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) VividAmber else StudioOutline,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("watermark_item_${item.id}"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0A0D12)),
                contentAlignment = Alignment.Center,
            ) {
                if (item.type == WatermarkType.IMAGE_PNG) {
                    AsyncImage(
                        model = File(item.filePath),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.VideoFile,
                            contentDescription = item.displayName,
                            tint = VividAmber,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "VIDEO",
                            style = MaterialTheme.typography.labelSmall,
                            color = VividAmber,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Remove watermark button
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(22.dp)
                .clickable(onClick = onRemove),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_delete_watermark),
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun PositionChip(
    position: WatermarkPosition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = position.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VividAmber.copy(alpha = 0.2f),
            selectedLabelColor = VividAmber,
            containerColor = StudioSurfaceElevated,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = StudioOutline,
            selectedBorderColor = VividAmber,
        ),
        modifier = modifier
            .heightIn(min = 42.dp)
            .testTag("position_chip_${position.name.lowercase()}"),
    )
}

@Composable
private fun CropPresetChip(
    label: String,
    onClick: () -> Unit,
    tag: String,
) {
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = StudioSurface,
            labelColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun CompactCropSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    tag: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${(value * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCoral,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..0.30f,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCoral,
                activeTrackColor = ElectricCoral,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag(tag),
        )
    }
}
