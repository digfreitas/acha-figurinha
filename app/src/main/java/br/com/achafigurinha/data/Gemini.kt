package br.com.achafigurinha.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Opcional: manda figurinhas (em lotes) para o Gemini, que entende meme, deboche e emoção.
 * Só roda se o usuário colar a própria chave do Google AI Studio nos Ajustes.
 */
object Gemini {
    const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

    data class Item(val category: String, val tags: List<String>)

    sealed class Result {
        data class Ok(val items: List<Item?>) : Result()
        object RateLimited : Result()
        object BadKey : Result()
        data class Error(val message: String) : Result()
    }

    private fun prompt(n: Int, themes: List<String>) = """
        Você organiza figurinhas de WhatsApp de um brasileiro. Vou mandar $n figurinhas numeradas.
        Para cada uma, na mesma ordem, diga o tema e as tags.
        Temas permitidos (use exatamente um destes textos): ${themes.joinToString(", ")}.
        Tags: de 4 a 8 palavras ou expressões curtas em português, minúsculas e sem acento, pensando em como
        a pessoa buscaria essa figurinha: emoção ou intenção (ex.: deboche, ironia, indireta, raiva, carinho,
        vergonha, comemoração), situação de uso, o texto escrito nela e o que ou quem aparece.
        Responda só com um array JSON de $n objetos no formato {"tema": "...", "tags": ["..."]}.
    """.trimIndent()

    /** Erro do Google explicado em português (a mensagem original vem em inglês). */
    private fun friendly(code: Int): String = when (code) {
        400 -> "O Gemini não aceitou o pedido (erro 400). Confira o nome do modelo em Ajustes."
        500 -> "O Gemini teve um problema interno (erro 500)."
        502, 504 -> "O Gemini demorou demais para responder (erro $code)."
        503 -> "O Gemini está sobrecarregado agora (erro 503)."
        else -> "O Gemini respondeu com erro $code."
    }

    /** Chamada de rede: rodar fora da thread principal. */
    fun classify(key: String, model: String, images: List<ByteArray>, themes: List<String>): Result {
        val parts = JSONArray().put(JSONObject().put("text", prompt(images.size, themes)))
        images.forEachIndexed { i, img ->
            parts.put(JSONObject().put("text", "Figurinha ${i + 1}:"))
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(img, Base64.NO_WRAP)),
                )
            )
        }
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put(
                "generationConfig",
                JSONObject().put("responseMimeType", "application/json").put("temperature", 0.2),
            )

        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${model.trim()}:generateContent")
        val conn = url.openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 30_000
            conn.readTimeout = 180_000 // modelos novos "pensam" antes de responder
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key.trim())
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            when {
                code == 429 -> Result.RateLimited
                code == 401 || code == 403 || (code == 400 && text.contains("API_KEY")) -> Result.BadKey
                code == 404 -> Result.Error("Modelo \"${model.trim()}\" não encontrado. Confira o nome do modelo.")
                code !in 200..299 -> Result.Error(friendly(code))
                else -> {
                    val items = parse(text, images.size, themes)
                    if (items.all { it == null }) {
                        Result.Error("O Gemini respondeu num formato que o app não entendeu.")
                    } else {
                        Result.Ok(items)
                    }
                }
            }
        } catch (e: java.net.SocketTimeoutException) {
            Result.Error("O Gemini demorou demais para responder.")
        } catch (e: java.net.UnknownHostException) {
            Result.Error("Sem internet no momento.")
        } catch (e: Exception) {
            Result.Error("Não consegui falar com o Gemini. Confira a internet.")
        } finally {
            conn.disconnect()
        }
    }

    /** Sugere um nome curto para um pacote, olhando algumas figurinhas. Rede: fora da thread principal. */
    fun suggestName(key: String, model: String, images: List<ByteArray>): String? {
        if (images.isEmpty()) return null
        val parts = JSONArray().put(
            JSONObject().put(
                "text",
                "Estas figurinhas vão formar um pacote de WhatsApp de um brasileiro. " +
                    "Sugira um nome curto e divertido em português, com no máximo 4 palavras, sem emoji e sem aspas. " +
                    "Responda só o nome.",
            )
        )
        images.forEach { img ->
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(img, Base64.NO_WRAP)),
                )
            )
        }
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0.8))
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${model.trim()}:generateContent")
        val conn = url.openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key.trim())
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val partsArr = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts") ?: return null
            val sb = StringBuilder()
            for (i in 0 until partsArr.length()) sb.append(partsArr.optJSONObject(i)?.optString("text") ?: "")
            sb.toString().lineSequence().map { it.trim().trim('"', '*', '.') }.firstOrNull { it.isNotEmpty() }?.take(60)
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(response: String, n: Int, themes: List<String>): List<Item?> {
        val partsArr = JSONObject(response)
            .optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: return List(n) { null }
        val sb = StringBuilder()
        for (i in 0 until partsArr.length()) sb.append(partsArr.optJSONObject(i)?.optString("text") ?: "")
        val raw = sb.toString().trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        // Às vezes vem um array; às vezes um objeto com o array dentro.
        val arr = runCatching { JSONArray(raw) }.getOrNull()
            ?: runCatching {
                val o = JSONObject(raw)
                o.keys().asSequence().mapNotNull { o.optJSONArray(it) }.firstOrNull()
            }.getOrNull()
            ?: return List(n) { null }
        return List(n) { i ->
            val o = arr.optJSONObject(i) ?: return@List null
            val cat = o.optString("tema").ifEmpty { o.optString("categoria") }.trim()
            val tagsArr = o.optJSONArray("tags") ?: JSONArray()
            val tags = (0 until tagsArr.length()).map { fold(tagsArr.optString(it).trim()) }.filter { it.isNotEmpty() }
            Item(if (cat in themes) cat else "", tags)
        }
    }
}
