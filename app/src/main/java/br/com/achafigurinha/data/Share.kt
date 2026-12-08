package br.com.achafigurinha.data

import android.content.ActivityNotFoundException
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
        context.startActivity(Intent.createChooser(base, "Enviar figurinha"))
    }
}
