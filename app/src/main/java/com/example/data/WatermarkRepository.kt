package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.WatermarkItem
import com.example.model.WatermarkType
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.watermarkDataStore by preferencesDataStore(name = "auto_edit_watermarks")

class WatermarkRepository(private val context: Context) {

    private val watermarksKey = stringPreferencesKey("saved_watermarks_json")

    val watermarksFlow: Flow<List<WatermarkItem>> = context.watermarkDataStore.data.map { prefs ->
        val raw = prefs[watermarksKey].orEmpty()
        parseWatermarksJson(raw).filter { File(it.filePath).exists() }
    }

    suspend fun importWatermarks(uris: List<Uri>): List<WatermarkItem> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        val watermarkDir = File(context.filesDir, "watermarks").apply { mkdirs() }
        val newlyAdded = mutableListOf<WatermarkItem>()

        for (uri in uris) {
            runCatching {
                val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
                val originalName = queryDisplayName(uri) ?: "watermark_${System.currentTimeMillis()}"
                val isVideo = mimeType.startsWith("video/") ||
                    originalName.endsWith(".mp4", ignoreCase = true) ||
                    originalName.endsWith(".webm", ignoreCase = true) ||
                    originalName.endsWith(".mov", ignoreCase = true)

                val extension = originalName.substringAfterLast('.', "").lowercase()
                    .takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
                    ?: if (isVideo) "mp4" else "png"

                val id = UUID.randomUUID().toString()
                val destFile = File(watermarkDir, "wm_$id.$extension")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@runCatching

                if (destFile.exists() && destFile.length() > 0L) {
                    newlyAdded.add(
                        WatermarkItem(
                            id = id,
                            displayName = originalName,
                            filePath = destFile.absolutePath,
                            type = if (isVideo) WatermarkType.VIDEO else WatermarkType.IMAGE_PNG,
                        )
                    )
                }
            }
        }

        if (newlyAdded.isNotEmpty()) {
            val existing = watermarksFlow.first()
            val updated = existing + newlyAdded
            saveWatermarks(updated)
        }
        newlyAdded
    }

    suspend fun removeWatermark(id: String) = withContext(Dispatchers.IO) {
        val current = watermarksFlow.first()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            runCatching { File(target.filePath).delete() }
        }
        saveWatermarks(current.filterNot { it.id == id })
    }

    private suspend fun saveWatermarks(items: List<WatermarkItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("displayName", item.displayName)
                    put("filePath", item.filePath)
                    put("type", item.type.name)
                }
            )
        }
        context.watermarkDataStore.edit { prefs ->
            prefs[watermarksKey] = array.toString()
        }
    }

    private fun parseWatermarksJson(raw: String): List<WatermarkItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val typeName = obj.optString("type", WatermarkType.IMAGE_PNG.name)
                    val type = runCatching { WatermarkType.valueOf(typeName) }
                        .getOrDefault(WatermarkType.IMAGE_PNG)
                    add(
                        WatermarkItem(
                            id = obj.getString("id"),
                            displayName = obj.getString("displayName"),
                            filePath = obj.getString("filePath"),
                            type = type,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }
}
