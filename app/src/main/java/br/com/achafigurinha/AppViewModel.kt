package br.com.achafigurinha

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.achafigurinha.data.Classifier
import br.com.achafigurinha.data.Importer
import br.com.achafigurinha.data.Share
import br.com.achafigurinha.data.Sticker
import br.com.achafigurinha.data.StickerStore
import br.com.achafigurinha.data.fold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val CHIP_ALL = "Todas"
const val CHIP_FAV = "Favoritas"

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("acha", Context.MODE_PRIVATE)
    private val store = StickerStore(app)
    private val classifier by lazy { Classifier(app) }
    private var processJob: Job? = null

    val stickers: StateFlow<List<Sticker>> = store.stickers

    var treeUri: Uri? by mutableStateOf(savedTree())
        private set
    var loaded by mutableStateOf(false)
        private set
    var scanning by mutableStateOf(false)
        private set
    var showImporting by mutableStateOf(false)
    var query by mutableStateOf("")
    var chip by mutableStateOf(CHIP_ALL)
    var editMode by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch {
            store.load()
            loaded = true
            if (treeUri != null) rescan()
        }
    }

    /** Só vale se o Android ainda guarda a permissão da pasta. */
    private fun savedTree(): Uri? {
        val saved = prefs.getString("tree", null)?.let { Uri.parse(it) } ?: return null
        val ok = getApplication<Application>().contentResolver.persistedUriPermissions
            .any { it.uri == saved && it.isReadPermission }
        return if (ok) saved else null
    }

    fun onFolderPicked(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver
                .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefs.edit().putString("tree", uri.toString()).apply()
        treeUri = uri
        showImporting = true
        rescan()
    }

    /** Procura figurinhas novas na pasta e manda as que faltam para a IA. */
    fun rescan() {
        val tree = treeUri ?: return
        viewModelScope.launch {
            scanning = true
            val found = withContext(Dispatchers.IO) {
                runCatching { Importer.scan(getApplication(), tree) }.getOrNull()
            }
            scanning = false
            if (found == null) {
                message = "Não consegui ler a pasta. Escolha a pasta de novo em Ajustes."
                return@launch
            }
            if (found.isEmpty()) {
                message = "Nenhuma figurinha nessa pasta. Confira se escolheu a pasta \"WhatsApp Stickers\"."
            }
            store.update { old ->
                val byId = old.associateBy { it.id }
                found.map { f -> byId[f.id] ?: Sticker(f.id, f.uri.toString(), f.modified) }
            }
            store.save()
            startProcessing()
        }
    }

    private fun startProcessing() {
        if (processJob?.isActive == true) return
        processJob = viewModelScope.launch(Dispatchers.Default) {
            val pending = store.stickers.value.filter { !it.processed }.map { it.id to it.uri }
            var n = 0
            for ((id, uri) in pending) {
                if (!isActive) break
                val result = runCatching { classifier.classify(Uri.parse(uri)) }.getOrNull()
                store.updateOne(id) {
                    if (it.processed) it
                    else if (result == null) it.copy(processed = true)
                    else it.copy(processed = true, text = result.text, tags = result.tags, category = result.category)
                }
                n++
                if (n % 25 == 0) store.save()
            }
            store.save()
        }
    }

    fun filter(list: List<Sticker>): List<Sticker> {
        val tokens = fold(query).split(' ').filter { it.isNotBlank() }
        var r = list
        if (tokens.isNotEmpty()) r = r.filter { s -> tokens.all { s.searchBlob.contains(it) } }
        r = when (chip) {
            CHIP_ALL -> r
            CHIP_FAV -> r.filter { it.favorite }
            else -> r.filter { it.category == chip }
        }
        return r.sortedWith(
            compareByDescending<Sticker> { it.lastUsed }
                .thenByDescending { it.favorite }
                .thenByDescending { it.modified }
        )
    }

    fun send(context: Context, s: Sticker) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) { Share.prepare(context, Uri.parse(s.uri)) }
            if (uri == null) {
                message = "Não consegui abrir essa figurinha."
                return@launch
            }
            try {
                Share.launch(context, uri)
            } catch (e: Exception) {
                message = "Não encontrei o WhatsApp neste celular."
                return@launch
            }
            store.updateOne(s.id) { it.copy(useCount = it.useCount + 1, lastUsed = System.currentTimeMillis()) }
            store.save()
        }
    }

    private fun edit(id: String, change: (Sticker) -> Sticker) {
        store.updateOne(id, change)
        viewModelScope.launch { store.save() }
    }

    fun toggleFavorite(id: String) = edit(id) { it.copy(favorite = !it.favorite) }
    fun hide(id: String) = edit(id) { it.copy(hidden = true) }
    fun setCategory(id: String, category: String) = edit(id) { it.copy(category = category) }
    fun removeTag(id: String, tag: String) = edit(id) { it.copy(tags = it.tags - tag) }

    fun addTag(id: String, raw: String) {
        val tag = fold(raw.trim())
        if (tag.isEmpty()) return
        edit(id) { if (tag in it.tags) it else it.copy(tags = it.tags + tag) }
    }

    fun unhideAll() {
        store.update { list -> list.map { if (it.hidden) it.copy(hidden = false) else it } }
        viewModelScope.launch { store.save() }
    }

    /** Apaga o que a IA fez (inclusive correções) e classifica tudo de novo. */
    fun reprocessAll() {
        processJob?.cancel()
        store.update { list ->
            list.map { it.copy(processed = false, text = "", tags = emptyList(), category = br.com.achafigurinha.data.Categories.OTHER) }
        }
        viewModelScope.launch {
            processJob?.join()
            store.save()
            startProcessing()
        }
    }
}
