package br.com.achafigurinha.data

import java.text.Normalizer

private val MARKS = Regex("\\p{Mn}+")

/** Minúsculas e sem acento: "Parabéns" -> "parabens". Usado na busca e nas regras. */
fun fold(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")

data class Sticker(
    val id: String,
    val uri: String,
    val modified: Long,
    val processed: Boolean = false,
    val text: String = "",
    val tags: List<String> = emptyList(),
    val category: String = Categories.OTHER,
    val favorite: Boolean = false,
    val useCount: Int = 0,
    val lastUsed: Long = 0L,
    val hidden: Boolean = false,
    /** "Impressão digital" da imagem, para achar figurinhas parecidas. */
    val hash: Long = 0L,
    val hashed: Boolean = false,
    /** O usuário corrigiu tema ou tags: a IA não mexe mais nesta. */
    val userEdited: Boolean = false,
    /** Já passou pelo Gemini. */
    val cloud: Boolean = false,
    /** Cópia repetida de outra figurinha (mesma imagem e mesmo texto): fica escondida. */
    val dup: Boolean = false,
) {
    /** Aparece nas listas? (não oculta e não repetida) */
    val shown: Boolean get() = !hidden && !dup

    /** Chave que identifica figurinhas iguais; nula se ainda não dá para saber. */
    val dupKey: String? get() = if (hashed && hash != 0L) "$hash|${fold(text).trim()}" else null

    /** Tudo o que a busca olha, já sem acento. */
    val searchBlob: String by lazy { fold("$text ${tags.joinToString(" ")} $category") }
}

object Categories {
    const val LAUGH = "Risada"
    const val GREET = "Bom dia e boa noite"
    const val LOVE = "Amor"
    const val FAITH = "Amém e fé"
    const val BDAY = "Aniversário"
    const val SOCCER = "Futebol"
    const val MOCK = "Deboche e ironia"
    const val REACT = "Reações"
    const val PHRASES = "Frases"
    const val ANIMALS = "Animais"
    const val FOOD = "Comida"
    const val PEOPLE = "Pessoas e memes"
    const val OTHER = "Outras"

    val ALL = listOf(LAUGH, GREET, LOVE, FAITH, BDAY, SOCCER, MOCK, REACT, PHRASES, ANIMALS, FOOD, PEOPLE, OTHER)
}
