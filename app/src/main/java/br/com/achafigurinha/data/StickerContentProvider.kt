package br.com.achafigurinha.data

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
 * O WhatsApp lê os pacotes por aqui, no contrato do app de exemplo oficial
 * (github.com/WhatsApp/stickers). Só leitura, protegido pela permissão com.whatsapp.sticker.READ.
 */
class StickerContentProvider : ContentProvider() {
    private lateinit var matcher: UriMatcher
    private lateinit var authority: String

    override fun onCreate(): Boolean {
        authority = context!!.packageName + ".stickercontentprovider"
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, "metadata", METADATA)
            addURI(authority, "metadata/*", METADATA_SINGLE)
            addURI(authority, "stickers/*", STICKERS)
            addURI(authority, "stickers_asset/*/*", ASSET)
        }
        return true
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val ctx = context!!
        val packs = PackStore.load(ctx)
        val cursor = when (matcher.match(uri)) {
            METADATA -> packCursor(packs)
            METADATA_SINGLE -> packCursor(packs.filter { it.id == uri.lastPathSegment })
            STICKERS -> stickerCursor(packs.firstOrNull { it.id == uri.lastPathSegment })
            else -> throw IllegalArgumentException("URI desconhecida: $uri")
        }
        cursor.setNotificationUri(ctx.contentResolver, uri)
        return cursor
    }

    private fun packCursor(packs: List<Pack>): MatrixCursor {
        val c = MatrixCursor(
            arrayOf(
                "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
                "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email",
                "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website",
                "sticker_pack_license_agreement_website", "image_data_version",
                "whatsapp_will_not_cache_stickers", "animated_sticker_pack",
            )
        )
        packs.forEach { p ->
            c.addRow(
                arrayOf<Any?>(
                    p.id, p.name, WaPacks.PUBLISHER, p.tray, "", "", "", "", "", "",
                    p.version.toString(),
                    if (WaPacks.isQuick(p.id)) 1 else 0, // o pacote rápido muda sempre: sem cache
                    if (p.animated) 1 else 0,
                )
            )
        }
        return c
    }

    private fun stickerCursor(pack: Pack?): MatrixCursor {
        val c = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"))
        pack?.stickers?.forEach { s -> c.addRow(arrayOf<Any?>(s.file, s.emoji, "Figurinha")) }
        return c
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != ASSET) return null
        val segments = uri.pathSegments
        if (segments.size != 3) throw IllegalArgumentException("URI inválida: $uri")
        val packId = segments[1]
        val name = segments[2]
        val pack = PackStore.load(context!!).firstOrNull { it.id == packId } ?: return null
        if (name != pack.tray && pack.stickers.none { it.file == name }) return null
        val f = File(PackStore.filesDir(context!!), name)
        if (!f.exists()) throw FileNotFoundException(name)
        return AssetFileDescriptor(
            ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH,
        )
    }

    override fun getType(uri: Uri): String = when (matcher.match(uri)) {
        METADATA -> "vnd.android.cursor.dir/vnd.$authority.metadata"
        METADATA_SINGLE -> "vnd.android.cursor.item/vnd.$authority.metadata"
        STICKERS -> "vnd.android.cursor.dir/vnd.$authority.stickers"
        ASSET -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
        else -> throw IllegalArgumentException("URI desconhecida: $uri")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    private companion object {
        const val METADATA = 1
        const val METADATA_SINGLE = 2
        const val STICKERS = 3
        const val ASSET = 4
    }
}
