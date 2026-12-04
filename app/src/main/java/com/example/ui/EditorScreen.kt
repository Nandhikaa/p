package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ExportResolution
import com.example.model.ExportState
import com.example.ui.components.ExportBottomBar
import com.example.ui.components.ExportStateDialogs
import com.example.ui.components.Layer1Card
import com.example.ui.components.Layer2Card
import com.example.ui.components.Layer3Card
import com.example.ui.components.LinkFetchErrorDialog
import com.example.ui.components.ReelsPreviewPanel
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.VividAmber
import com.example.viewmodel.Layer1ViewModel
import com.example.viewmodel.VideoEditorViewModel
import kotlinx.coroutines.flow.collectLatest

@Composable
fun AutoEditToolScreen(
    layer1ViewModel: Layer1ViewModel,
    editorViewModel: VideoEditorViewModel,
) {
    val layer1State by layer1ViewModel.uiState.collectAsStateWithLifecycle()
    val layer2State by editorViewModel.layer2State.collectAsStateWithLifecycle()
    val layer3State by editorViewModel.layer3State.collectAsStateWithLifecycle()
    val isPlaying by editorViewModel.isPlaying.collectAsStateWithLifecycle()
    val restartSignal by editorViewModel.restartPreviewSignal.collectAsStateWithLifecycle()
    val exportState by editorViewModel.exportState.collectAsStateWithLifecycle()

    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission SAF multi-picker supporting PNG & transparent videos from Gallery / File Manager
    val localWatermarkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                editorViewModel.addLocalWatermarks(uris)
            }
        },
    )

    LaunchedEffect(Unit) {
        editorViewModel.snackbarMessage.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        containerColor = StudioVoid,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            StudioTopBar(
                l1Ready = layer1State.fetchedVideo != null,
                l2Ready = layer2State.fetchedVideo != null,
                l3Ready = layer3State.activeWatermark != null,
            )
        },
        bottomBar = {
            ExportBottomBar(
                isExporting = exportState is ExportState.Exporting,
                onExportHdClick = { editorViewModel.exportVideo(ExportResolution.HD, layer1State) },
                onExportFhdClick = { editorViewModel.exportVideo(ExportResolution.FHD, layer1State) },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isExpandedWidth = maxWidth >= 720.dp

            if (isExpandedWidth) {
                // Tablet / Foldable Side-by-Side Studio Layout
                Row(modifier = Modifier.fillMaxSize()) {
                    ReelsPreviewPanel(
                        layer1State = layer1State,
                        layer2State = layer2State,
                        layer3State = layer3State,
                        isPlaying = isPlaying,
                        restartSignal = restartSignal,
                        onPreviewClick = { editorViewModel.startSyncedPreview(layer1State) },
                        onTogglePlayPause = { editorViewModel.togglePlayPause(layer1State) },
                        onForcePause = { editorViewModel.setPlaying(false) },
                        modifier = Modifier
                            .weight(0.45f)
                            .fillMaxHeight(),
                    )
                    LayerControlsList(
                        layer1State = layer1State,
                        layer2State = layer2State,
                        layer3State = layer3State,
                        layer1ViewModel = layer1ViewModel,
                        editorViewModel = editorViewModel,
                        onPasteL1 = {
                            layer1ViewModel.pasteLink(clipboardManager.getText()?.text)
                        },
                        onPasteL2 = {
                            editorViewModel.pasteLayer2Link(clipboardManager.getText()?.text)
                        },
                        onPickWatermarks = {
                            localWatermarkPicker.launch(arrayOf("image/png", "image/*", "video/*"))
                        },
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                // Compact Phone Layout: Top = Real-Time 9:16 Preview, Bottom = 3 Layer Cards + Sliders
                Column(modifier = Modifier.fillMaxSize()) {
                    ReelsPreviewPanel(
                        layer1State = layer1State,
                        layer2State = layer2State,
                        layer3State = layer3State,
                        isPlaying = isPlaying,
                        restartSignal = restartSignal,
                        onPreviewClick = { editorViewModel.startSyncedPreview(layer1State) },
                        onTogglePlayPause = { editorViewModel.togglePlayPause(layer1State) },
                        onForcePause = { editorViewModel.setPlaying(false) },
                    )
                    HorizontalDivider(color = StudioOutlineSubtle, thickness = 1.dp)
                    LayerControlsList(
                        layer1State = layer1State,
                        layer2State = layer2State,
                        layer3State = layer3State,
                        layer1ViewModel = layer1ViewModel,
                        editorViewModel = editorViewModel,
                        onPasteL1 = {
                            layer1ViewModel.pasteLink(clipboardManager.getText()?.text)
                        },
                        onPasteL2 = {
                            editorViewModel.pasteLayer2Link(clipboardManager.getText()?.text)
                        },
                        onPickWatermarks = {
                            localWatermarkPicker.launch(arrayOf("image/png", "image/*", "video/*"))
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    // Popup Error Dialogs ("Link gagal diambil") — safe & never crashes
    layer1State.errorDialogMessage?.let { msg ->
        LinkFetchErrorDialog(
            errorMessage = msg,
            onDismiss = { layer1ViewModel.dismissErrorDialog() },
        )
    }

    layer2State.errorDialogMessage?.let { msg ->
        LinkFetchErrorDialog(
            errorMessage = msg,
            onDismiss = { editorViewModel.dismissLayer2ErrorDialog() },
        )
    }

    // Export Progress / Success / Error Dialogs
    ExportStateDialogs(
        exportState = exportState,
        onCancelExport = { editorViewModel.cancelExport() },
        onDismiss = { editorViewModel.dismissExportState() },
    )
}

@Composable
private fun StudioTopBar(
    l1Ready: Boolean,
    l2Ready: Boolean,
    l3Ready: Boolean,
) {
    Surface(
        color = StudioSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ElectricCoral.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, ElectricCoral.copy(alpha = 0.5f)),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = ElectricCoral,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "3-Layer 9:16 Reels Studio",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Active Layer Indicator Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LayerStatusDot(label = "L1", active = l1Ready, activeColor = LuminousCyan)
                    LayerStatusDot(label = "L2", active = l2Ready, activeColor = ElectricCoral)
                    LayerStatusDot(label = "L3", active = l3Ready, activeColor = VividAmber)
                }
            }
            HorizontalDivider(color = StudioOutlineSubtle, thickness = 1.dp)
        }
    }
}

@Composable
private fun LayerStatusDot(
    label: String,
    active: Boolean,
    activeColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) activeColor.copy(alpha = 0.18f) else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) activeColor else StudioOutlineSubtle,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(
                        color = if (active) activeColor else Color(0xFF475569),
                        shape = CircleShape,
                    )
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LayerControlsList(
    layer1State: com.example.model.Layer1State,
    layer2State: com.example.model.Layer2State,
    layer3State: com.example.model.Layer3State,
    layer1ViewModel: Layer1ViewModel,
    editorViewModel: VideoEditorViewModel,
    onPasteL1: () -> Unit,
    onPasteL2: () -> Unit,
    onPickWatermarks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "layer1") {
            Layer1Card(
                state = layer1State,
                onUrlChange = layer1ViewModel::onUrlChanged,
                onPasteClick = onPasteL1,
                onFetchClick = layer1ViewModel::fetchVideo,
                onPinterestKeywordChange = layer1ViewModel::onPinterestKeywordChanged,
                onGeneratePinterestClick = layer1ViewModel::generateFromPinterest,
                onOpacityChange = layer1ViewModel::onOpacityChanged,
                onBlurChange = layer1ViewModel::onBlurChanged,
            )
        }
        item(key = "layer2") {
            Layer2Card(
                state = layer2State,
                onUrlChange = editorViewModel::onLayer2UrlChanged,
                onPasteClick = onPasteL2,
                onFetchClick = editorViewModel::fetchLayer2Video,
                onSizeChange = editorViewModel::onLayer2SizeChanged,
                onCropTopChange = editorViewModel::onLayer2CropTopChanged,
                onCropBottomChange = editorViewModel::onLayer2CropBottomChanged,
                onCropLeftChange = editorViewModel::onLayer2CropLeftChanged,
                onCropRightChange = editorViewModel::onLayer2CropRightChanged,
                onApplyCropPreset = editorViewModel::applyLayer2CropPreset,
            )
        }
        item(key = "layer3") {
            Layer3Card(
                state = layer3State,
                onPickFromLocalClick = onPickWatermarks,
                onSelectWatermark = editorViewModel::selectWatermark,
                onRemoveWatermark = editorViewModel::removeWatermark,
                onRandomizeClick = editorViewModel::randomizeWatermark,
                onPositionSelected = editorViewModel::onWatermarkPositionSelected,
                onSizeChange = editorViewModel::onLayer3SizeChanged,
            )
        }
    }
}
