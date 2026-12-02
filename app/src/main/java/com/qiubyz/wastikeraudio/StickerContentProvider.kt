package com.qiubyz.wastikeraudio

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Implements WhatsApp's official third-party sticker contract:
 *   content://<authority>/metadata
 *   content://<authority>/metadata/<pack id>
 *   content://<authority>/stickers/<pack id>
 *   content://<authority>/stickers_asset/<pack id>/<file>
 */
class StickerContentProvider : ContentProvider() {

    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private lateinit var authority: String

    override fun onCreate(): Boolean {
        authority = "${context!!.packageName}.stickercontentprovider"
        matcher.addURI(authority, METADATA, METADATA_CODE)
        matcher.addURI(authority, "$METADATA/*", METADATA_CODE_SINGLE)
        matcher.addURI(authority, "$STICKERS/*", STICKERS_CODE)
        matcher.addURI(authority, "$STICKERS_ASSET/*/*", STICKERS_ASSET_CODE)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor {
        val ctx = context!!
        val cursor = when (matcher.match(uri)) {
            METADATA_CODE -> metadataCursor(StickerPackStore.load(ctx))
            METADATA_CODE_SINGLE -> {
                if (uri.lastPathSegment == StickerPackStore.PACK_ID) {
                    metadataCursor(StickerPackStore.load(ctx))
                } else {
                    MatrixCursor(METADATA_COLUMNS)
                }
            }
            STICKERS_CODE -> {
                if (uri.lastPathSegment == StickerPackStore.PACK_ID) {
                    stickersCursor(StickerPackStore.load(ctx))
                } else {
                    MatrixCursor(STICKER_COLUMNS)
                }
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    private fun metadataCursor(pack: PackData): Cursor {
        val c = MatrixCursor(METADATA_COLUMNS)
        c.addRow(
            arrayOf<Any>(
                pack.identifier,
                pack.name,
                pack.publisher,
                pack.trayFile,
                "", // android_play_store_link
                "", // ios_app_download_link
                "", // publisher email
                "", // publisher website
                "", // privacy policy website
                "", // license agreement website
                pack.version.toString(),
                0, // whatsapp_will_not_cache_stickers
                0, // animated_sticker_pack
            ),
        )
        return c
    }

    private fun stickersCursor(pack: PackData): Cursor {
        val c = MatrixCursor(STICKER_COLUMNS)
        pack.stickers.forEach { c.addRow(arrayOf<Any>(it.fileName, it.emoji, "")) }
        return c
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != STICKERS_ASSET_CODE) return null
        val segments = uri.pathSegments
        if (segments.size != 3 || segments[1] != StickerPackStore.PACK_ID) {
            throw FileNotFoundException("Unknown asset: $uri")
        }
        val name = segments[2]
        if (!SAFE_NAME.matches(name)) throw FileNotFoundException("Bad file name: $name")
        val file = File(StickerPackStore.dir(context!!), name)
        if (!file.exists()) throw FileNotFoundException("Missing asset: $name")
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String = when (matcher.match(uri)) {
        METADATA_CODE -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
        METADATA_CODE_SINGLE -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
        STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
        STICKERS_ASSET_CODE ->
            if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
        else -> throw IllegalArgumentException("Unknown URI: $uri")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Read-only provider")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int =
        throw UnsupportedOperationException("Read-only provider")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): Int = throw UnsupportedOperationException("Read-only provider")

    companion object {
        const val METADATA = "metadata"
        const val STICKERS = "stickers"
        const val STICKERS_ASSET = "stickers_asset"

        private const val METADATA_CODE = 1
        private const val METADATA_CODE_SINGLE = 2
        private const val STICKERS_CODE = 3
        private const val STICKERS_ASSET_CODE = 4

        private val SAFE_NAME = Regex("[A-Za-z0-9_.]+")

        private val METADATA_COLUMNS = arrayOf(
            "sticker_pack_identifier",
            "sticker_pack_name",
            "sticker_pack_publisher",
            "sticker_pack_icon",
            "android_play_store_link",
            "ios_app_download_link",
            "sticker_pack_publisher_email",
            "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website",
            "sticker_pack_license_agreement_website",
            "image_data_version",
            "whatsapp_will_not_cache_stickers",
            "animated_sticker_pack",
        )

        private val STICKER_COLUMNS = arrayOf(
            "sticker_file_name",
            "sticker_emoji",
            "sticker_accessibility_text",
        )
    }
}
