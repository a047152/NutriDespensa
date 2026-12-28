package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.data.Totals
import kotlin.math.roundToInt

/** Encontra os valores por 100 g de um item da dieta (despensa ou tabela genérica). */
class FoodCatalog(
    val products: Map<String, Product>,
    val generic: Map<String, GenericFood>,
) {
    fun per100(item: DietItem): Nutrients? = when (item.origin) {
        ItemOrigin.PANTRY -> products[item.refId]?.per100
        ItemOrigin.INSA -> generic[item.refId]?.per100
    }

    fun exists(item: DietItem) = per100(item) != null

    /** “ml” para produtos líquidos e “g” para tudo o resto. A tabela INSA é sempre por 100 g. */
    fun unit(item: DietItem): String = (if (item.origin == ItemOrigin.PANTRY) products[item.refId]?.packageUnit else null) ?: "g"

    /** O produto deste alimento. Para um alimento INSA, é o que se comprou a partir dele ou um com o mesmo nome. */
    fun product(item: DietItem): Product? =
        if (item.origin == ItemOrigin.PANTRY) products[item.refId]
        else products[insaProductId(item.refId)] ?: generic[item.refId]?.let { g -> products.values.firstOrNull { Search.same(it.name, g.name) } }

    /** Alimento que não há em casa: produto que acabou ou está por comprar, ou alimento INSA que nunca se comprou. */
    fun isMissing(item: DietItem) = toBuy(item) != null

    /** O que falta comprar para este alimento, ou null se já houver em casa. Um alimento INSA nunca comprado vira um produto novo, ainda por gravar. */
    fun toBuy(item: DietItem): Product? {
        val p = product(item) ?: generic[item.refId]?.takeIf { item.origin == ItemOrigin.INSA }?.let {
            Product(insaProductId(it.id), it.name, per100 = it.per100, source = Source.INSA, stock = Stock.TO_BUY)
        }
        return p?.takeIf { it.stock == Stock.TO_BUY }
    }

    /** Nomes dos alimentos da dieta que não há em casa, sem repetir. */
    fun missingNames(diet: Diet): List<String> = diet.allItems.filter { toBuy(it) != null }.map(::listName).distinct()

    /** O nome com que o alimento aparece nos ecrãs: “Batata, cozida” da tabela INSA fica “Batata (cozida)”. */
    fun listName(item: DietItem): String =
        if (item.origin == ItemOrigin.INSA || products[item.refId]?.source == Source.INSA) Search.displayName(item.name) else item.name

    /** Alimentos da dieta cujo produto foi apagado: não têm valores e por isso não entram nas contas. */
    fun withoutValues(diet: Diet): List<String> = diet.allItems.filterNot(::exists).map(::listName).distinct()

    fun totals(item: DietItem): Totals = per100(item)?.forGrams(item.grams) ?: Totals()

    fun totals(diet: Diet): Totals = diet.allItems.fold(Totals()) { acc, it -> acc + totals(it) }

    companion object {
        /** Sempre o mesmo id para o mesmo alimento, para não haver produtos repetidos. */
        fun insaProductId(refId: String) = "insa-$refId"
        fun isInsaProduct(id: String) = id.startsWith("insa-")
    }
}

enum class Status(val label: String) { MISSING("Falta"), OK("OK"), EXCESS("Excede") }

enum class TargetKind { RANGE, MIN, MAX }

data class NutrientCheck(
    val nutrient: Nutrient,
    val value: Double,
    val target: Double,
    val kind: TargetKind,
    val status: Status,
) {
    /** Quanto falta (positivo) ou excede (negativo) em relação à meta. */
    val gap get() = target - value
    /** A mesma diferença, sem sinal e a bater certo com os números que se veem: 3 050 − 403 é 2 647, não 2 648. */
    val shownGap get() = kotlin.math.abs(Analyzer.over(value, target))
    /** Muito acima da meta. A energia e a fibra não têm este aviso. */
    val muchExcess get() = status == Status.EXCESS && when (nutrient) {
        Nutrient.KCAL, Nutrient.FIBER -> false
        Nutrient.SALT -> Analyzer.over(value, target) >= Analyzer.SALT_MUCH_EXCESS_G - 1e-6
        else -> Analyzer.over(value, target) > Analyzer.MUCH_EXCESS_G
    }

    /** Texto do estado: “Falta”, “OK”, “Excede” ou “Excede muito”. */
    val label get() = if (muchExcess) "Excede muito" else status.label

    /** Desvio relativo, usado para escolher a maior falta/excesso. */
    val relative get() = if (target == 0.0) 0.0 else kotlin.math.abs(gap) / target
}

/** O que se mostra como alerta. A falta de energia fica de fora: já se vê no total de kcal. */
fun List<NutrientCheck>.alerts() = filter { it.status != Status.OK && !(it.nutrient == Nutrient.KCAL && it.status == Status.MISSING) }

/**
 * Compara os totais do dia com as metas.
 * Falta (energia, proteína, carboidratos, gordura): mais de 10 % abaixo da meta. Fibra: abaixo do mínimo.
 * Excesso, em quantidade fixa acima da meta:
 * - proteína, carboidratos e gordura: 10 g ou mais; mais de 30 g é “Excede muito”;
 * - sal: mais de 1 g; 5 g ou mais é “Excede muito”;
 * - energia: mais de 100 kcal. A fibra nunca excede.
 */
object Analyzer {
    const val TOLERANCE = 0.10
    const val EXCESS_G = 10.0
    const val MUCH_EXCESS_G = 30.0
    const val SALT_EXCESS_G = 1.0
    const val SALT_MUCH_EXCESS_G = 5.0
    const val EXCESS_KCAL = 100.0

    /**
     * Quanto passa da meta, com os valores arredondados como aparecem no ecrã (sem casas decimais a partir de 10).
     * Assim “97 / 87 g” conta sempre como 10 g a mais. No sal, que tem casas decimais, as comparações levam
     * uma folga de 1e-6, porque 6,1 − 5,1 pode dar 0,9999… ou 1,0000…1.
     */
    fun over(value: Double, target: Double): Double = shown(value) - shown(target)

    private fun shown(v: Double) = if (v >= 10) v.roundToInt().toDouble() else (v * 10).roundToInt() / 10.0

    fun analyze(t: Totals, targets: Targets): List<NutrientCheck> = listOf(
        range(Nutrient.KCAL, t[Nutrient.KCAL], targets.kcal),
        range(Nutrient.PROTEIN, t[Nutrient.PROTEIN], targets.protein),
        range(Nutrient.CARBS, t[Nutrient.CARBS], targets.carbs),
        range(Nutrient.FAT, t[Nutrient.FAT], targets.fat),
        NutrientCheck(
            Nutrient.FIBER, t[Nutrient.FIBER], targets.fiber, TargetKind.MIN,
            if (t[Nutrient.FIBER] < targets.fiber) Status.MISSING else Status.OK
        ),
        NutrientCheck(
            Nutrient.SALT, t[Nutrient.SALT], targets.salt, TargetKind.MAX,
            if (over(t[Nutrient.SALT], targets.salt) > SALT_EXCESS_G + 1e-6) Status.EXCESS else Status.OK
        ),
    )

    private fun range(n: Nutrient, v: Double, target: Double): NutrientCheck {
        val status = when {
            v < target * (1 - TOLERANCE) -> Status.MISSING
            n == Nutrient.KCAL && over(v, target) > EXCESS_KCAL -> Status.EXCESS
            n != Nutrient.KCAL && over(v, target) >= EXCESS_G -> Status.EXCESS
            else -> Status.OK
        }
        return NutrientCheck(n, v, target, TargetKind.RANGE, status)
    }

    /**
     * O que a troca fez a este nutriente: true = mais perto da meta, false = mais longe,
     * null = sem diferença que importe (cumpre antes e depois, ou o valor é praticamente o mesmo).
     */
    fun improved(before: NutrientCheck, after: NutrientCheck): Boolean? {
        fun distance(c: NutrientCheck) = when (c.kind) {
            TargetKind.RANGE -> kotlin.math.abs(c.value - c.target)
            TargetKind.MIN -> (c.target - c.value).coerceAtLeast(0.0)
            TargetKind.MAX -> (c.value - c.target).coerceAtLeast(0.0)
        }
        if (before.status == Status.OK && after.status == Status.OK) return null
        if (before.status != after.status && after.status == Status.OK) return true
        if (before.status == Status.OK) return false
        val change = distance(after) - distance(before)
        return if (kotlin.math.abs(change) < 0.5) null else change < 0
    }

    /** Alimentos que mais contribuem para um nutriente (para o detalhe no ecrã 10). */
    fun contributors(diet: Diet, catalog: FoodCatalog, n: Nutrient, limit: Int = 3): List<Pair<DietItem, Double>> =
        diet.allItems
            .map { it to catalog.totals(it)[n] }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(limit)
}
