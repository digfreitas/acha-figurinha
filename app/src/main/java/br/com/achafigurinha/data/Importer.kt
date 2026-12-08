package br.com.achafigurinha.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/** Lê a pasta de figurinhas do WhatsApp que o usuário liberou. */
object Importer {
    private const val STORAGE = "com.android.externalstorage.documents"
    private const val WHATSAPP_STICKERS =
        "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers"

    /** Abre o seletor do Android já apontando para a pasta certa. */
    fun initialUri(): Uri = DocumentsContract.buildDocumentUri(STORAGE, WHATSAPP_STICKERS)

    data class Found(val id: String, val uri: Uri, val modified: Long)

    fun scan(context: Context, tree: Uri): List<Found> {
        val out = ArrayList<Found>()
        walk(context, tree, DocumentsContract.getTreeDocumentId(tree), 0, out)
        return out
    }

    private fun walk(context: Context, tree: Uri, parentId: String, depth: Int, out: MutableList<Found>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val cols = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED,
        )
        val cursor = context.contentResolver.query(children, cols, null, null, null) ?: return
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: ""
                val mime = c.getString(2) ?: ""
                val modified = if (c.isNull(3)) 0L else c.getLong(3)
                if (mime == Document.MIME_TYPE_DIR) {
                    if (depth < 3) walk(context, tree, id, depth + 1, out)
                } else if (name.endsWith(".webp", ignoreCase = true) || mime == "image/webp") {
                    out.add(Found(id, DocumentsContract.buildDocumentUriUsingTree(tree, id), modified))
                }
            }
        }
    }
}
