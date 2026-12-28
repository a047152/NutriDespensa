package pt.umaia.nutridespensa.data

/**
 * Valores nutricionais por 100 g (ou 100 ml). É a base de referência usada em toda a app;
 * os rótulos que vêm "por porção" são convertidos no ecrã de confirmação.
 * Um campo a null significa "não lido / desconhecido".
 */
data class Nutrients(
    val kcal: Double? = null,
    val fat: Double? = null,
    val saturates: Double? = null,
    val carbs: Double? = null,
    val sugars: Double? = null,
    val fiber: Double? = null,
    val protein: Double? = null,
    val salt: Double? = null,
) {
    operator fun get(n: Nutrient): Double? = when (n) {
        Nutrient.KCAL -> kcal
        Nutrient.FAT -> fat
        Nutrient.SATURATES -> saturates
        Nutrient.CARBS -> carbs
        Nutrient.SUGARS -> sugars
        Nutrient.FIBER -> fiber
        Nutrient.PROTEIN -> protein
        Nutrient.SALT -> salt
    }

    fun with(n: Nutrient, v: Double?): Nutrients = when (n) {
        Nutrient.KCAL -> copy(kcal = v)
        Nutrient.FAT -> copy(fat = v)
        Nutrient.SATURATES -> copy(saturates = v)
        Nutrient.CARBS -> copy(carbs = v)
        Nutrient.SUGARS -> copy(sugars = v)
        Nutrient.FIBER -> copy(fiber = v)
        Nutrient.PROTEIN -> copy(protein = v)
        Nutrient.SALT -> copy(salt = v)
    }

    /** Valores para [grams] g, tratando desconhecidos como 0. */
    fun forGrams(grams: Double): Totals {
        val f = grams / 100.0
        return Totals(Nutrient.entries.associateWith { (this[it] ?: 0.0) * f })
    }

    fun toMap(): Map<String, Double?> = Nutrient.entries.associate { it.key to this[it] }

    companion object {
        fun fromMap(m: Map<*, *>?): Nutrients {
            if (m == null) return Nutrients()
            var n = Nutrients()
            for (e in Nutrient.entries) n = n.with(e, (m[e.key] as? Number)?.toDouble())
            return n
        }
    }
}

enum class Nutrient(val key: String, val label: String, val unit: String) {
    KCAL("kcal", "Energia", "kcal"),
    FAT("fat", "Gordura", "g"),
    SATURATES("saturates", "Saturados", "g"),
    CARBS("carbs", "Carboidratos", "g"),
    SUGARS("sugars", "Açúcares", "g"),
    FIBER("fiber", "Fibra", "g"),
    PROTEIN("protein", "Proteína", "g"),
    SALT("salt", "Sal", "g"),
}

/** Soma de nutrientes de um conjunto de alimentos (valores absolutos, não por 100 g). */
data class Totals(val values: Map<Nutrient, Double> = emptyMap()) {
    operator fun get(n: Nutrient): Double = values[n] ?: 0.0
    operator fun plus(o: Totals) = Totals(Nutrient.entries.associateWith { this[it] + o[it] })
    operator fun minus(o: Totals) = Totals(Nutrient.entries.associateWith { this[it] - o[it] })
}

enum class Sex { FEMALE, MALE }

enum class Activity(val label: String, val factor: Double) {
    SEDENTARY("Sedentário (pouco ou nenhum exercício)", 1.2),
    LIGHT("Ligeiro (1–3 dias/semana)", 1.375),
    MODERATE("Moderado (3–5 dias/semana)", 1.55),
    ACTIVE("Ativo (6–7 dias/semana)", 1.725),
    VERY_ACTIVE("Muito ativo (trabalho físico + treino)", 1.9),
}

enum class Goal(val label: String, val description: String) {
    LOSE("Perder peso", "Comes 15 % menos do que gastas"),
    MAINTAIN("Manter", "Comes o mesmo que gastas"),
    GAIN("Ganhar músculo", "Comes 10 % mais do que gastas, com mais proteína"),
}

data class Profile(
    val age: Int,
    val sex: Sex,
    val heightCm: Double,
    val weightKg: Double,
    val activity: Activity,
)

/** Metas diárias. Fibra é um mínimo e sal é um máximo; os restantes são alvos (±10 %). */
data class Targets(
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double = 25.0,
    val salt: Double = 5.0,
) {
    fun toMap() = mapOf(
        "kcal" to kcal, "protein" to protein, "carbs" to carbs,
        "fat" to fat, "fiber" to fiber, "salt" to salt,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): Targets? {
            if (m == null) return null
            fun d(k: String) = (m[k] as? Number)?.toDouble()
            return Targets(
                kcal = d("kcal") ?: return null,
                protein = d("protein") ?: return null,
                carbs = d("carbs") ?: return null,
                fat = d("fat") ?: return null,
                fiber = d("fiber") ?: 25.0,
                salt = d("salt") ?: 5.0,
            )
        }
    }
}

/** Documento users/{uid}. */
data class UserDoc(
    val profile: Profile? = null,
    val goal: Goal? = null,
    val targets: Targets? = null,
    val activeDietId: String? = null,
) {
    val onboarded get() = profile != null && goal != null && targets != null
}

/** Como o produto foi adicionado: foto do rótulo, código de barras (Open Food Facts), à mão ou tabela INSA. */
enum class Source(val addedText: String) {
    LABEL("Adicionado pela foto do rótulo"),
    OFF("Adicionado pelo código de barras"),
    MANUAL("Adicionado à mão"),
    INSA("Adicionado pela tabela INSA (valores genéricos)"),
}

enum class Stock(val label: String) { HAVE("Tenho"), TO_BUY("Por comprar") }

/** Produto da despensa: users/{uid}/products/{id}. País, fonte e unidade ficam guardados para escalar a outros países. */
data class Product(
    val id: String,
    val name: String,
    val brand: String? = null,
    val barcode: String? = null,
    val per100: Nutrients,
    val source: Source,
    val stock: Stock,
    val country: String = "PT",
    val unit: String = "100g",
    /** Conteúdo de uma embalagem, em [packageUnit] ("g" ou "ml"). Null = desconhecido. */
    val packageAmount: Double? = null,
    val packageUnit: String = "g",
    /** Quantas embalagens iguais (as que se tem, ou as que faltam se estiver “Por comprar”). */
    val quantity: Int = 1,
    /** Só para produtos “Tenho”: quantas embalagens se quer comprar além das que já há em casa. */
    val extraToBuy: Int = 0,
    /** Marcado na lista de compras. Só passa a “Tenho” com “Compras feitas”. */
    val inCart: Boolean = false,
    /** A pessoa escolheu quantas comprar. Marcar um alimento INSA na lista também o grava, mas não é escolher. */
    val unitsChosen: Boolean = false,
    val pendingSync: Boolean = false,
) {
    /** Embalagens por comprar, quer o produto já exista em casa ou não. */
    val unitsToBuy get() = if (stock == Stock.TO_BUY) quantity else extraToBuy
}

/** Alimento genérico da tabela de composição (empacotada na app). */
data class GenericFood(
    val id: String,
    val name: String,
    val category: String,
    val per100: Nutrients,
)

enum class ItemOrigin { PANTRY, INSA }

data class DietItem(
    val origin: ItemOrigin,
    val refId: String,
    val name: String,
    val grams: Double,
)

data class Meal(val name: String, val items: List<DietItem> = emptyList())

/** Um dia guardado com nome: users/{uid}/diets/{id}. */
data class Diet(
    val id: String,
    val name: String,
    val meals: List<Meal>,
    val updatedAt: Long = 0L,
    val pendingSync: Boolean = false,
) {
    val isEmpty get() = meals.all { it.items.isEmpty() }
    val allItems get() = meals.flatMap { it.items }

    /** Porque não dá para criar uma refeição com este nome (null = dá). */
    fun mealNameError(name: String): String? = when {
        name.isBlank() -> "Escreve um nome"
        name.trim().length > 30 -> "Usa até 30 letras"
        meals.any { it.name.equals(name.trim(), ignoreCase = true) } -> "Já tens esta refeição"
        else -> null
    }

    /** O mesmo ao mudar o nome da refeição [index]: pode ficar como estava. */
    fun mealNameError(name: String, index: Int): String? =
        copy(meals = meals.filterIndexed { i, _ -> i != index }).mealNameError(name)

    fun renameMeal(index: Int, name: String): Diet =
        if (mealNameError(name, index) != null) this else copy(meals = meals.mapIndexed { i, m -> if (i == index) m.copy(name = name.trim()) else m })

    fun addMeal(name: String): Diet =
        if (meals.size >= MAX_MEALS || mealNameError(name) != null) this else copy(meals = meals + Meal(name.trim()))

    /** Junta um alimento à refeição. Se já lá estiver, soma a quantidade em vez de o repetir. */
    fun addItem(mealIdx: Int, item: DietItem): Diet = copy(meals = meals.mapIndexed { i, m ->
        val at = m.items.indexOfFirst { it.origin == item.origin && it.refId == item.refId }
        when {
            i != mealIdx -> m
            at < 0 -> m.copy(items = m.items + item)
            else -> m.copy(items = m.items.mapIndexed { j, old -> if (j == at) old.copy(grams = old.grams + item.grams) else old })
        }
    })

    /** Tira a refeição e os alimentos dela. Uma dieta fica sempre com pelo menos uma refeição. */
    fun removeMeal(index: Int): Diet =
        if (meals.size <= 1 || index !in meals.indices) this else copy(meals = meals.filterIndexed { i, _ -> i != index })

    /** Leva a refeição de [from] para o lugar [to]; as outras chegam-se para lhe dar espaço. */
    fun moveMeal(from: Int, to: Int): Diet =
        if (from == to || from !in meals.indices || to !in meals.indices) this
        else copy(meals = meals.toMutableList().apply { add(to, removeAt(from)) })

    fun restoreMeal(index: Int, meal: Meal): Diet = copy(meals = meals.toMutableList().apply { add(index.coerceIn(0, size), meal) })

    /** Volta a pôr um alimento na refeição de onde saiu. Procura-a pelo nome, porque entretanto pode ter mudado de lugar. */
    fun restoreItem(mealName: String, mealIdx: Int, itemIdx: Int, item: DietItem): Diet {
        val at = meals.indexOfFirst { it.name == mealName }.takeIf { it >= 0 } ?: mealIdx
        return copy(meals = meals.mapIndexed { i, m ->
            if (i != at) m else m.copy(items = m.items.toMutableList().apply { add(itemIdx.coerceIn(0, size), item) })
        })
    }

    companion object {
        /** Limite também nas regras do Firestore. */
        const val MAX_MEALS = 10
        val DEFAULT_MEALS = listOf("Pequeno-almoço", "Almoço", "Lanche", "Jantar")
        fun empty(id: String, name: String) = Diet(id, name, DEFAULT_MEALS.map { Meal(it) })
    }
}

/** Item acrescentado à mão na lista de compras: users/{uid}/shopping/{id}. */
data class ManualShoppingItem(val id: String, val name: String, val checked: Boolean)
