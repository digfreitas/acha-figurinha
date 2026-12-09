package br.com.achafigurinha.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Guarda a lista de figurinhas e o que a IA descobriu num arquivo JSON dentro do app. */
class StickerStore private constructor(context: Context) {
    private val file = File(context.filesDir, "stickers.json")
    private val saveLock = Mutex()
    private val loadLock = Mutex()
    @Volatile private var loaded = false

    companion object {
        @Volatile private var instance: StickerStore? = null

        /** Uma só lista para o app inteiro (tela e trabalho em segundo plano). */
        fun get(context: Context): StickerStore =
            instance ?: synchronized(this) {
                instance ?: StickerStore(context.applicationContext).also { instance = it }
            }
    }

    private val _stickers = MutableStateFlow<List<Sticker>>(emptyList())
    val stickers: StateFlow<List<Sticker>> = _stickers

    /** Lê do arquivo uma vez só; depois a lista em memória é a fonte. */
    suspend fun load(): Unit = withContext(Dispatchers.IO) {
        loadLock.withLock {
            if (loaded) return@withLock
            loaded = true
            if (!file.exists()) return@withLock
            runCatching {
                val arr = JSONArray(file.readText())
                val list = ArrayList<Sticker>(arr.length())
                for (i in 0 until arr.length()) list.add(fromJson(arr.getJSONObject(i)))
                _stickers.value = list
            }
        }
    }

    fun update(transform: (List<Sticker>) -> List<Sticker>) {
        _stickers.update(transform)
    }

    fun updateOne(id: String, change: (Sticker) -> Sticker) {
        _stickers.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    suspend fun save(): Unit = withContext(Dispatchers.IO) {
        saveLock.withLock {
            val arr = JSONArray()
            _stickers.value.forEach { arr.put(toJson(it)) }
            val tmp = File(file.parentFile, "stickers.json.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(file)
        }
    }

    private fun toJson(s: Sticker) = JSONObject().apply {
        put("id", s.id)
        put("uri", s.uri)
        put("modified", s.modified)
        put("processed", s.processed)
        put("text", s.text)
        put("tags", JSONArray(s.tags))
        put("category", s.category)
        put("favorite", s.favorite)
        put("useCount", s.useCount)
        put("lastUsed", s.lastUsed)
        put("hidden", s.hidden)
        put("hash", s.hash)
        put("hashed", s.hashed)
        put("userEdited", s.userEdited)
        put("cloud", s.cloud)
        put("dup", s.dup)
    }

    private fun fromJson(o: JSONObject): Sticker {
        val tagsArr = o.optJSONArray("tags") ?: JSONArray()
        val tags = (0 until tagsArr.length()).map { tagsArr.getString(it) }
        return Sticker(
            id = o.getString("id"),
            uri = o.getString("uri"),
            modified = o.optLong("modified"),
            processed = o.optBoolean("processed"),
            text = o.optString("text"),
            tags = tags,
            category = o.optString("category", Categories.OTHER),
            favorite = o.optBoolean("favorite"),
            useCount = o.optInt("useCount"),
            lastUsed = o.optLong("lastUsed"),
            hidden = o.optBoolean("hidden"),
            hash = o.optLong("hash"),
            hashed = o.optBoolean("hashed"),
            userEdited = o.optBoolean("userEdited"),
            cloud = o.optBoolean("cloud"),
            dup = o.optBoolean("dup"),
        )
    }
}
