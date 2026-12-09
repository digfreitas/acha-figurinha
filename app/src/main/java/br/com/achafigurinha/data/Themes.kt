package br.com.achafigurinha.data

import android.content.Context
import org.json.JSONArray

/**
 * Temas além dos 13 fixos: os criados pelo usuário ("+ Novo tema") e os criados
 * sozinhos pelo agrupamento automático. Guardados nas preferências do app.
 */
object Themes {
    private const val PREFS = "acha"
    private const val KEY_CUSTOM = "themes_custom"
    private const val KEY_AUTO = "themes_auto"

    private fun read(context: Context, key: String): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun write(context: Context, key: String, list: List<String>) {
        val a = JSONArray()
        list.distinct().forEach { a.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, a.toString()).apply()
    }

    fun custom(context: Context) = read(context, KEY_CUSTOM)
    fun auto(context: Context) = read(context, KEY_AUTO)

    /** Todos os temas, na ordem do menu: fixos, criados, automáticos e "Outras" por último. */
    fun all(context: Context): List<String> {
        val fixed = Categories.ALL.filter { it != Categories.OTHER }
        val extra = (custom(context) + auto(context)).filter { it !in Categories.ALL }
        return (fixed + extra + Categories.OTHER).distinct()
    }

    fun isFixed(name: String) = name in Categories.ALL

    fun addCustom(context: Context, name: String) {
        write(context, KEY_CUSTOM, custom(context) + name)
        write(context, KEY_AUTO, auto(context) - name) // virou do usuário
    }

    fun setAuto(context: Context, names: List<String>) = write(context, KEY_AUTO, names)

    fun rename(context: Context, old: String, new: String) {
        write(context, KEY_CUSTOM, custom(context).map { if (it == old) new else it })
        write(context, KEY_AUTO, auto(context).map { if (it == old) new else it })
    }

    fun remove(context: Context, name: String) {
        write(context, KEY_CUSTOM, custom(context) - name)
        write(context, KEY_AUTO, auto(context) - name)
    }

    // ---------- Agrupamento automático (sem Gemini) ----------

    /** Palavras que não servem para nome de grupo. */
    val STOPWORDS = setOf(
        "que", "com", "uma", "um", "pra", "para", "por", "dos", "das", "nos", "nas", "nao", "sim", "voce", "vc",
        "ele", "ela", "eles", "elas", "meu", "minha", "seu", "sua", "isso", "esse", "essa", "este", "esta",
        "mais", "muito", "mas", "tem", "ter", "tao", "ate", "quando", "como", "quem", "aqui", "ali", "agora",
        "the", "and", "you", "for", "kkk", "kkkk", "risada", "rindo", "saudacao", "bom dia", "amor", "carinho",
        "fe", "amem", "deus", "aniversario", "parabens", "futebol", "reacao", "deboche", "ironia", "bicho",
        "animal", "comida", "meme", "pet", "vou", "vai", "foi", "ser", "estou", "esta", "sou", "eu", "tu",
    )

    private val PRETTY = mapOf(
        "bebe" to "Bebê", "passaro" to "Pássaro", "crianca" to "Criança", "oculos" to "Óculos", "balao" to "Balão",
        "chapeu" to "Chapéu", "mao" to "Mão", "cafe" to "Café", "ceu" to "Céu", "leao" to "Leão",
        "coracao" to "Coração", "pinguim" to "Pinguim", "por do sol" to "Pôr do sol", "diversao" to "Diversão",
    )

    /** "cachorro" -> "Cachorro", "bebe" -> "Bebê". */
    fun prettyName(tag: String): String =
        PRETTY[tag] ?: tag.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}
