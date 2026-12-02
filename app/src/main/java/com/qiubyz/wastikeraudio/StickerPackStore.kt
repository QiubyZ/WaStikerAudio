package com.qiubyz.wastikeraudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class StickerItem(val fileName: String, val emoji: String)

data class PackData(
    val identifier: String,
    val name: String,
    val publisher: String,
    val version: Int,
    val trayFile: String,
    val stickers: List<StickerItem>,
)

/** Keeps the single sticker pack of this app on disk (filesDir/pack). */
object StickerPackStore {
    const val PACK_ID = "wastikeraudio_pack_1"
    const val TRAY_FILE = "tray.png"
    const val MIN_STICKERS = 3
    const val MAX_STICKERS = 30
    private const val META_FILE = "pack.json"
    private const val DEFAULT_NAME = "Stikerku"
    private const val DEFAULT_PUBLISHER = "WaStikerAudio"

    fun dir(context: Context): File =
        File(context.applicationContext.filesDir, "pack").apply { mkdirs() }

    private fun default() =
        PackData(PACK_ID, DEFAULT_NAME, DEFAULT_PUBLISHER, 1, TRAY_FILE, emptyList())

    @Synchronized
    fun load(context: Context): PackData {
        val dir = dir(context)
        val file = File(dir, META_FILE)
        if (!file.exists()) return default()
        return try {
            val o = JSONObject(file.readText())
            val arr = o.optJSONArray("stickers") ?: JSONArray()
            val items = (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                StickerItem(s.getString("file"), s.optString("emoji", "😀"))
            }.filter { File(dir, it.fileName).exists() }
            PackData(
                PACK_ID,
                o.optString("name", DEFAULT_NAME),
                o.optString("publisher", DEFAULT_PUBLISHER),
                o.optInt("version", 1),
                TRAY_FILE,
                items,
            )
        } catch (e: Exception) {
            default()
        }
    }

    @Synchronized
    private fun save(context: Context, pack: PackData) {
        val arr = JSONArray()
        pack.stickers.forEach {
            arr.put(JSONObject().put("file", it.fileName).put("emoji", it.emoji))
        }
        val o = JSONObject()
            .put("name", pack.name)
            .put("publisher", pack.publisher)
            .put("version", pack.version)
            .put("stickers", arr)
        File(dir(context), META_FILE).writeText(o.toString())
    }

    @Synchronized
    fun addSticker(context: Context, webp: ByteArray, emoji: String): PackData {
        val pack = load(context)
        val name = "s_${System.currentTimeMillis()}_${pack.stickers.size}.webp"
        File(dir(context), name).writeBytes(webp)
        val updated = pack.copy(
            stickers = pack.stickers + StickerItem(name, emoji),
            version = pack.version + 1,
        )
        save(context, updated)
        return updated
    }

    @Synchronized
    fun removeSticker(context: Context, fileName: String): PackData {
        val pack = load(context)
        File(dir(context), fileName).delete()
        val updated = pack.copy(
            stickers = pack.stickers.filterNot { it.fileName == fileName },
            version = pack.version + 1,
        )
        save(context, updated)
        return updated
    }

    /** Saves name/publisher; bumps the version only when something changed. */
    @Synchronized
    fun updateInfo(context: Context, name: String, publisher: String): PackData {
        val pack = load(context)
        val n = name.trim().ifEmpty { DEFAULT_NAME }.take(128)
        val p = publisher.trim().ifEmpty { DEFAULT_PUBLISHER }.take(128)
        if (n == pack.name && p == pack.publisher) return pack
        val updated = pack.copy(name = n, publisher = p, version = pack.version + 1)
        save(context, updated)
        return updated
    }

    /** Builds the 96x96 PNG tray icon from the first sticker. */
    @Synchronized
    fun writeTray(context: Context): Boolean {
        val pack = load(context)
        val first = pack.stickers.firstOrNull() ?: return false
        val dir = dir(context)
        val bmp = BitmapFactory.decodeFile(File(dir, first.fileName).path) ?: return false
        val scaled = Bitmap.createScaledBitmap(bmp, 96, 96, true)
        File(dir, TRAY_FILE).outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return true
    }
}
