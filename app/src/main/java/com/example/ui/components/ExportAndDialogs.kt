package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ExportResolution
import com.example.model.ExportState
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VividAmber
import kotlin.math.roundToInt

@Composable
fun ExportBottomBar(
    isExporting: Boolean,
    onExportHdClick: () -> Unit,
    onExportFhdClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        shadowElevation = 12.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // [EXPORT HD] — 720x1280
            OutlinedButton(
                onClick = onExportHdClick,
                enabled = !isExporting,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, LuminousCyan.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = LuminousCyan.copy(alpha = 0.1f),
                    contentColor = LuminousCyan,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("export_hd_button"),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.MovieCreation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.export_hd_button),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = stringResource(R.string.export_hd_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = LuminousCyan.copy(alpha = 0.85f),
                    )
                }
            }

            // [EXPORT FHD] — 1080x1920
            Button(
                onClick = onExportFhdClick,
                enabled = !isExporting,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(ElectricCoral, VividAmber),
                        )
                    )
                    .testTag("export_fhd_button"),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.HighQuality,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.export_fhd_button),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Text(
                        text = stringResource(R.string.export_fhd_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }
    }
}

/**
 * Clear, non-crashing popup error dialog whenever TikTok/IG/Pinterest link fetch fails.
 */
@Composable
fun LinkFetchErrorDialog(
    errorMessage: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
        icon = {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = ErrorRed,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = stringResource(R.string.error_fetch_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCoral),
                modifier = Modifier.testTag("fetch_error_dismiss_button"),
            ) {
                Text(text = stringResource(R.string.error_dismiss_button))
            }
        },
    )
}

@Composable
fun ExportStateDialogs(
    exportState: ExportState,
    onCancelExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    when (exportState) {
        ExportState.Idle -> Unit

        is ExportState.Exporting -> {
            AlertDialog(
                onDismissRequest = { /* Keep modal while rendering */ },
                containerColor = StudioSurfaceElevated,
                title = {
                    Text(
                        text = "Rendering ${exportState.resolution.label}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = exportState.statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { exportState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            color = if (exportState.resolution == ExportResolution.FHD) ElectricCoral else LuminousCyan,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${(exportState.progress * 100f).roundToInt()}% · MP4 30fps · High Bitrate",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onCancelExport,
                        modifier = Modifier.testTag("cancel_export_button"),
                    ) {
                        Text("Batalkan", color = ErrorRed)
                    }
                },
            )
        }

        is ExportState.Success -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = StudioSurfaceElevated,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldReady,
                        modifier = Modifier.size(34.dp),
                    )
                },
                title = {
                    Text(
                        text = "Export Berhasil!",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Video ${exportState.resolution.label} (30fps MP4) berhasil disimpan ke Galeri.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Movies/AutoEditTool/${exportState.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldReady,
                        )
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(exportState.galleryUri), "video/mp4")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(viewIntent)
                            }
                        },
                        modifier = Modifier.testTag("open_exported_video_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buka Video")
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = Color(0xFF0A0D12)),
                        modifier = Modifier.testTag("export_success_ok_button"),
                    ) {
                        Text("Selesai", fontWeight = FontWeight.Bold)
                    }
                },
            )
        }

        is ExportState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = StudioSurfaceElevated,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = ErrorRed,
                        modifier = Modifier.size(32.dp),
                    )
                },
                title = {
                    Text(
                        text = "Export Gagal",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                text = {
                    Text(
                        text = exportState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCoral),
                    ) {
                        Text("Tutup")
                    }
                },
            )
        }
    }
}
