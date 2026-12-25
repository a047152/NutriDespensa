package pt.umaia.nutridespensa.domain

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

    fun product(item: DietItem): Product? =
        if (item.origin == ItemOrigin.PANTRY) products[item.refId] else null

    /** Produto da dieta que não há em casa: acabou ou ainda está só por comprar. */
    fun isMissing(item: DietItem) = product(item)?.stock == Stock.TO_BUY

    /** Nomes dos alimentos da dieta que não há em casa, sem repetir. */
    fun missingNames(diet: Diet): List<String> = diet.allItems.filter(::isMissing).map { it.name }.distinct()

    fun totals(item: DietItem): Totals = per100(item)?.forGrams(item.grams) ?: Totals()

    fun totals(diet: Diet): Totals = diet.allItems.fold(Totals()) { acc, it -> acc + totals(it) }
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
    /** Desvio relativo, usado para escolher a maior falta/excesso. */
    val relative get() = if (target == 0.0) 0.0 else kotlin.math.abs(gap) / target
}

/**
 * Compara os totais do dia com as metas.
 * Alvos (energia, proteína, hidratos, gordura): tolerância de ±10 % conta como OK.
 * Fibra: mínimo. Sal: máximo.
 */
object Analyzer {
    const val TOLERANCE = 0.10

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
            if (t[Nutrient.SALT] > targets.salt) Status.EXCESS else Status.OK
        ),
    )

    private fun range(n: Nutrient, v: Double, target: Double): NutrientCheck {
        val status = when {
            v < target * (1 - TOLERANCE) -> Status.MISSING
            v > target * (1 + TOLERANCE) -> Status.EXCESS
            else -> Status.OK
        }
        return NutrientCheck(n, v, target, TargetKind.RANGE, status)
    }

    /** Alimentos que mais contribuem para um nutriente (para o detalhe no ecrã 10). */
    fun contributors(diet: Diet, catalog: FoodCatalog, n: Nutrient, limit: Int = 3): List<Pair<DietItem, Double>> =
        diet.allItems
            .map { it to catalog.totals(it)[n] }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(limit)
}
