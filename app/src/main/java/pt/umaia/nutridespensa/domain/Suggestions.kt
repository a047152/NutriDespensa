package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.data.Totals
import kotlin.math.floor
import kotlin.math.roundToInt

enum class SuggestionType(val label: String) { ADD("Adicionar"), REPLACE("Substituir"), REMOVE("Remover") }

data class Suggestion(
    val type: SuggestionType,
    /** Texto principal, ex. "Atum ao natural · 80 g" ou "Fiambre → Peito de peru". */
    val title: String,
    /** Origem do alimento proposto, ex. "Da despensa", "Por comprar", "Tabela INSA". */
    val originLabel: String,
    /** Efeito nos nutrientes, ex. "+20 g proteína, +90 kcal". */
    val effect: String,
    /** Texto curto para a lista de alterações do ecrã 12. */
    val changeText: String,
    val result: Diet,
    /** Alimento proposto (null ao remover), para não sugerir o mesmo duas vezes. */
    val foodId: String? = null,
    /** Porque se propõe a troca, quando não é por causa das metas. Ex.: "Não tens Atum em casa · Almoço". */
    val reason: String? = null,
    /** Ao adicionar: refeição proposta para o alimento. A pessoa pode escolher outra ([inMeal]). */
    val mealIdx: Int? = null,
    /** Alimento da dieta que sai, para não haver duas propostas ao mesmo tempo para ele. */
    val replacedId: String? = null,
    /** Refeição do alimento que não há em casa, para o cartão. O nome dele já está no título. */
    val missingIn: String? = null,
) {
    /** A mesma sugestão de adicionar, mas com o alimento na refeição [index]. */
    fun inMeal(index: Int): Suggestion {
        val from = mealIdx ?: return this
        val item = result.meals[from].items.last()
        val without = result.copy(meals = result.meals.mapIndexed { i, m -> if (i == from) m.copy(items = m.items.dropLast(1)) else m })
        // Se a refeição já tiver este alimento, soma-se a quantidade.
        return copy(result = without.addItem(index, item), mealIdx = index, changeText = "$changeText · ${result.meals[index].name}")
    }

    /**
     * O número que mais interessa, para destacar, e os outros. É o nutriente que se quer corrigir;
     * na troca de um alimento que acabou, que não corrige nenhum, são as kcal.
     */
    fun effectParts(): Pair<String, List<String>> {
        val parts = effect.split(", ")
        val main = (if (reason != null) parts.firstOrNull { it.endsWith(" kcal") } else null) ?: parts.first()
        return main to (parts - main)
    }

    /** Identificador estável para "Ignorar". */
    val key get() = "$type|$title" + (reason?.let { "|$it" } ?: "")
}

/**
 * Motor de sugestões por regras simples, todo no telemóvel (sem IA).
 *
 * Regra 0 (sem stock): cada alimento da dieta que não há em casa é trocado pelo mais parecido nos
 * nutrientes ([Similarity]), primeiro na despensa e, se lá não houver nada parecido, na tabela genérica.
 * Vale também para os alimentos da tabela INSA que não há em casa.
 * Aparece sempre, mesmo com as metas cumpridas. Ao ignorar, vem a opção seguinte (até [MAX_OPTIONS]).
 *
 * Regra 1 (faltas): para cada nutriente em falta, da maior falta relativa para a menor,
 * escolhe o alimento com mais desse nutriente por kcal, primeiro na despensa ("Tenho"),
 * depois nos produtos "Por comprar" e por fim na tabela genérica. A quantidade cobre a
 * falta até ao limite de uma porção normal ([maxPortion]), contando com o que a dieta já tem desse
 * alimento, e é reduzida se fizer passar outra meta.
 *
 * Regra 2 (excessos): para cada nutriente em excesso, encontra o item que mais contribui e
 * propõe um substituto com pelo menos 30 % menos desse nutriente e energia parecida,
 * preferindo a mesma categoria da tabela e só depois a despensa. Se não houver, propõe remover o item.
 *
 * Regra 3 (energia a mais): propõe trocar os alimentos que dão mais kcal por outros com o mesmo papel no prato
 * ([Similarity.sameRole]) e menos calorias, da despensa ou da tabela genérica. Só se não houver nenhum propõe remover.
 *
 * As sugestões das regras 1, 2 e 3 nunca criam um excesso novo.
 */
class SuggestionEngine(private val catalog: FoodCatalog, private val targets: Targets) {

    /** [chosen]: alimentos que entraram agora por uma sugestão; não se propõe logo outra troca para eles. */
    fun suggest(diet: Diet, ignored: Set<String> = emptySet(), max: Int = 3, chosen: Set<Pair<ItemOrigin, String>> = emptySet()): List<Suggestion> {
        val checks = Analyzer.analyze(catalog.totals(diet), targets)
        val out = mutableListOf<Suggestion>()

        val deficits = checks.filter { it.status == Status.MISSING }
            .sortedWith(compareBy<NutrientCheck> { it.nutrient == Nutrient.KCAL }.thenByDescending { it.relative })
        val excesses = checks.filter { it.status == Status.EXCESS }.sortedByDescending { it.relative }

        // Intercala: maior excesso e maior falta primeiro, para mostrar os dois tipos.
        // A energia a mais vem antes de tudo, para a troca menos calórica aparecer sempre.
        val lighter = if (excesses.any { it.nutrient == Nutrient.KCAL }) lighterSwaps(diet, ignored) else emptyList()
        val order = buildList {
            val d = deficits.iterator(); val e = excesses.sortedByDescending { it.nutrient == Nutrient.KCAL }.iterator()
            while (d.hasNext() || e.hasNext()) {
                if (e.hasNext()) add(e.next())
                if (d.hasNext()) add(d.next())
            }
        }

        for (check in order) {
            if (out.size >= max) break
            val s = when {
                check.status == Status.MISSING -> forDeficit(diet, check, out.mapNotNull { it.foodId }.toSet())
                check.nutrient == Nutrient.KCAL && lighter.isNotEmpty() -> lighter.first()
                else -> forExcess(diet, check)
            }
            if (s != null && s.key !in ignored && out.none { it.title == s.title || (s.replacedId != null && it.replacedId == s.replacedId) }) out += s
        }
        // Se ainda houver lugar, mostra mais trocas menos calóricas, cada uma para outro alimento.
        for (s in lighter) {
            if (out.size >= max) break
            if (out.none { it.replacedId == s.replacedId || it.foodId == s.foodId }) out += s
        }
        // Um alimento INSA que já tem uma troca que corrige uma meta não precisa de outra só por não haver em casa.
        val swapped = out.filter { it.type == SuggestionType.REPLACE }.mapNotNull { it.replacedId }.toSet()
        return substitutes(diet, ignored) { (it.origin to it.refId) in chosen || it.refId in swapped } + out
    }

    // ---------- Regra 0: alimentos que não há em casa ----------

    /** Produto da despensa que acabou: só a regra 0 trata dele. Os alimentos INSA continuam a ter as regras das metas. */
    private fun ranOut(item: DietItem) = item.origin == ItemOrigin.PANTRY && catalog.isMissing(item)

    private fun substitutes(diet: Diet, ignored: Set<String>, skip: (DietItem) -> Boolean): List<Suggestion> =
        diet.meals.flatMapIndexed { mi, meal ->
            meal.items.mapIndexedNotNull { ii, item ->
                if (catalog.isMissing(item) && !skip(item)) options(diet, mi, ii).firstOrNull { it.key !in ignored } else null
            }
        }

    /**
     * Os alimentos mais parecidos para trocar um item, haja ou não em casa. O primeiro é o melhor.
     * Só entram produtos “Tenho” e a tabela genérica, e nunca o que já está na mesma refeição.
     */
    fun options(diet: Diet, mealIdx: Int, itemIdx: Int, max: Int = MAX_OPTIONS): List<Suggestion> {
        val item = diet.meals.getOrNull(mealIdx)?.items?.getOrNull(itemIdx) ?: return emptyList()
        val original = catalog.per100(item) ?: return emptyList()
        val meal = diet.meals[mealIdx]
        val inMeal = meal.items.map { it.origin to it.refId }.toSet()
        return candidates()
            .filter { it.priority != 1 && (it.origin to it.id) !in inMeal && it.id != catalog.product(item)?.id }
            .filter { it.origin == ItemOrigin.PANTRY || item.origin == ItemOrigin.INSA || !Similarity.sameFood(item.name, it.name) }
            .mapNotNull { c -> Similarity.match(original, item.grams, c.per100)?.let { c to it } }
            .filter { it.second.difference <= Similarity.MAX_DIFFERENCE }
            .sortedWith(compareBy({ it.first.priority }, { it.second.difference }))
            .take(max)
            .map { (c, m) ->
                val swap = "${catalog.listName(item)} ${fmt(item.grams)} ${catalog.unit(item)} → ${c.shown} ${fmt(m.grams)} ${c.unit}"
                Suggestion(
                    type = SuggestionType.REPLACE,
                    title = swap,
                    originLabel = c.label,
                    effect = differenceText(c.per100.forGrams(m.grams) - original.forGrams(item.grams)),
                    changeText = swap,
                    result = replaceAt(diet, mealIdx, itemIdx, DietItem(c.origin, c.id, c.name, m.grams)),
                    foodId = c.id,
                    reason = if (catalog.isMissing(item)) "Não tens ${catalog.listName(item)} em casa · ${meal.name}" else null,
                    missingIn = if (catalog.isMissing(item)) meal.name else null,
                )
            }
    }

    // ---------- Regra 1: faltas ----------

    private data class Candidate(val origin: ItemOrigin, val id: String, val name: String, val per100: Nutrients, val label: String, val priority: Int, val unit: String = "g", val shown: String = name)

    private fun candidates(): List<Candidate> {
        val pantry = catalog.products.values.map {
            val have = it.stock == Stock.HAVE
            Candidate(ItemOrigin.PANTRY, it.id, it.name, it.per100, if (have) "Da despensa" else "Por comprar", if (have) 0 else 1, it.packageUnit, it.displayName)
        }
        // Um alimento INSA que já é um produto aparece só uma vez, como produto.
        val generic = catalog.generic.values.filter { catalog.product(DietItem(ItemOrigin.INSA, it.id, it.name, 0.0)) == null }.map {
            Candidate(ItemOrigin.INSA, it.id, it.name, it.per100, "Tabela INSA", 2, shown = Search.displayName(it.name))
        }
        return pantry + generic
    }

    private fun forDeficit(diet: Diet, check: NutrientCheck, alreadySuggested: Set<String>): Suggestion? {
        val n = check.nutrient
        val missing = check.gap
        if (missing <= 0) return null
        val base = catalog.totals(diet)

        val options = candidates().filter { it.id !in alreadySuggested }.mapNotNull { c ->
            val per100 = c.per100[n] ?: return@mapNotNull null
            if (per100 <= 0) return@mapNotNull null
            val kcal = c.per100.kcal ?: 0.0
            // Densidade: nutriente por 100 kcal (para energia, kcal por 100 g).
            val density = if (n == Nutrient.KCAL) per100 else per100 / maxOf(kcal, 1.0) * 100
            // Uma porção por dia, no total: o que a dieta já tem deste alimento também conta.
            val portion = maxPortion(c.per100)
            val room = roundDown10(portion - diet.allItems.filter { (it.origin == c.origin && it.refId == c.id) || catalog.product(it)?.id == c.id }.sumOf { it.grams })
            val min = minOf(MIN_G, portion)
            if (room < min) return@mapNotNull null
            val wanted = roundDown10(missing / per100 * 100).coerceIn(min, room)
            val grams = fitWithoutNewExcess(base, c.per100, wanted, min) ?: return@mapNotNull null
            Triple(c, grams, density)
        }
        // Prioridade de origem primeiro (despensa > por comprar > tabela), depois densidade.
        val (c, grams, _) = options.sortedWith(
            compareBy<Triple<Candidate, Double, Double>> { it.first.priority }.thenByDescending { it.third }
        ).firstOrNull() ?: return null

        val item = DietItem(c.origin, c.id, c.name, grams)
        val mealIdx = diet.meals.indexOfFirst { it.name == "Lanche" }.takeIf { it >= 0 } ?: (diet.meals.size - 1)
        val result = diet.copy(meals = diet.meals.mapIndexed { i, m -> if (i == mealIdx) m.copy(items = m.items + item) else m })
        val delta = c.per100.forGrams(grams)
        return Suggestion(
            type = SuggestionType.ADD,
            title = "${c.shown} · ${fmt(grams)} ${c.unit}",
            originLabel = c.label,
            effect = effectText(delta, primary = n),
            changeText = "+ ${c.shown}, ${fmt(grams)} ${c.unit}" + if (c.priority == 1) " (por comprar)" else "",
            result = result,
            foodId = c.id,
            mealIdx = mealIdx,
        )
    }

    /** Reduz a quantidade até não criar excessos novos. Devolve null se ficar abaixo do mínimo. */
    private fun fitWithoutNewExcess(base: Totals, per100: Nutrients, startGrams: Double, min: Double): Double? {
        var g = startGrams
        while (g >= min) {
            val after = Analyzer.analyze(base + per100.forGrams(g), targets)
            val before = Analyzer.analyze(base, targets).associateBy { it.nutrient }
            val newExcess = after.any { it.status == Status.EXCESS && before[it.nutrient]?.status != Status.EXCESS }
            if (!newExcess) return g
            g -= 10
        }
        return null
    }

    // ---------- Regra 2: excessos ----------

    private fun forExcess(diet: Diet, check: NutrientCheck): Suggestion? {
        val n = check.nutrient
        val (worst, _) = Analyzer.contributors(diet, catalog, n, 1).firstOrNull() ?: return null
        val worst100 = catalog.per100(worst) ?: return null
        // Se não há em casa, a regra 0 já trata deste alimento.
        if (ranOut(worst)) return null
        // Na energia, as trocas já foram procuradas na regra 3; aqui só resta remover.
        val canReplace = n != Nutrient.KCAL
        val worstValue = worst100[n] ?: return null
        val (mealIdx, itemIdx) = locate(diet, worst) ?: return null
        val base = catalog.totals(diet) - catalog.totals(worst)
        val beforeStatus = Analyzer.analyze(catalog.totals(diet), targets).associateBy { it.nutrient }

        val category = if (worst.origin == ItemOrigin.INSA) catalog.generic[worst.refId]?.category else null
        val replacement = candidates()
            .filter { canReplace && it.id != worst.refId }
            .filter { c -> c.origin == ItemOrigin.PANTRY || (category != null && catalog.generic[c.id]?.category == category) }
            .mapNotNull { c ->
                val v = c.per100[n] ?: return@mapNotNull null
                // Fora da mesma categoria, a troca não pode passar de uma porção normal do novo alimento.
                val sameCategory = category != null && catalog.generic[c.id]?.category == category
                if (!sameCategory && worst.grams > maxPortion(c.per100)) return@mapNotNull null
                if (v > worstValue * 0.7) return@mapNotNull null
                val k0 = worst100.kcal ?: return@mapNotNull null
                val k1 = c.per100.kcal ?: return@mapNotNull null
                if (k1 < k0 * 0.5 || k1 > k0 * 1.5) return@mapNotNull null
                val after = Analyzer.analyze(base + c.per100.forGrams(worst.grams), targets)
                if (after.any { it.status == Status.EXCESS && beforeStatus[it.nutrient]?.status != Status.EXCESS }) return@mapNotNull null
                c to v
            }
            // Mesma categoria primeiro (fiambre → peito de peru), depois despensa > por comprar > tabela.
            .sortedWith(
                compareBy<Pair<Candidate, Double>> { if (category != null && catalog.generic[it.first.id]?.category == category) 0 else 1 }
                    .thenBy { it.first.priority }
                    .thenBy { it.second }
            )
            .firstOrNull()?.first

        if (replacement != null) {
            val newItem = DietItem(replacement.origin, replacement.id, replacement.name, worst.grams)
            val result = replaceAt(diet, mealIdx, itemIdx, newItem)
            val delta = replacement.per100.forGrams(worst.grams) - worst100.forGrams(worst.grams)
            return Suggestion(
                type = SuggestionType.REPLACE,
                title = "${catalog.listName(worst)} → ${replacement.shown}",
                originLabel = replacement.label,
                effect = effectText(delta, primary = n),
                changeText = "${catalog.listName(worst)} → ${replacement.shown}" + if (replacement.priority == 1) " (por comprar)" else "",
                result = result,
                foodId = replacement.id,
                replacedId = worst.refId,
            )
        }

        val result = replaceAt(diet, mealIdx, itemIdx, null)
        val delta = Totals() - worst100.forGrams(worst.grams)
        return Suggestion(
            type = SuggestionType.REMOVE,
            title = "${catalog.listName(worst)} · ${fmt(worst.grams)} ${catalog.unit(worst)}",
            originLabel = "Sem alternativa na despensa",
            effect = effectText(delta, primary = n),
            changeText = "− ${catalog.listName(worst)}, ${fmt(worst.grams)} ${catalog.unit(worst)}",
            result = result,
            replacedId = worst.refId,
        )
    }

    // ---------- Regra 3: energia a mais ----------

    /** Uma troca menos calórica para cada alimento que a permita, começando pelo que dá mais kcal. */
    private fun lighterSwaps(diet: Diet, ignored: Set<String>): List<Suggestion> {
        val base = catalog.totals(diet)
        val before = Analyzer.analyze(base, targets).associateBy { it.nutrient }
        return Analyzer.contributors(diet, catalog, Nutrient.KCAL, Int.MAX_VALUE).mapNotNull { (item, kcal) ->
            // Se não há em casa, a regra 0 já trata deste alimento.
            if (ranOut(item)) return@mapNotNull null
            val original = catalog.per100(item) ?: return@mapNotNull null
            val (mealIdx, itemIdx) = locate(diet, item) ?: return@mapNotNull null
            val meal = diet.meals[mealIdx]
            val inMeal = meal.items.map { it.origin to it.refId }.toSet()
            candidates()
                .filter { it.priority != 1 && (it.origin to it.id) !in inMeal }
                // Arroz cru → arroz cozido parece poupar calorias, mas é o mesmo alimento com água.
                .filterNot { "cozid" in it.name.lowercase() && "cozid" !in item.name.lowercase() && Similarity.sameFood(item.name, it.name) }
                .mapNotNull { c ->
                    val role = Similarity.sameRole(original, c.per100)
                    if (role < SAME_ROLE) return@mapNotNull null
                    // A mesma quantidade, ou menos se passasse de uma porção normal do novo alimento.
                    val grams = minOf(item.grams, maxPortion(c.per100))
                    val new = c.per100.forGrams(grams)
                    val share = new[Nutrient.KCAL] / kcal
                    if (share !in LIGHTER_SHARE || kcal - new[Nutrient.KCAL] < MIN_KCAL_SAVED) return@mapNotNull null
                    val after = Analyzer.analyze(base - original.forGrams(item.grams) + new, targets)
                    fun worse(s: Status) = after.filter { it.status == s && before[it.nutrient]?.status != s }
                    if (worse(Status.EXCESS).isNotEmpty() || worse(Status.MISSING).any { it.nutrient == Nutrient.KCAL }) return@mapNotNull null
                    val swap = "${catalog.listName(item)} ${fmt(item.grams)} ${catalog.unit(item)} → ${c.shown} ${fmt(grams)} ${c.unit}"
                    val s = Suggestion(
                        type = SuggestionType.REPLACE,
                        title = swap,
                        originLabel = c.label,
                        effect = deltaText(new - original.forGrams(item.grams), listOf(Nutrient.KCAL, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT)),
                        changeText = swap,
                        result = replaceAt(diet, mealIdx, itemIdx, DietItem(c.origin, c.id, c.name, grams)),
                        foodId = c.id,
                        replacedId = item.refId,
                    )
                    Triple(s, c.priority, role) to worse(Status.MISSING).size
                }
                // Primeiro o que não cria faltas, depois o que há em casa, depois o mais parecido.
                .sortedWith(compareBy({ it.second }, { it.first.second }, { -it.first.third }))
                .take(MAX_OPTIONS)
                .map { it.first.first }
                .firstOrNull { it.key !in ignored }
        }
    }

    private fun locate(diet: Diet, item: DietItem): Pair<Int, Int>? {
        diet.meals.forEachIndexed { mi, m -> m.items.forEachIndexed { ii, it -> if (it === item) return mi to ii } }
        diet.meals.forEachIndexed { mi, m -> m.items.forEachIndexed { ii, it -> if (it == item) return mi to ii } }
        return null
    }

    private fun replaceAt(diet: Diet, mealIdx: Int, itemIdx: Int, newItem: DietItem?) = diet.copy(
        meals = diet.meals.mapIndexed { mi, m ->
            if (mi != mealIdx) m else m.copy(items = m.items.mapIndexedNotNull { ii, it -> if (ii == itemIdx) newItem else it })
        }
    )

    companion object {
        const val MIN_G = 30.0

        /** Semelhança mínima ([Similarity.sameRole]) para uma troca menos calórica fazer sentido no prato. */
        const val SAME_ROLE = 0.85

        /** Energia do substituto face ao original. Abaixo do mínimo já não é um substituto (arroz → alface). */
        private val LIGHTER_SHARE = 0.2..0.8
        private const val MIN_KCAL_SAVED = 30.0

        /** Quantos substitutos diferentes se propõem, um de cada vez, para o mesmo alimento. */
        const val MAX_OPTIONS = 3

        /** Quantidade inicial ao adicionar um alimento: 100 g, ou menos se uma porção normal for mais pequena. */
        fun defaultPortion(per100: Nutrients): Double = minOf(100.0, maxPortion(per100))

        /** Quantidades para escolher com um toque, à medida de uma porção normal do alimento. */
        fun shortcuts(per100: Nutrients?): List<Int> = when (per100?.let(::maxPortion) ?: 100.0) {
            10.0 -> listOf(5, 10, 15, 20)
            30.0 -> listOf(10, 20, 30, 50)
            40.0 -> listOf(20, 30, 40, 60)
            80.0 -> listOf(40, 60, 80, 100)
            else -> listOf(50, 100, 150, 200)
        }

        /**
         * Porção máxima razoável (g), estimada pelos valores por 100 g: quanto mais calórico, menor.
         * São limites aproximados para a app não propor quantidades que ninguém come.
         */
        fun maxPortion(per100: Nutrients): Double {
            val kcal = per100.kcal ?: return 100.0
            return when {
                kcal >= 700 -> 10.0                                        // azeite, manteiga
                kcal >= 430 || (per100.sugars ?: 0.0) >= 40 -> 30.0        // creme de barrar, bolachas, frutos secos, mel
                kcal >= 300 && (per100.fat ?: 0.0) >= 20 -> 40.0           // queijo, enchidos
                kcal >= 300 -> 80.0                                        // massa e arroz crus, aveia
                kcal >= 220 -> 100.0                                       // pão
                kcal >= 150 -> 200.0                                       // carne e peixe
                kcal < 30 -> 100.0                                         // alface, tomate, espinafres: leves, mas volumosos
                else -> 250.0                                              // fruta, legumes, leite, cereais cozidos
            }
        }

        private fun roundDown10(v: Double) = floor(v / 10) * 10

        fun fmt(v: Double): String =
            if (v == floor(v)) v.roundToInt().toString() else String.format(java.util.Locale.forLanguageTag("pt-PT"), "%.1f", v)

        /** Ex.: "+20 g proteína, +90 kcal". Mostra o nutriente principal e a energia. */
        fun effectText(delta: Totals, primary: Nutrient): String = deltaText(delta, listOf(primary, Nutrient.KCAL).distinct(), primary)

        /** O que muda na troca, nos quatro valores principais. */
        fun differenceText(delta: Totals): String =
            deltaText(delta, listOf(Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT, Nutrient.KCAL)).ifEmpty { "valores quase iguais" }

        /** Diferenças de menos de 1 g não se mostram, a não ser no nutriente [primary], que é o motivo da sugestão. */
        private fun deltaText(delta: Totals, nutrients: List<Nutrient>, primary: Nutrient? = null): String {
            val parts = mutableListOf<String>()
            fun part(n: Nutrient) {
                val v = delta[n]
                if (kotlin.math.abs(v) < if (n == Nutrient.KCAL) 0.5 else if (n == primary) 0.05 else 1.0) return
                val sign = if (v > 0) "+" else "−"
                val abs = kotlin.math.abs(v)
                val num = if (n == Nutrient.KCAL || abs >= 10) abs.roundToInt().toString()
                else String.format(java.util.Locale.forLanguageTag("pt-PT"), "%.1f", abs).removeSuffix(",0")
                parts += "$sign$num ${n.unit} ${n.label.lowercase()}".replace(" kcal energia", " kcal")
            }
            nutrients.forEach(::part)
            return parts.joinToString(", ")
        }
    }
}
