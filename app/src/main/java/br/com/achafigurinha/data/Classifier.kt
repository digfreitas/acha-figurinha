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
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream

data class Analysis(val classification: Classification, val hash: Long)

/**
 * IA que roda no próprio celular (ML Kit pelo Google Play Services; o modelo é baixado uma vez):
 * 1) lê o texto escrito na figurinha ("BOM DIA", "KKKK")
 * 2) reconhece o que aparece na imagem (gato, bolo, sorriso...)
 * 3) calcula uma "impressão digital" da imagem para achar parecidas
 * Chamar fora da thread principal.
 */
class Classifier(private val context: Context) {
    private val ocr by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val labeler by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build())
    }

    /**
     * [known]: impressões digitais já analisadas. Se a figurinha é repetida (mesma imagem),
     * reaproveita o resultado e pula a parte cara (ler texto e reconhecer imagem).
     */
    fun analyze(uri: Uri, known: MutableMap<Long, Classification>): Analysis {
        val bitmap = loadOnWhite(uri, 400)
            ?: return Analysis(Classification("", emptyList(), Categories.OTHER), 0L)
        val fingerprint = dHash(bitmap)
        known[fingerprint]?.let {
            bitmap.recycle()
            return Analysis(it, fingerprint)
        }
        val image = InputImage.fromBitmap(bitmap, 0)
        val (text, labels) = try {
            read(image)
        } finally {
            bitmap.recycle()
        }
        val result = Rules.classify(text, labels)
        known[fingerprint] = result
        return Analysis(result, fingerprint)
    }

    private fun read(image: InputImage): Pair<String, List<String>> {
        val text = try {
            Tasks.await(ocr.process(image)).text
        } catch (e: Exception) {
            if (isNotReady(e)) throw ModelsNotReady()
            ""
        }
        val labels = try {
            Tasks.await(labeler.process(image)).map { it.text }
        } catch (e: Exception) {
            if (isNotReady(e)) throw ModelsNotReady()
            emptyList()
        }
        return text to labels
    }

    /** A IA ainda não chegou do Google Play Services (primeira vez, baixando). */
    class ModelsNotReady : Exception("Modelos da IA ainda sendo baixados")

    /**
     * Testa os dois modelos numa imagem em branco. Na primeira vez, isso também pede o download
     * ao Google Play Services. Devolve false enquanto não chegaram.
     */
    fun ready(): Boolean {
        val probe = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val image = InputImage.fromBitmap(probe, 0)
        return try {
            for (task in listOf({ ocr.process(image) }, { labeler.process(image) })) {
                try {
                    Tasks.await(task())
                } catch (e: Exception) {
                    if (isNotReady(e)) return false
                }
            }
            true
        } finally {
            probe.recycle()
        }
    }

    private fun isNotReady(e: Throwable): Boolean {
        var c: Throwable? = e
        while (c != null) {
            if (c is MlKitException && c.errorCode == MlKitException.UNAVAILABLE) return true
            if (c.message?.contains("to be downloaded", ignoreCase = true) == true) return true
            c = c.cause
        }
        return false
    }

    fun close() {
        ocr.close()
        labeler.close()
    }

    /** Só a impressão digital (para figurinhas que já foram classificadas antes). */
    fun hash(uri: Uri): Long? {
        val bitmap = loadOnWhite(uri, 128) ?: return null
        val h = dHash(bitmap)
        bitmap.recycle()
        return h
    }

    /** Versão pequena em JPEG, para mandar ao Gemini. */
    fun jpegForCloud(uri: Uri): ByteArray? {
        val bitmap = loadOnWhite(uri, 256) ?: return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    /** Figurinhas têm fundo transparente; pintamos de branco para a leitura funcionar. */
    private fun loadOnWhite(uri: Uri, maxSide: Int): Bitmap? = try {
        val src: Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val max = maxOf(w, h)
                if (max > maxSide) {
                    decoder.setTargetSize(maxOf(1, w * maxSide / max), maxOf(1, h * maxSide / max))
                }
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

    companion object {
        /** Diferença de brilho entre pixels vizinhos numa miniatura 9x8: 64 bits. */
        fun dHash(b: Bitmap): Long {
            val s = Bitmap.createScaledBitmap(b, 9, 8, true)
            var h = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    if (lum(s.getPixel(x, y)) > lum(s.getPixel(x + 1, y))) h = h or (1L shl bit)
                    bit++
                }
            }
            if (s !== b) s.recycle()
            return h
        }

        private fun lum(c: Int) = Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114

        fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
    }
}
