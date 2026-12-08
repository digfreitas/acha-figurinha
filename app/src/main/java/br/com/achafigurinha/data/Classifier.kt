package br.com.achafigurinha.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * IA que roda no próprio celular (ML Kit, sem internet):
 * 1) lê o texto escrito na figurinha ("BOM DIA", "KKKK")
 * 2) reconhece o que aparece na imagem (gato, bolo, sorriso...)
 * Chamar fora da thread principal.
 */
class Classifier(private val context: Context) {
    private val ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val labeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build()
    )

    fun classify(uri: Uri): Classification {
        val bitmap = loadOnWhite(uri) ?: return Classification("", emptyList(), Categories.OTHER)
        val image = InputImage.fromBitmap(bitmap, 0)
        val text = runCatching { Tasks.await(ocr.process(image)).text }.getOrDefault("")
        val labels = runCatching { Tasks.await(labeler.process(image)).map { it.text } }
            .getOrDefault(emptyList())
        bitmap.recycle()
        return Rules.classify(text, labels)
    }

    /** Figurinhas têm fundo transparente; pintamos de branco para a leitura funcionar. */
    private fun loadOnWhite(uri: Uri): Bitmap? = try {
        val src: Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val max = maxOf(w, h)
                if (max > 512) decoder.setTargetSize(maxOf(1, w * 512 / max), maxOf(1, h * 512 / max))
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
        if (src == null) {
            null
        } else {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(src, 0f, 0f, null)
            src.recycle()
            out
        }
    } catch (e: Exception) {
        null
    }
}
