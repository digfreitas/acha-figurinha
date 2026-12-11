package br.com.achafigurinha.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Manda a figurinha para o WhatsApp (abre a lista de conversas). */
object Share {
    /** Copia para uma pasta temporária do app, que o WhatsApp consegue ler. Rodar fora da thread principal. */
    fun prepare(context: Context, src: Uri): Uri? = try {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "figurinha_${System.currentTimeMillis()}.webp")
        val input = context.contentResolver.openInputStream(src)
        if (input == null) {
            null
        } else {
            input.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Tipo que o WhatsApp reconhece como figurinha. Só funciona quando ela é COLADA no campo de
     * mensagem; pelo "compartilhar" chega como foto (testado no S21 na 0.9).
     */
    const val STICKER_MIME = "image/webp.wasticker"

    /**
     * Prepara a figurinha para colar no WhatsApp: no tamanho exato que ele exige (512 x 512, o mesmo
     * preparo dos pacotes) e oferecida primeiro como figurinha e depois como imagem comum.
     * Rodar fora da thread principal. Depois, chamar [toClipboard] na thread principal.
     */
    fun clipFor(context: Context, s: Sticker): ClipData? = try {
        val prepared = PackManager(context).prepare(s)
        if (prepared == null) {
            null
        } else {
            val src = File(PackStore.filesDir(context), prepared.file)
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            dir.listFiles()?.filter { it.name.startsWith("cola_") }?.forEach { it.delete() }
            val out = File(dir, "cola_${System.currentTimeMillis()}.webp")
            src.copyTo(out, overwrite = true)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
            ClipData(ClipDescription("Figurinha", arrayOf(STICKER_MIME, "image/webp")), ClipData.Item(uri))
        }
    } catch (e: Exception) {
        null
    }

    fun toClipboard(context: Context, clip: ClipData) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    }

    fun launch(context: Context, uri: Uri) {
        val base = Intent(Intent.ACTION_SEND).apply {
            type = "image/webp"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                context.startActivity(Intent(base).setPackage(pkg))
                return
            } catch (e: ActivityNotFoundException) {
                // tenta o próximo
            }
        }
        context.startActivity(Intent.createChooser(base, "Enviar figurinha").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
