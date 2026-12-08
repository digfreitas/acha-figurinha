package br.com.achafigurinha.data

data class Classification(val text: String, val tags: List<String>, val category: String)

/**
 * Transforma o que a IA leu (texto da figurinha + rótulos da imagem) em tema e tags.
 * Para ajustar a classificação, é aqui que se mexe.
 */
object Rules {
    // O texto já chega sem acento e em minúsculas.
    private val textRules: List<Pair<String, Regex>> = listOf(
        Categories.LAUGH to Regex("""k{3,}|(ha){2,}|(he){3,}|(rs){2,}|(hu[ae]){2,}|\blol\b|rindo|morri|kakak"""),
        Categories.GREET to Regex("""bo[ma]\s*(dia|tarde|noite)|dorme bem|sextou|boa semana|bom fim de semana|bom domingo"""),
        Categories.FAITH to Regex("""\bamem\b|\bdeus\b|jesus|gloria|\bsenhor\b|abencoad|oracao|aleluia|igreja|biblia|orando|\bfe\b"""),
        Categories.BDAY to Regex("""parabens|aniversario|\bniver"""),
        Categories.LOVE to Regex("""te amo|\bamor|saudade|beij|\bbjs?\b|coracao|\blind[ao]\b|\bfof[ao]|\bcrush"""),
        Categories.SOCCER to Regex("""\bgo+l+\b|futebol|flamengo|mengao|corinthians|palmeiras|vasco|sao paulo|gremio|cruzeiro|atletico|botafogo|fluminense|\bsantos\b|sampaio"""),
        Categories.MOCK to Regex("""deboch|ironi|\baham\b|\bsei sei\b|\bta bom ne\b"""),
        Categories.REACT to Regex("""\baf+s?\b|\boxe\b|\boxi\b|\beita\b|\bvish|\bue+\b|\bserio\b|\bnossa\b|\bok\b|\bsim\b|\bnao\b|obrigad|valeu|\btmj\b|\boi+\b|tchau|triste|chorand|raiva|medo|socorro|\bpare\b|\bpronto\b|\bblz\b|vergonha|cansad|preguica"""),
    )

    private val labelRules: List<Pair<String, Set<String>>> = listOf(
        Categories.ANIMALS to setOf(
            "Cat", "Dog", "Bird", "Pet", "Animal", "Bear", "Horse", "Fish", "Rabbit", "Duck",
            "Monkey", "Penguin", "Frog", "Butterfly", "Insect", "Turtle", "Cattle", "Sheep",
            "Lion", "Tiger", "Squirrel", "Shark", "Dinosaur",
        ),
        Categories.SOCCER to setOf("Soccer", "Football", "Sports", "Team", "Stadium", "Jersey"),
        Categories.BDAY to setOf("Cake", "Balloon", "Party", "Birthday", "Candle"),
        Categories.FOOD to setOf(
            "Food", "Pizza", "Fruit", "Coffee", "Dessert", "Bread", "Pasta", "Meal", "Drink",
            "Juice", "Cookie", "Hamburger", "Sushi", "Chocolate", "Ice cream", "Cuisine", "Vegetable",
        ),
        Categories.PEOPLE to setOf(
            "Smile", "Selfie", "Person", "Beard", "Hair", "Eyelash", "Child", "Baby", "Cool",
            "Fun", "Laugh", "Hand", "Glasses", "Hat", "Moustache",
        ),
    )

    private val labelPt = mapOf(
        "Cat" to "gato", "Dog" to "cachorro", "Bird" to "passaro", "Fish" to "peixe",
        "Horse" to "cavalo", "Bear" to "urso", "Butterfly" to "borboleta", "Duck" to "pato",
        "Penguin" to "pinguim", "Monkey" to "macaco", "Rabbit" to "coelho", "Frog" to "sapo",
        "Insect" to "inseto", "Turtle" to "tartaruga", "Lion" to "leao", "Dinosaur" to "dinossauro",
        "Smile" to "sorriso", "Laugh" to "risada", "Selfie" to "selfie", "Baby" to "bebe",
        "Child" to "crianca", "Hand" to "mao", "Glasses" to "oculos", "Hat" to "chapeu",
        "Food" to "comida", "Pizza" to "pizza", "Cake" to "bolo", "Coffee" to "cafe",
        "Fruit" to "fruta", "Dessert" to "doce", "Drink" to "bebida", "Chocolate" to "chocolate",
        "Balloon" to "balao", "Party" to "festa", "Flower" to "flor", "Sky" to "ceu",
        "Sunset" to "por do sol", "Moon" to "lua", "Star" to "estrela", "Soccer" to "futebol",
        "Sports" to "esporte", "Car" to "carro", "Toy" to "brinquedo", "Cartoon" to "desenho",
        "Heart" to "coracao", "Fun" to "diversao",
    )

    private val categoryTags = mapOf(
        Categories.LAUGH to listOf("risada", "rindo", "kkk"),
        Categories.GREET to listOf("bom dia", "saudacao"),
        Categories.LOVE to listOf("amor", "carinho"),
        Categories.FAITH to listOf("fe", "amem", "deus"),
        Categories.BDAY to listOf("aniversario", "parabens"),
        Categories.SOCCER to listOf("futebol"),
        Categories.REACT to listOf("reacao"),
        Categories.MOCK to listOf("deboche", "ironia"),
        Categories.ANIMALS to listOf("bicho", "animal"),
        Categories.FOOD to listOf("comida"),
        Categories.PEOPLE to listOf("meme"),
    )

    private val WORD = Regex("""\p{L}{2,}""")
    private val SPACES = Regex("""\s+""")

    fun classify(rawText: String, labels: List<String>): Classification {
        val text = rawText.replace(SPACES, " ").trim()
        val folded = fold(text)

        val category = textRules.firstOrNull { it.second.containsMatchIn(folded) }?.first
            ?: labelRules.firstOrNull { (_, set) -> labels.any { it in set } }?.first
            ?: if (folded.count { it.isLetter() } >= 4) Categories.PHRASES else Categories.OTHER

        val tags = LinkedHashSet<String>()
        WORD.findAll(folded).take(10).forEach { tags.add(it.value) }
        labels.mapNotNull { labelPt[it] }.forEach { tags.add(it) }
        categoryTags[category]?.forEach { tags.add(it) }

        return Classification(text, tags.take(14), category)
    }
}
