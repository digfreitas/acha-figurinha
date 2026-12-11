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
import br.com.achafigurinha.data.Analysis
import br.com.achafigurinha.data.Categories
import br.com.achafigurinha.data.Classification
import br.com.achafigurinha.data.Classifier
import br.com.achafigurinha.data.Gemini
import br.com.achafigurinha.data.GeminiRunner
import br.com.achafigurinha.data.GeminiScheduler
import br.com.achafigurinha.data.GeminiStatus
import br.com.achafigurinha.data.Themes
import br.com.achafigurinha.data.Importer
import br.com.achafigurinha.data.Pack
import br.com.achafigurinha.data.PackManager
import br.com.achafigurinha.data.WaPacks
import br.com.achafigurinha.data.Share
import br.com.achafigurinha.data.Sticker
import br.com.achafigurinha.data.StickerStore
import br.com.achafigurinha.data.fold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

const val CHIP_ALL = "Todas"
const val CHIP_FAV = "Favoritas"

/** Algo que a tela precisa abrir: o WhatsApp, ou o pedido de adicionar um pacote. */
class LaunchRequest(val intent: Intent, val addPackId: String? = null)

/** "Achei N parecidas, aplicar nelas também?" */
class BulkSuggestion(
    val title: String,
    val ids: List<String>,
    val previews: List<String>,
    val apply: (Sticker) -> Sticker,
)

private val WORDS = Regex("[^\\p{L}\\p{N}]+")
private val STOP = setOf("que", "com", "uma", "pra", "para", "por", "dos", "das", "nos", "nas", "the", "and")
private const val SIMILAR_MAX_DISTANCE = 10

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("acha", Context.MODE_PRIVATE)
    private val store = StickerStore.get(app)
    private val classifier by lazy { Classifier(app) }
    private var processJob: Job? = null
    private var geminiJob: Job? = null

    /** Regras que o app aprendeu com as correções: texto da figurinha -> tema. */
    private val learned = ConcurrentHashMap<String, String>()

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
    var bulk by mutableStateOf<BulkSuggestion?>(null)
    // Pacotes do WhatsApp
    private val packs by lazy { PackManager(app) }
    var packList by mutableStateOf<List<Pack>>(emptyList())
        private set
    var packsAdded by mutableStateOf<Set<String>>(emptySet())
        private set
    var launchRequest by mutableStateOf<LaunchRequest?>(null)
    var preparing by mutableStateOf(false)
        private set
    var quickHint by mutableStateOf(false)
        private set
    private var pendingOpen: Intent? = null
    var building by mutableStateOf(false)
        private set
    var selection by mutableStateOf<List<String>>(emptyList())
        private set
    var selectionAnimated by mutableStateOf<Boolean?>(null)
        private set
    var namingWithAi by mutableStateOf(false)
        private set
    /** Pacote sendo editado (nulo = montando um novo). */
    var editingPack by mutableStateOf<Pack?>(null)
        private set

    /** Primeira vez: esperando o Google Play Services baixar a IA. */
    var preparingAi by mutableStateOf(false)
        private set

    /** Velocidade atual da classificação (figurinhas por minuto), 0 quando parada. */
    var ratePerMinute by mutableStateOf(0)
        private set

    var geminiKey by mutableStateOf(prefs.getString("gemini_key", "") ?: "")
        private set
    var geminiModel by mutableStateOf(prefs.getString("gemini_model", Gemini.DEFAULT_MODEL) ?: Gemini.DEFAULT_MODEL)
        private set
    /** Andamento do Gemini (vale também para o trabalho em segundo plano). */
    val geminiRunning: StateFlow<Boolean> = GeminiStatus.running
    val geminiStatus: StateFlow<String?> = GeminiStatus.text
    var geminiBackground by mutableStateOf(GeminiScheduler.enabled(app))
        private set
    var geminiAnyConditions by mutableStateOf(GeminiScheduler.anyConditions(app))
        private set

    /** Todos os temas (fixos, criados por você e automáticos), na ordem do menu. */
    var themes by mutableStateOf(Themes.all(app))
        private set
    var autoThemes by mutableStateOf(Themes.auto(app))
        private set
    var grouping by mutableStateOf(false)
        private set

    init {
        loadLearned()
        refreshPacks()
        viewModelScope.launch {
            store.load()
            loaded = true
            if (treeUri != null) rescan()
        }
        if (geminiBackground && geminiKey.isNotBlank()) GeminiScheduler.schedule(app)
    }

    // ---------- Pasta e importação ----------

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

    // ---------- IA local ----------

    private fun startProcessing() {
        if (processJob?.isActive == true) return
        processJob = viewModelScope.launch(Dispatchers.Default) {
            // 1) Classifica as novas: mais recentes primeiro, vários núcleos ao mesmo tempo,
            //    e figurinhas repetidas reaproveitam a análise da primeira.
            val pending = store.stickers.value.filter { !it.processed }
                .sortedByDescending { it.modified }
                .map { it.id to it.uri }
            if (pending.isNotEmpty() && !waitForModels()) return@launch
            if (pending.isNotEmpty()) {
                val queue = Channel<Pair<String, String>>(Channel.UNLIMITED)
                pending.forEach { queue.trySend(it) }
                queue.close()

                val known = ConcurrentHashMap<Long, Classification>()
                store.stickers.value.forEach { s ->
                    if (s.processed && s.hashed) known[s.hash] = Classification(s.text, s.tags, s.category)
                }
                val results = ConcurrentHashMap<String, Analysis>()
                val failed = ConcurrentHashMap<String, Boolean>()
                val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                val pool = List(workers) { Classifier(getApplication()) }
                val startedAt = System.currentTimeMillis()
                var doneHere = 0

                val jobs = pool.map { clf ->
                    launch {
                        for ((id, uri) in queue) {
                            try {
                                results[id] = clf.analyze(Uri.parse(uri), known)
                            } catch (e: Classifier.ModelsNotReady) {
                                // A IA sumiu no meio (raro): fica para a próxima vez que o app abrir.
                            } catch (e: Throwable) {
                                failed[id] = true
                            }
                        }
                    }
                }
                var flushes = 0
                while (jobs.any { it.isActive }) {
                    delay(1_500)
                    doneHere += flushAnalyses(results, failed)
                    val minutes = (System.currentTimeMillis() - startedAt) / 60_000.0
                    if (minutes > 0.1) ratePerMinute = (doneHere / minutes).toInt()
                    if (++flushes % 10 == 0) store.save()
                }
                flushAnalyses(results, failed)
                pool.forEach { it.close() }
                ratePerMinute = 0
                store.save()
            }

            // 2) Figurinhas classificadas pela versão antiga ainda não têm impressão digital.
            val unhashed = store.stickers.value.filter { it.processed && !it.hashed }.map { it.id to it.uri }
            val hashes = HashMap<String, Long?>()
            for ((id, uri) in unhashed) {
                if (!isActive) break
                hashes[id] = runCatching { classifier.hash(Uri.parse(uri)) }.getOrNull()
                if (hashes.size >= 100) flushHashes(hashes)
            }
            flushHashes(hashes)
            markDuplicates()
            store.save()

            // 3) Primeira vez com tudo classificado: cria os grupos automáticos.
            if (isActive && !prefs.getBoolean("auto_grouped", false) &&
                store.stickers.value.isNotEmpty() && store.stickers.value.all { it.processed }
            ) {
                prefs.edit().putBoolean("auto_grouped", true).apply()
                val n = groupNow()
                if (n > 0) message = "Criei $n grupos novos a partir das suas figurinhas. Veja em \"Ver todos os temas\", na busca."
            }
        }
    }

    /**
     * Na primeira vez, o Google Play Services baixa os modelos da IA (precisa de internet).
     * Espera até chegarem, mostrando "Preparando a IA" na faixa. Devolve false se desistiu.
     */
    private suspend fun waitForModels(): Boolean {
        if (runCatching { classifier.ready() }.getOrDefault(true)) return true
        preparingAi = true
        try {
            repeat(240) { // até ~20 minutos
                delay(5_000)
                if (runCatching { classifier.ready() }.getOrDefault(true)) return true
            }
        } finally {
            preparingAi = false
        }
        message = "Não consegui baixar a IA do Google. Confira a internet e abra o app de novo."
        return false
    }

    /** Aplica na lista o que os núcleos já terminaram. Devolve quantas entraram. */
    private fun flushAnalyses(results: MutableMap<String, Analysis>, failed: MutableMap<String, Boolean>): Int {
        if (results.isEmpty() && failed.isEmpty()) return 0
        val batch = HashMap(results)
        batch.keys.forEach { results.remove(it) }
        val bad = HashSet(failed.keys)
        bad.forEach { failed.remove(it) }
        store.update { list ->
            list.map { s ->
                if (s.processed) return@map s
                if (s.id in bad) return@map s.copy(processed = true)
                val a = batch[s.id] ?: return@map s
                val c = a.classification
                val category = learned[fold(c.text).trim()] ?: c.category
                s.copy(
                    processed = true, text = c.text, tags = c.tags, category = category,
                    hash = a.hash, hashed = true,
                )
            }
        }
        return batch.size + bad.size
    }

    private fun flushHashes(buffer: MutableMap<String, Long?>) {
        if (buffer.isEmpty()) return
        val batch = HashMap(buffer)
        buffer.clear()
        store.update { list ->
            list.map { s ->
                if (s.hashed || !batch.containsKey(s.id)) s
                else s.copy(hash = batch[s.id] ?: 0L, hashed = batch[s.id] != null)
            }
        }
    }

    // ---------- Busca ----------

    private fun tokens(q: String) = fold(q).split(WORDS).filter { it.isNotBlank() }

    /**
     * Mostra primeiro as que batem com todas as palavras; depois as que batem com parte delas.
     * Assim dá para achar e, ao enviar, o app aprende a palavra que faltava.
     */
    fun filter(list: List<Sticker>): List<Sticker> {
        val r = when (chip) {
            CHIP_ALL -> list
            CHIP_FAV -> list.filter { it.favorite }
            else -> list.filter { it.category == chip }
        }
        val recent = compareByDescending<Sticker> { it.lastUsed }
            .thenByDescending { it.favorite }
            .thenByDescending { it.modified }
        val t = tokens(query)
        if (t.isEmpty()) return r.sortedWith(recent)
        val scored = r.mapNotNull { s ->
            val n = t.count { s.searchBlob.contains(it) }
            if (n == 0) null else s to n
        }
        return scored.sortedWith(compareByDescending<Pair<Sticker, Int>> { it.second }.thenBy(recent) { it.first })
            .map { it.first }
    }

    // ---------- Enviar ----------

    private fun learnFromSend(s: Sticker) {
        // Aprendizado silencioso: a palavra buscada vira tag da figurinha enviada.
        val learnedWords = tokens(query).filter { it.length >= 3 && it !in STOP && !s.searchBlob.contains(it) }
        store.updateOne(s.id) {
            it.copy(
                useCount = it.useCount + 1,
                lastUsed = System.currentTimeMillis(),
                tags = (it.tags + learnedWords).distinct(),
            )
        }
        viewModelScope.launch { store.save() }
    }

    /**
     * Jeito principal: a figurinha vai para o topo do pacote "Acha Figurinha" no WhatsApp
     * e chega como figurinha de verdade.
     */
    fun sendAsSticker(s: Sticker) {
        if (preparing) return
        viewModelScope.launch {
            preparing = true
            val fillers = store.stickers.value
                .filter { it.shown && it.id != s.id }
                .sortedWith(compareByDescending<Sticker> { it.lastUsed }.thenByDescending { it.useCount }.thenByDescending { it.modified })
            val outcome = withContext(Dispatchers.IO) { packs.pushToQuick(s, fillers) }
            if (outcome is PackManager.Outcome.Fail) {
                preparing = false
                message = outcome.message
                return@launch
            }
            val pack = (outcome as PackManager.Outcome.Ok).pack
            val added = withContext(Dispatchers.IO) { packs.isAdded(pack.id) }
            preparing = false
            learnFromSend(s)
            refreshPacks()
            if (!added) {
                launchRequest = LaunchRequest(packs.addIntent(pack), addPackId = pack.id)
                return@launch
            }
            val open = packs.openWhatsAppIntent()
            if (open == null) {
                message = "Não encontrei o WhatsApp neste celular."
                return@launch
            }
            if (!prefs.getBoolean("quick_hint", false)) {
                prefs.edit().putBoolean("quick_hint", true).apply()
                quickHint = true
                pendingOpen = open
            } else {
                launchRequest = LaunchRequest(open)
            }
        }
    }

    /** Depois de ler a dica da primeira vez, abre o WhatsApp. */
    fun dismissQuickHint() {
        quickHint = false
        pendingOpen?.let { launchRequest = LaunchRequest(it) }
        pendingOpen = null
    }

    /** Resposta do WhatsApp ao "Adicionar pacote". */
    fun onAddResult(packId: String, ok: Boolean, validationError: String?) {
        viewModelScope.launch {
            val added = ok || withContext(Dispatchers.IO) { packs.isAdded(packId) }
            refreshPacks()
            message = when {
                added && WaPacks.isQuick(packId) ->
                    "Pacote \"Acha Figurinha\" adicionado! Agora, a cada toque, a figurinha vai para o começo desse pacote. No WhatsApp, abra a conversa e toque no ícone de figurinhas."
                added -> "Pacote adicionado ao WhatsApp! Ele aparece na bandeja de figurinhas."
                validationError != null -> "O WhatsApp recusou o pacote: $validationError"
                else -> null
            }
        }
    }

    fun refreshPacks() {
        viewModelScope.launch {
            val (list, addedIds) = withContext(Dispatchers.IO) {
                val l = packs.packs()
                l to l.filter { packs.isAdded(it.id) }.map { it.id }.toSet()
            }
            packList = list
            packsAdded = addedIds
        }
    }

    fun addPack(pack: Pack) {
        launchRequest = LaunchRequest(packs.addIntent(pack), addPackId = pack.id)
    }

    fun deletePack(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { packs.delete(id) }
            refreshPacks()
        }
    }

    fun packFileUri(name: String): Uri = packs.fileUri(name)

    // ---------- Montar pacote ----------

    fun startBuilding() {
        editingPack = null
        selection = emptyList()
        selectionAnimated = null
        building = true
    }

    /** Abre um pacote já criado para tirar/pôr figurinhas e trocar o nome. */
    fun startEditing(pack: Pack) {
        val existing = store.stickers.value.map { it.id }.toHashSet()
        editingPack = pack
        selection = pack.stickers.map { it.stickerId }.filter { it in existing }
        selectionAnimated = pack.animated
        building = true
    }

    fun cancelBuilding() {
        building = false
        editingPack = null
        selection = emptyList()
        selectionAnimated = null
    }

    fun toggleSelect(s: Sticker) {
        if (s.id in selection) {
            selection = selection - s.id
            if (selection.isEmpty() && editingPack == null) selectionAnimated = null
            return
        }
        if (selection.size >= WaPacks.MAX_STICKERS) {
            message = "O WhatsApp aceita no máximo 30 figurinhas por pacote."
            return
        }
        viewModelScope.launch {
            val anim = withContext(Dispatchers.IO) { packs.isAnimated(Uri.parse(s.uri)) }
            val locked = selectionAnimated
            if (locked != null && anim != locked) {
                message = if (locked) "Este pacote é de figurinhas animadas. O WhatsApp não mistura paradas e animadas no mesmo pacote."
                else "Este pacote é de figurinhas paradas. O WhatsApp não mistura paradas e animadas no mesmo pacote."
                return@launch
            }
            if (s.id !in selection && selection.size < WaPacks.MAX_STICKERS) {
                selection = selection + s.id
                selectionAnimated = anim
            }
        }
    }

    /** Completa a seleção com as primeiras da lista que está na tela (mesmo tipo). */
    fun selectFirst(list: List<Sticker>) {
        viewModelScope.launch {
            val current = selection.toMutableList()
            var locked = selectionAnimated
            withContext(Dispatchers.IO) {
                for (s in list) {
                    if (current.size >= WaPacks.MAX_STICKERS) break
                    if (s.id in current) continue
                    val anim = packs.isAnimated(Uri.parse(s.uri))
                    if (locked == null) locked = anim
                    if (anim == locked) current.add(s.id)
                }
            }
            selection = current
            selectionAnimated = locked
        }
    }

    /** Nome sugerido: o tema que domina; com o Gemini, um nome mais criativo. */
    fun suggestPackName(onName: (String) -> Unit) {
        editingPack?.let {
            onName(it.name)
            return
        }
        val chosen = store.stickers.value.filter { it.id in selection }
        val top = chosen.groupingBy { it.category }.eachCount().maxByOrNull { it.value }
        val local = if (top != null && top.value * 10 >= chosen.size * 6) top.key
        else "Meu pacote ${packList.count { !WaPacks.isQuick(it.id) } + 1}"
        onName(local)
        if (geminiKey.isBlank() || chosen.isEmpty()) return
        val key = geminiKey
        val model = geminiModel
        viewModelScope.launch {
            namingWithAi = true
            val name = withContext(Dispatchers.IO) {
                val imgs = chosen.take(6).mapNotNull { classifier.jpegForCloud(Uri.parse(it.uri)) }
                Gemini.suggestName(key, model, imgs)
            }
            namingWithAi = false
            if (!name.isNullOrBlank()) onName(name)
        }
    }

    fun createPack(name: String) {
        val chosen = selection.mapNotNull { id -> store.stickers.value.firstOrNull { it.id == id } }
        val editingId = editingPack?.id
        viewModelScope.launch {
            preparing = true
            val outcome = withContext(Dispatchers.IO) { packs.saveCustom(editingId, name, chosen) }
            val alreadyAdded = outcome is PackManager.Outcome.Ok &&
                withContext(Dispatchers.IO) { packs.isAdded(outcome.pack.id) }
            preparing = false
            when (outcome) {
                is PackManager.Outcome.Fail -> message = outcome.message
                is PackManager.Outcome.Ok -> {
                    cancelBuilding()
                    refreshPacks()
                    val dropped = if (outcome.dropped > 0) {
                        " ${outcome.dropped} figurinha(s) ficaram de fora por não estarem no padrão do WhatsApp."
                    } else ""
                    if (alreadyAdded) {
                        message = "Pacote \"${outcome.pack.name}\" atualizado. O WhatsApp mostra as mudanças na bandeja de figurinhas.$dropped"
                    } else {
                        if (dropped.isNotEmpty()) message = dropped.trim()
                        launchRequest = LaunchRequest(packs.addIntent(outcome.pack), addPackId = outcome.pack.id)
                    }
                }
            }
        }
    }

    /**
     * Copia a figurinha (no formato de figurinha do WhatsApp) e abre o WhatsApp: na conversa,
     * é só segurar no campo de mensagem e tocar em Colar. Evita o pacote rápido, que o WhatsApp
     * às vezes só mostra depois de "Atualizar pacote".
     */
    fun copyToPaste(context: Context, s: Sticker) {
        viewModelScope.launch {
            val clip = withContext(Dispatchers.IO) { Share.clipFor(context, s) }
            if (clip == null) {
                message = "Não consegui preparar essa figurinha."
                return@launch
            }
            Share.toClipboard(context, clip)
            learnFromSend(s)
            message = "Copiada! Na conversa, segure no campo de mensagem e toque em Colar."
            packs.openWhatsAppIntent()?.let { runCatching { context.startActivity(it) } }
        }
    }

    /** Manda o arquivo pelo "compartilhar": chega como foto. */
    fun sendAsPhoto(context: Context, s: Sticker) {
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
            learnFromSend(s)
        }
    }

    // ---------- Correções e aprendizado ----------

    private fun find(id: String) = store.stickers.value.firstOrNull { it.id == id }

    /** Muda a figurinha e as cópias repetidas dela (que ficam escondidas). */
    private fun edit(id: String, change: (Sticker) -> Sticker) {
        val key = find(id)?.dupKey
        store.update { list -> list.map { if (it.id == id || (key != null && it.dup && it.dupKey == key)) change(it) else it } }
        viewModelScope.launch { store.save() }
    }

    /**
     * Marca as repetidas: mesma imagem (impressão digital idêntica) e mesmo texto.
     * Fica visível a mais usada / favorita / corrigida; as outras são escondidas.
     */
    private fun markDuplicates(): Int {
        var count = 0
        store.update { list ->
            val best = compareByDescending<Sticker> { it.hidden.not() }
                .thenByDescending { it.userEdited }
                .thenByDescending { it.favorite }
                .thenByDescending { it.useCount }
                .thenByDescending { it.lastUsed }
                .thenByDescending { it.modified }
            val dups = HashSet<String>()
            list.filter { it.dupKey != null }.groupBy { it.dupKey!! }.values.forEach { g ->
                if (g.size > 1) g.sortedWith(best).drop(1).forEach { dups.add(it.id) }
            }
            count = dups.size
            list.map { val d = it.id in dups; if (it.dup != d) it.copy(dup = d) else it }
        }
        return count
    }

    /** Parecidas pela imagem (impressão digital) ou pelo mesmo texto escrito. */
    private fun similarTo(s: Sticker): List<Sticker> {
        val text = fold(s.text).trim()
        val useText = text.count { it.isLetter() } >= 4
        return store.stickers.value.filter { o ->
            o.id != s.id && o.shown && (
                (s.hashed && o.hashed && Classifier.distance(s.hash, o.hash) <= SIMILAR_MAX_DISTANCE) ||
                    (useText && fold(o.text).trim() == text)
                )
        }
    }

    private fun suggest(title: String, candidates: List<Sticker>, apply: (Sticker) -> Sticker) {
        if (candidates.isEmpty()) return
        bulk = BulkSuggestion(title, candidates.map { it.id }, candidates.take(8).map { it.uri }, apply)
    }

    fun setCategory(id: String, category: String) {
        val s = find(id) ?: return
        edit(id) { it.copy(category = category, userEdited = true) }
        val text = fold(s.text).trim()
        if (text.count { it.isLetter() } >= 4) {
            learned[text] = category
            saveLearned()
        }
        suggest("Mudar para \"$category\"", similarTo(s).filter { it.category != category }) {
            it.copy(category = category, userEdited = true)
        }
    }

    fun addTag(id: String, raw: String) {
        val tag = fold(raw.trim())
        if (tag.isEmpty()) return
        val s = find(id) ?: return
        edit(id) { if (tag in it.tags) it else it.copy(tags = it.tags + tag, userEdited = true) }
        suggest("Adicionar a tag \"$tag\"", similarTo(s).filter { tag !in it.tags }) {
            if (tag in it.tags) it else it.copy(tags = it.tags + tag, userEdited = true)
        }
    }

    fun removeTag(id: String, tag: String) = edit(id) { it.copy(tags = it.tags - tag, userEdited = true) }

    fun applyBulk() {
        val b = bulk ?: return
        val ids = b.ids.toHashSet()
        store.update { list -> list.map { if (it.id in ids) b.apply(it) else it } }
        bulk = null
        viewModelScope.launch { store.save() }
    }

    fun toggleFavorite(id: String) = edit(id) { it.copy(favorite = !it.favorite) }
    fun hide(id: String) = edit(id) { it.copy(hidden = true) }

    fun unhideAll() {
        store.update { list -> list.map { if (it.hidden) it.copy(hidden = false) else it } }
        viewModelScope.launch { store.save() }
    }

    /** Apaga o que a IA fez (inclusive correções) e classifica tudo de novo. */
    fun reprocessAll() {
        processJob?.cancel()
        geminiJob?.cancel()
        learned.clear()
        saveLearned()
        store.update { list ->
            list.map {
                it.copy(
                    processed = false, text = "", tags = emptyList(), category = Categories.OTHER,
                    userEdited = false, cloud = false,
                )
            }
        }
        viewModelScope.launch {
            processJob?.join()
            store.save()
            startProcessing()
        }
    }

    private fun loadLearned() {
        val json = prefs.getString("learned", null) ?: return
        runCatching {
            val o = JSONObject(json)
            o.keys().forEach { k -> learned[k] = o.getString(k) }
        }
    }

    private fun saveLearned() {
        val o = JSONObject()
        learned.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("learned", o.toString()).apply()
    }

    // ---------- Gemini (opcional) ----------

    fun saveGemini(key: String, model: String) {
        geminiKey = key.trim()
        geminiModel = model.trim().ifEmpty { Gemini.DEFAULT_MODEL }
        prefs.edit().putString("gemini_key", geminiKey).putString("gemini_model", geminiModel).apply()
        GeminiStatus.text.value =
            if (geminiKey.isEmpty()) "Chave apagada. Tudo volta a rodar só no celular." else "Chave salva."
        if (geminiKey.isEmpty()) GeminiScheduler.cancel(getApplication())
        else if (geminiBackground) GeminiScheduler.schedule(getApplication())
    }

    /** Liga/desliga o Gemini em segundo plano. */
    fun changeGeminiBackground(on: Boolean) {
        geminiBackground = on
        prefs.edit().putBoolean("gemini_bg", on).apply()
        if (on && geminiKey.isNotBlank()) {
            GeminiScheduler.schedule(getApplication())
            GeminiStatus.text.value = if (geminiAnyConditions) "Vai continuar em segundo plano."
            else "Vai continuar em segundo plano quando o celular estiver carregando e no Wi‑Fi."
        } else {
            GeminiScheduler.cancel(getApplication())
        }
    }

    /** Liberar para rodar também sem carregador e nos dados móveis. */
    fun changeGeminiAnyConditions(on: Boolean) {
        geminiAnyConditions = on
        prefs.edit().putBoolean("gemini_bg_any", on).apply()
        if (geminiBackground && geminiKey.isNotBlank()) GeminiScheduler.schedule(getApplication())
    }

    fun stopGemini() {
        geminiJob?.cancel()
        GeminiScheduler.cancel(getApplication())
        GeminiStatus.text.value = "Pausado. Toque em Melhorar para continuar."
    }

    /** Roda agora, com o app aberto. Se o segundo plano estiver ligado, ele continua depois. */
    fun startGemini() {
        if (geminiKey.isBlank() || geminiJob?.isActive == true) return
        geminiJob = viewModelScope.launch(Dispatchers.IO) {
            val outcome = GeminiRunner(getApplication()).run()
            if (outcome == GeminiRunner.Outcome.BUSY) {
                GeminiStatus.text.value = "O Gemini já está rodando em segundo plano."
            }
            if (geminiBackground && outcome != GeminiRunner.Outcome.DONE && outcome != GeminiRunner.Outcome.BAD_KEY) {
                GeminiScheduler.schedule(getApplication(), delayMinutes = if (outcome == GeminiRunner.Outcome.LIMITED) 60 else 5)
            }
        }
    }

    // ---------- Temas ----------

    private fun refreshThemes() {
        themes = Themes.all(getApplication())
        autoThemes = Themes.auto(getApplication())
    }

    /** Cria um tema novo. Devolve o nome final, ou nulo se não deu. */
    fun createTheme(raw: String): String? {
        val name = raw.trim().replace(Regex("\\s+"), " ").take(40)
        if (name.isEmpty()) return null
        val existing = themes.firstOrNull { fold(it) == fold(name) }
        if (existing != null) return existing
        Themes.addCustom(getApplication(), name)
        refreshThemes()
        return name
    }

    fun renameTheme(old: String, raw: String) {
        val new = raw.trim().replace(Regex("\\s+"), " ").take(40)
        if (new.isEmpty() || new == old || Themes.isFixed(old)) return
        if (themes.any { it != old && fold(it) == fold(new) }) {
            message = "Já existe um tema chamado \"$new\"."
            return
        }
        Themes.rename(getApplication(), old, new)
        store.update { list -> list.map { if (it.category == old) it.copy(category = new) else it } }
        learned.entries.forEach { if (it.value == old) learned[it.key] = new }
        saveLearned()
        if (chip == old) chip = new
        refreshThemes()
        viewModelScope.launch { store.save() }
    }

    /** Apaga o tema; as figurinhas dele voltam para "Outras". */
    fun deleteTheme(name: String) {
        if (Themes.isFixed(name)) return
        Themes.remove(getApplication(), name)
        store.update { list -> list.map { if (it.category == name) it.copy(category = Categories.OTHER) else it } }
        learned.entries.removeAll { it.value == name }
        saveLearned()
        if (chip == name) chip = CHIP_ALL
        refreshThemes()
        viewModelScope.launch { store.save() }
    }

    /** Botão "Agrupar de novo". */
    fun regroup() {
        if (grouping) return
        viewModelScope.launch(Dispatchers.Default) {
            val n = groupNow()
            message = if (n > 0) "Pronto: $n grupos automáticos." else "Não achei grupos grandes o bastante para criar."
        }
    }

    /**
     * Agrupamento automático, sem Gemini. Olha as figurinhas que caíram em temas genéricos
     * (Outras, Pessoas e memes, Frases) e as dos grupos automáticos anteriores:
     * 1) palavras que se repetem muito (texto lido e o que a IA viu: "cachorro", "bebe"...)
     * 2) imagens muito parecidas entre si (variações da mesma figurinha)
     * Não mexe nas que você corrigiu.
     */
    private suspend fun groupNow(): Int {
        grouping = true
        try {
            val ctx = getApplication<Application>()
            val oldAuto = Themes.auto(ctx).toSet()
            val generic = setOf(Categories.OTHER, Categories.PEOPLE, Categories.PHRASES) + oldAuto
            val all = store.stickers.value
            val pool = all.filter { it.processed && it.shown && !it.userEdited && it.category in generic }
            if (pool.size < 20) return 0
            val taken = (Themes.all(ctx).toSet() - oldAuto).map { fold(it) }.toSet()

            // 1) Palavras frequentes
            val freq = HashMap<String, Int>()
            pool.forEach { s ->
                s.tags.asSequence()
                    .filter { it.length >= 3 && it !in Themes.STOPWORDS && it !in taken && !it.any(Char::isDigit) }
                    .toSet()
                    .forEach { freq[it] = (freq[it] ?: 0) + 1 }
            }
            val minSize = maxOf(12, pool.size / 250)
            val words = freq.entries.filter { it.value >= minSize }.sortedByDescending { it.value }.take(18).map { it.key }
            val rank = words.withIndex().associate { it.value to it.index }
            val assign = HashMap<String, String>() // id da figurinha -> nome do grupo
            pool.forEach { s ->
                val best = s.tags.mapNotNull { t -> rank[t]?.let { t to it } }.minByOrNull { it.second }?.first
                if (best != null) assign[s.id] = Themes.prettyName(best)
            }

            // 2) Imagens parecidas entre as que sobraram
            val rest = pool.filter { it.id !in assign && it.hashed }
            if (rest.size in 2..6000) {
                val parent = IntArray(rest.size) { it }
                fun root(i: Int): Int {
                    var x = i
                    while (parent[x] != x) {
                        parent[x] = parent[parent[x]]
                        x = parent[x]
                    }
                    return x
                }
                for (i in rest.indices) for (j in i + 1 until rest.size) {
                    if (Classifier.distance(rest[i].hash, rest[j].hash) <= 5) {
                        val a = root(i)
                        val b = root(j)
                        if (a != b) parent[a] = b
                    }
                }
                val clusters = rest.indices.groupBy { root(it) }.values.filter { it.size >= 8 }
                    .sortedByDescending { it.size }.take(10)
                var n = 0
                val usedNames = assign.values.toMutableSet()
                clusters.forEach { members ->
                    val tagCount = HashMap<String, Int>()
                    members.forEach { i ->
                        rest[i].tags.filter { it.length >= 3 && it !in Themes.STOPWORDS && it !in taken }
                            .forEach { tagCount[it] = (tagCount[it] ?: 0) + 1 }
                    }
                    var name = tagCount.entries.maxByOrNull { it.value }?.key?.let { Themes.prettyName(it) }
                    if (name == null || name in usedNames) name = "Parecidas ${++n}"
                    usedNames.add(name)
                    members.forEach { i -> assign[rest[i].id] = name }
                }
            }

            // Grupos muito pequenos não valem a pena
            val sizes = assign.values.groupingBy { it }.eachCount()
            val finalNames = sizes.filter { it.value >= 8 }.keys
            val newAuto = finalNames.toList().sortedByDescending { sizes[it] }
            val keyGroup = HashMap<String, String>()
            pool.forEach { s -> val k = s.dupKey; val g = assign[s.id]; if (k != null && g != null) keyGroup[k] = g }

            store.update { list ->
                list.map { s ->
                    when {
                        s.userEdited || s.hidden -> s
                        assign[s.id]?.let { it in finalNames } == true -> s.copy(category = assign[s.id]!!)
                        // Repetida acompanha o grupo da que aparece.
                        s.dup && s.dupKey != null && keyGroup[s.dupKey]?.let { it in finalNames } == true ->
                            s.copy(category = keyGroup[s.dupKey]!!)
                        // Estava num grupo automático antigo que não existe mais: volta para Outras.
                        s.category in oldAuto && s.category !in finalNames -> s.copy(category = Categories.OTHER)
                        else -> s
                    }
                }
            }
            Themes.setAuto(ctx, newAuto)
            withContext(Dispatchers.Main) { refreshThemes() }
            store.save()
            return newAuto.size
        } finally {
            grouping = false
        }
    }
}
