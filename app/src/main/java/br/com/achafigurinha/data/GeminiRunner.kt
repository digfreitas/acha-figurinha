package br.com.achafigurinha.data

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.TimeUnit

/** Andamento do Gemini, visto pela tela e pelo trabalho em segundo plano. */
object GeminiStatus {
    val text = MutableStateFlow<String?>(null)
    val running = MutableStateFlow(false)
}

/**
 * O laço que manda lotes de figurinhas ao Gemini. Usado pelo app aberto e pelo trabalho
 * em segundo plano; um cadeado garante que só um rode por vez.
 */
class GeminiRunner(private val context: Context) {
    enum class Outcome { DONE, TIME_UP, LIMITED, BAD_KEY, ERROR, BUSY, NO_KEY }

    private val prefs = context.getSharedPreferences("acha", Context.MODE_PRIVATE)
    private val store = StickerStore.get(context)
    private val classifier by lazy { Classifier(context) }

    private fun cloudPriority(category: String) = when (category) {
        Categories.OTHER -> 0
        Categories.PEOPLE -> 1
        Categories.PHRASES -> 2
        Categories.REACT -> 3
        else -> 4
    }

    /** [deadline]: hora (ms) para parar sozinho; nulo = até acabar ou dar erro. */
    suspend fun run(deadline: Long? = null): Outcome {
        val key = prefs.getString("gemini_key", "")?.trim().orEmpty()
        val model = prefs.getString("gemini_model", Gemini.DEFAULT_MODEL)?.trim().orEmpty().ifEmpty { Gemini.DEFAULT_MODEL }
        if (key.isEmpty()) return Outcome.NO_KEY
        if (!lock.tryLock()) return Outcome.BUSY
        var waits = 0
        var errors = 0
        try {
            GeminiStatus.running.value = true
            GeminiStatus.text.value = "Analisando com o Gemini…"
            store.load()
            while (currentCoroutineContext().isActive) {
                if (deadline != null && System.currentTimeMillis() > deadline) return Outcome.TIME_UP
                val themes = Themes.all(context)
                val batch = store.stickers.value
                    .filter { it.processed && !it.cloud && it.shown && !it.userEdited }
                    .sortedBy { cloudPriority(it.category) }
                    .take(6)
                if (batch.isEmpty()) {
                    GeminiStatus.text.value = "Pronto! Todas foram analisadas pelo Gemini."
                    return Outcome.DONE
                }
                val images = batch.map { it to classifier.jpegForCloud(Uri.parse(it.uri)) }
                val unreadable = images.filter { it.second == null }.map { it.first.id }.toHashSet()
                val valid = images.filter { it.second != null }
                if (valid.isEmpty()) {
                    store.update { list -> list.map { if (it.id in unreadable) it.copy(cloud = true) else it } }
                    continue
                }
                when (val r = Gemini.classify(key, model, valid.map { it.second!! }, themes)) {
                    is Gemini.Result.Ok -> {
                        waits = 0
                        errors = 0
                        GeminiStatus.text.value = "Analisando com o Gemini…"
                        val byId = HashMap<String, Gemini.Item?>()
                        valid.forEachIndexed { i, (s, _) -> byId[s.id] = r.items.getOrNull(i) }
                        // As cópias repetidas recebem o mesmo resultado, sem gastar cota.
                        val byKey = HashMap<String, Gemini.Item?>()
                        valid.forEach { (s, _) -> s.dupKey?.let { k -> byKey[k] = byId[s.id] } }
                        store.update { list ->
                            list.map { s ->
                                val k = s.dupKey
                                when {
                                    s.id in unreadable -> s.copy(cloud = true)
                                    s.dup && !s.userEdited && k != null && byKey.containsKey(k) -> {
                                        val item = byKey[k]
                                        if (item == null) s.copy(cloud = true)
                                        else s.copy(
                                            cloud = true,
                                            category = item.category.ifEmpty { s.category },
                                            tags = (item.tags + s.tags).distinct().take(18),
                                        )
                                    }
                                    !byId.containsKey(s.id) || s.userEdited -> s
                                    else -> {
                                        val item = byId[s.id]
                                        if (item == null) s.copy(cloud = true)
                                        else s.copy(
                                            cloud = true,
                                            category = item.category.ifEmpty { s.category },
                                            tags = (item.tags + s.tags).distinct().take(18),
                                        )
                                    }
                                }
                            }
                        }
                        store.save()
                        delay(4_500) // abaixo do limite por minuto do plano grátis
                    }
                    is Gemini.Result.RateLimited -> {
                        waits++
                        if (waits > 3) {
                            GeminiStatus.text.value = "Limite grátis do Gemini atingido. Continua mais tarde; o limite renova todo dia."
                            return Outcome.LIMITED
                        }
                        GeminiStatus.text.value = "Esperando o limite do Gemini liberar…"
                        delay(65_000)
                    }
                    is Gemini.Result.BadKey -> {
                        GeminiStatus.text.value = "A chave não funcionou. Confira se colou a chave inteira."
                        return Outcome.BAD_KEY
                    }
                    is Gemini.Result.Error -> {
                        errors++
                        if (errors > 5) {
                            GeminiStatus.text.value = r.message + " Tente de novo mais tarde."
                            return Outcome.ERROR
                        }
                        GeminiStatus.text.value = "Tentando de novo ($errors/5): ${r.message}"
                        delay(10_000L * errors)
                    }
                }
            }
            return Outcome.TIME_UP
        } finally {
            GeminiStatus.running.value = false
            lock.unlock()
        }
    }

    companion object {
        private val lock = Mutex()
    }
}

/** Agenda o Gemini em segundo plano (opcional, ligado em Ajustes). */
object GeminiScheduler {
    private const val NAME = "gemini"

    fun enabled(context: Context) =
        context.getSharedPreferences("acha", Context.MODE_PRIVATE).getBoolean("gemini_bg", false)

    fun anyConditions(context: Context) =
        context.getSharedPreferences("acha", Context.MODE_PRIVATE).getBoolean("gemini_bg_any", false)

    /** [fromWorker]: quando o próprio trabalho agenda o próximo, entra na fila depois dele. */
    fun schedule(context: Context, delayMinutes: Long = 0, fromWorker: Boolean = false) {
        if (!enabled(context)) return
        val any = anyConditions(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (any) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .setRequiresCharging(!any)
            .build()
        val request = OneTimeWorkRequestBuilder<GeminiWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            NAME,
            if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}

/** Roda até ~9 minutos por vez (limite do Android) e agenda a continuação. */
class GeminiWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val outcome = GeminiRunner(applicationContext).run(deadline = System.currentTimeMillis() + 9 * 60_000L)
        when (outcome) {
            GeminiRunner.Outcome.TIME_UP -> GeminiScheduler.schedule(applicationContext, 0, fromWorker = true)
            GeminiRunner.Outcome.BUSY -> GeminiScheduler.schedule(applicationContext, 10, fromWorker = true)
            GeminiRunner.Outcome.ERROR -> GeminiScheduler.schedule(applicationContext, 15, fromWorker = true)
            GeminiRunner.Outcome.LIMITED -> GeminiScheduler.schedule(applicationContext, 60, fromWorker = true)
            else -> Unit // DONE, BAD_KEY, NO_KEY: para
        }
        return Result.success()
    }
}
