package br.com.achafigurinha.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Pacotes de figurinhas no formato oficial do WhatsApp.
 * É o único jeito de a figurinha chegar como figurinha (e não como foto).
 * Regras do WhatsApp: até 10 pacotes por app, 3 a 30 figurinhas por pacote,
 * 512x512 WebP (parada até 100 KB, animada até 500 KB), ícone 96x96 PNG.
 */
object WaPacks {
    const val PUBLISHER = "Acha Figurinha"
    const val QUICK = "rapido"
    const val QUICK_ANIM = "rapido_animado"
    const val MAX_PACKS = 10
    const val MAX_STICKERS = 30
    const val MIN_STICKERS = 3

    fun authority(context: Context) = "${context.packageName}.stickercontentprovider"
    fun isQuick(id: String) = id == QUICK || id == QUICK_ANIM

    fun emojiFor(category: String) = when (category) {
        Categories.LAUGH -> "😂"
        Categories.GREET -> "☀️"
        Categories.LOVE -> "❤️"
        Categories.FAITH -> "🙏"
        Categories.BDAY -> "🎂"
        Categories.SOCCER -> "⚽"
        Categories.MOCK -> "😏"
        Categories.REACT -> "😮"
        Categories.PHRASES -> "💬"
        Categories.ANIMALS -> "🐶"
        Categories.FOOD -> "🍕"
        Categories.PEOPLE -> "😎"
        else -> "🙂"
    }
}

data class PackSticker(val stickerId: String, val file: String, val emoji: String)

data class Pack(
    val id: String,
    val name: String,
    val animated: Boolean,
    val stickers: List<PackSticker>,
    val tray: String,
    val version: Int,
    val createdAt: Long,
)

/** Guarda os pacotes num JSON. Lido também pelo provedor que o WhatsApp consulta. */
object PackStore {
    private val lock = Any()

    fun dir(context: Context) = File(context.filesDir, "wa").apply { mkdirs() }
    fun filesDir(context: Context) = File(dir(context), "files").apply { mkdirs() }
    private fun file(context: Context) = File(dir(context), "packs.json")

    fun load(context: Context): List<Pack> = synchronized(lock) {
        val f = file(context)
        if (!f.exists()) return@synchronized emptyList()
        runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val st = o.getJSONArray("stickers")
                Pack(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    animated = o.optBoolean("animated"),
                    stickers = (0 until st.length()).map { j ->
                        val s = st.getJSONObject(j)
                        PackSticker(s.getString("stickerId"), s.getString("file"), s.optString("emoji", "🙂"))
                    },
                    tray = o.getString("tray"),
                    version = o.optInt("version", 1),
                    createdAt = o.optLong("createdAt"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, packs: List<Pack>) = synchronized(lock) {
        val arr = JSONArray()
        packs.forEach { p ->
            val st = JSONArray()
            p.stickers.forEach { s ->
                st.put(JSONObject().put("stickerId", s.stickerId).put("file", s.file).put("emoji", s.emoji))
            }
            arr.put(
                JSONObject().put("id", p.id).put("name", p.name).put("animated", p.animated)
                    .put("stickers", st).put("tray", p.tray).put("version", p.version).put("createdAt", p.createdAt)
            )
        }
        val tmp = File(dir(context), "packs.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file(context))
    }
}

/** Prepara os arquivos e monta os pacotes. Tudo aqui roda fora da thread principal. */
class PackManager(private val context: Context) {
    data class Prepared(val file: String, val animated: Boolean)

    sealed class Outcome {
        data class Ok(val pack: Pack, val dropped: Int = 0) : Outcome()
        data class Fail(val message: String) : Outcome()
    }

    fun packs(): List<Pack> = PackStore.load(context)

    /** Lê só o cabeçalho do WebP para saber se é animada. */
    fun isAnimated(uri: Uri): Boolean = try {
        context.contentResolver.openInputStream(uri)?.use { s ->
            val h = ByteArray(21)
            var n = 0
            while (n < 21) {
                val r = s.read(h, n, 21 - n)
                if (r < 0) break
                n += r
            }
            n >= 21 && String(h, 12, 4, Charsets.US_ASCII) == "VP8X" && (h[20].toInt() and 0x02) != 0
        } ?: false
    } catch (e: Exception) {
        false
    }

    /** Copia/converte a figurinha para o padrão do WhatsApp (uma vez só; depois reaproveita). */
    fun prepare(s: Sticker): Prepared? {
        val uri = Uri.parse(s.uri)
        val key = sha1(s.id)
        val dir = PackStore.filesDir(context)
        if (isAnimated(uri)) {
            val f = File(dir, "a_$key.webp")
            if (f.exists()) return Prepared(f.name, true)
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes != null && bytes.size <= 500_000 && canvasIs512(bytes)) {
                f.writeBytes(bytes)
                return Prepared(f.name, true)
            }
            // Animada fora do padrão: entra como parada (primeiro quadro).
        }
        val f = File(dir, "s_$key.webp")
        if (f.exists()) return Prepared(f.name, false)
        val bytes = encodeStatic(uri) ?: return null
        f.writeBytes(bytes)
        return Prepared(f.name, false)
    }

    /** Põe a figurinha no topo do pacote rápido (um de paradas, outro de animadas). */
    fun pushToQuick(s: Sticker, fillers: List<Sticker>): Outcome {
        val p = prepare(s) ?: return Outcome.Fail("Não consegui preparar essa figurinha para o WhatsApp.")
        val packId = if (p.animated) WaPacks.QUICK_ANIM else WaPacks.QUICK
        val all = PackStore.load(context).toMutableList()
        val old = all.firstOrNull { it.id == packId }
        if (old == null && all.size >= WaPacks.MAX_PACKS) {
            return Outcome.Fail("O WhatsApp aceita no máximo 10 pacotes por app. Apague um pacote seu em Pacotes.")
        }
        val list = mutableListOf(PackSticker(s.id, p.file, WaPacks.emojiFor(s.category)))
        old?.stickers?.filter { it.stickerId != s.id }?.let { list.addAll(it) }
        // O WhatsApp exige pelo menos 3: completa com outras do mesmo tipo.
        var tried = 0
        for (c in fillers) {
            if (list.size >= WaPacks.MIN_STICKERS || tried > 300) break
            if (list.any { it.stickerId == c.id }) continue
            tried++
            val cp = prepare(c) ?: continue
            if (cp.animated == p.animated) list.add(PackSticker(c.id, cp.file, WaPacks.emojiFor(c.category)))
        }
        if (list.size < WaPacks.MIN_STICKERS) {
            return Outcome.Fail("O WhatsApp pede pelo menos 3 figurinhas ${if (p.animated) "animadas" else "paradas"} num pacote, e não achei outras.")
        }
        val stickers = list.take(WaPacks.MAX_STICKERS)
        val pack = Pack(
            id = packId,
            name = if (p.animated) "Acha Figurinha · animadas" else "Acha Figurinha",
            animated = p.animated,
            stickers = stickers,
            tray = makeTray(packId, stickers.first().file),
            version = (old?.version ?: 0) + 1,
            createdAt = old?.createdAt ?: System.currentTimeMillis(),
        )
        val idx = all.indexOfFirst { it.id == packId }
        if (idx >= 0) all[idx] = pack else all.add(0, pack)
        PackStore.save(context, all)
        return Outcome.Ok(pack)
    }

    /** Pacote montado pelo usuário: cria um novo ([existingId] nulo) ou atualiza um existente. */
    fun saveCustom(existingId: String?, name: String, chosen: List<Sticker>): Outcome {
        val all = PackStore.load(context).toMutableList()
        val old = existingId?.let { id -> all.firstOrNull { it.id == id } }
        if (existingId != null && old == null) return Outcome.Fail("Esse pacote não existe mais.")
        if (old == null && all.size >= WaPacks.MAX_PACKS) {
            return Outcome.Fail("O WhatsApp aceita no máximo 10 pacotes por app. Apague um antes de criar outro.")
        }
        val prepared = chosen.take(WaPacks.MAX_STICKERS).mapNotNull { s -> prepare(s)?.let { s to it } }
        if (prepared.isEmpty()) return Outcome.Fail("Não consegui preparar as figurinhas.")
        // Um pacote que já existe não muda de tipo (paradas ou animadas).
        val animated = old?.animated ?: (prepared.count { it.second.animated } * 2 > prepared.size)
        val keep = prepared.filter { it.second.animated == animated }
        if (keep.size < WaPacks.MIN_STICKERS) {
            return Outcome.Fail("O pacote precisa de pelo menos 3 figurinhas do mesmo tipo (paradas ou animadas).")
        }
        val id = old?.id ?: ("p" + System.currentTimeMillis())
        val stickers = keep.map { (s, p) -> PackSticker(s.id, p.file, WaPacks.emojiFor(s.category)) }
        val pack = Pack(
            id = id,
            name = name.trim().take(128).ifEmpty { old?.name ?: "Meu pacote" },
            animated = animated,
            stickers = stickers,
            tray = makeTray(id, stickers.first().file),
            version = (old?.version ?: 0) + 1, // nova versão: o WhatsApp recarrega o pacote
            createdAt = old?.createdAt ?: System.currentTimeMillis(),
        )
        val idx = all.indexOfFirst { it.id == id }
        if (idx >= 0) all[idx] = pack else all.add(pack)
        PackStore.save(context, all)
        return Outcome.Ok(pack, dropped = chosen.size - keep.size)
    }

    fun delete(packId: String) {
        PackStore.save(context, PackStore.load(context).filter { it.id != packId })
    }

    /** Pergunta ao WhatsApp (normal ou Business) se o pacote já foi adicionado. */
    fun isAdded(packId: String): Boolean {
        for (auth in listOf("com.whatsapp.provider.sticker_whitelist_check", "com.whatsapp.w4b.provider.sticker_whitelist_check")) {
            val uri = Uri.Builder().scheme("content").authority(auth).appendPath("is_whitelisted")
                .appendQueryParameter("authority", WaPacks.authority(context))
                .appendQueryParameter("identifier", packId).build()
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val i = c.getColumnIndex("result")
                        if (i >= 0 && c.getInt(i) == 1) return true
                    }
                }
            } catch (e: Exception) {
                // WhatsApp ausente ou antigo
            }
        }
        return false
    }

    fun whatsappPackage(): String? = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull {
        runCatching { context.packageManager.getPackageInfo(it, 0) }.isSuccess
    }

    fun addIntent(pack: Pack): Intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
        putExtra("sticker_pack_id", pack.id)
        putExtra("sticker_pack_authority", WaPacks.authority(context))
        putExtra("sticker_pack_name", pack.name)
        whatsappPackage()?.let { setPackage(it) }
    }

    fun openWhatsAppIntent(): Intent? = whatsappPackage()?.let { context.packageManager.getLaunchIntentForPackage(it) }

    fun fileUri(name: String): Uri = Uri.fromFile(File(PackStore.filesDir(context), name))

    // ---------- imagens ----------

    private fun canvasIs512(b: ByteArray): Boolean {
        if (b.size < 30) return false
        val w = 1 + ((b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or ((b[26].toInt() and 0xFF) shl 16))
        val h = 1 + ((b[27].toInt() and 0xFF) or ((b[28].toInt() and 0xFF) shl 8) or ((b[29].toInt() and 0xFF) shl 16))
        return w == 512 && h == 512
    }

    private fun decode(source: () -> ImageDecoder.Source, fallback: () -> Bitmap?): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(source()) { d, _, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
        } else {
            fallback()
        }
    } catch (e: Exception) {
        null
    }

    private fun square(src: Bitmap, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val scale = minOf(size.toFloat() / src.width, size.toFloat() / src.height)
        val w = src.width * scale
        val h = src.height * scale
        val dst = RectF((size - w) / 2f, (size - h) / 2f, (size + w) / 2f, (size + h) / 2f)
        Canvas(out).drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun encodeStatic(uri: Uri): ByteArray? {
        val src = decode(
            { ImageDecoder.createSource(context.contentResolver, uri) },
            { context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } },
        ) ?: return null
        val sq = square(src, 512)
        src.recycle()
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        var quality = 90
        var bytes = ByteArray(0)
        while (true) {
            val out = ByteArrayOutputStream()
            sq.compress(format, quality, out)
            bytes = out.toByteArray()
            if (bytes.size <= 100_000 || quality <= 30) break
            quality -= 15
        }
        sq.recycle()
        return if (bytes.size <= 100_000) bytes else null
    }

    private fun makeTray(packId: String, fromFile: String): String {
        val f = File(PackStore.filesDir(context), fromFile)
        val name = "tray_$packId.png"
        val bmp = decode({ ImageDecoder.createSource(f) }, { BitmapFactory.decodeFile(f.path) }) ?: return name
        val t = square(bmp, 96)
        bmp.recycle()
        FileOutputStream(File(PackStore.filesDir(context), name)).use { t.compress(Bitmap.CompressFormat.PNG, 100, it) }
        t.recycle()
        return name
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
