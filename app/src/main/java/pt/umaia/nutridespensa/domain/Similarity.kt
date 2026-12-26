package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import java.text.Normalizer
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Compara alimentos pelos nutrientes, para encontrar o substituto mais parecido. */
object Similarity {
    /**
     * Peso de cada grama na comparação. Proteína, carboidratos e gordura contam pela energia que dão (4, 4 e 9 kcal/g),
     * por isso a energia já está incluída. Os outros nutrientes pesam menos e servem para desempatar.
     */
    private val weights = mapOf(
        Nutrient.PROTEIN to 4.0, Nutrient.CARBS to 4.0, Nutrient.FAT to 9.0,
        Nutrient.FIBER to 4.0, Nutrient.SUGARS to 2.0, Nutrient.SATURATES to 2.0, Nutrient.SALT to 10.0,
    )
    private val required = listOf(Nutrient.KCAL, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT)

    /** Acima desta diferença os alimentos já não são parecidos (0 = iguais). */
    const val MAX_DIFFERENCE = 0.6

    /** [grams] = quantidade do substituto; [difference] = distância entre os nutrientes, relativa ao original. */
    data class Match(val grams: Double, val difference: Double)

    /** Quantidade de [candidate] que mais se aproxima de [grams] g de [original]. Null se faltarem valores para comparar. */
    fun match(original: Nutrients, grams: Double, candidate: Nutrients): Match? {
        if (grams <= 0 || required.any { original[it] == null || candidate[it] == null }) return null
        // Um valor desconhecido num dos dois não conta como zero: sai da comparação.
        val used = weights.filterKeys { original[it] != null && candidate[it] != null }
        val a = used.map { (n, w) -> original[n]!! * w * grams / 100 }
        val b = used.map { (n, w) -> candidate[n]!! * w / 100 }
        val aa = a.sumOf { it * it }
        val bb = b.sumOf { it * it }
        if (aa <= 0.0 || bb <= 0.0) return null

        // Mínimos quadrados: os gramas em que a soma das diferenças é menor.
        val best = a.zip(b).sumOf { (x, y) -> x * y } / bb
        // Não passa de uma porção normal, a não ser que o original também já passasse na mesma proporção.
        val limit = SuggestionEngine.maxPortion(candidate) * maxOf(1.0, grams / SuggestionEngine.maxPortion(original))
        val step = if (minOf(best, limit) < 20) 5 else 10
        val g = ((minOf(best, limit) / step).roundToInt() * step).toDouble()
        if (g <= 0) return null
        return Match(g, sqrt(a.zip(b).sumOf { (x, y) -> (x - y * g) * (x - y * g) } / aa))
    }

    /**
     * Quão parecido é o papel dos dois alimentos no prato, de 0 a 1: compara a parte da energia que vem da proteína,
     * dos carboidratos e da gordura, sem olhar às quantidades. Arroz e batata dão quase 1; arroz e atum, quase 0.
     */
    fun sameRole(a: Nutrients, b: Nutrients): Double {
        val macros = listOf(Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT)
        if (macros.any { a[it] == null || b[it] == null }) return 0.0
        val x = macros.map { a[it]!! * weights.getValue(it) }
        val y = macros.map { b[it]!! * weights.getValue(it) }
        val size = sqrt(x.sumOf { it * it }) * sqrt(y.sumOf { it * it })
        return if (size <= 0.0) 0.0 else x.zip(y).sumOf { (p, q) -> p * q } / size
    }

    /** O alimento genérico é o mesmo que está em falta? Ex.: “Brócolos” e “Brócolos, cozidos”. */
    fun sameFood(missing: String, generic: String): Boolean = words(generic).firstOrNull()?.let { it in words(missing) } ?: false

    private fun words(s: String): List<String> =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .split(Regex("[^a-z]+")).filter { it.length > 2 }.map { it.removeSuffix("s") }
}
