package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Goal
import pt.umaia.nutridespensa.data.Profile
import pt.umaia.nutridespensa.data.Sex
import pt.umaia.nutridespensa.data.Targets
import kotlin.math.roundToInt

/**
 * Cálculo das metas diárias a partir do perfil.
 *
 * 1. Metabolismo basal pela equação de Mifflin-St Jeor:
 *    homem  = 10·peso + 6,25·altura − 5·idade + 5
 *    mulher = 10·peso + 6,25·altura − 5·idade − 161
 * 2. Gasto total = basal × fator de atividade.
 * 3. Ajuste ao objetivo: perder −15 %, manter 0 %, ganhar +10 %.
 * 4. Macronutrientes: proteína em g/kg de peso, gordura 30 % da energia, carboidratos ficam com o resto.
 * Fibra ≥ 25 g e sal ≤ 5 g são valores de referência gerais para adultos.
 */
object GoalCalculator {

    fun bmr(p: Profile): Double {
        val base = 10 * p.weightKg + 6.25 * p.heightCm - 5 * p.age
        return if (p.sex == Sex.MALE) base + 5 else base - 161
    }

    fun tdee(p: Profile): Double = bmr(p) * p.activity.factor

    private fun energyFactor(g: Goal) = when (g) {
        Goal.LOSE -> 0.85
        Goal.MAINTAIN -> 1.0
        Goal.GAIN -> 1.10
    }

    private fun proteinPerKg(g: Goal) = when (g) {
        Goal.LOSE -> 1.8
        Goal.MAINTAIN -> 1.4
        Goal.GAIN -> 1.8
    }

    fun targets(p: Profile, g: Goal): Targets {
        val kcal = roundTo(tdee(p) * energyFactor(g), 10)
        val protein = (p.weightKg * proteinPerKg(g)).roundToInt().toDouble()
        val fat = (kcal * 0.30 / 9).roundToInt().toDouble()
        val carbs = ((kcal - protein * 4 - fat * 9) / 4).coerceAtLeast(0.0).roundToInt().toDouble()
        return Targets(kcal = kcal, protein = protein, carbs = carbs, fat = fat, fiber = 25.0, salt = 5.0)
    }

    /** As metas são as que a app calcula, ou foram mudadas à mão? */
    fun isCalculated(p: Profile, g: Goal, t: Targets): Boolean {
        val c = targets(p, g).toMap()
        return t.toMap().all { (k, v) -> kotlin.math.abs(v - c.getValue(k)) < 0.05 }
    }

    /** Energia que os gramas escritos dão, se se afastar mais de 10 % da meta de energia (null = batem certo). */
    fun energyMismatch(kcal: Double, protein: Double, carbs: Double, fat: Double): Double? =
        (protein * 4 + carbs * 4 + fat * 9).takeIf { kcal > 0 && kotlin.math.abs(it - kcal) > kcal * 0.10 }

    private fun roundTo(v: Double, step: Int) = (v / step).roundToInt() * step.toDouble()

    /** Intervalos "razoáveis" para avisar quando o utilizador edita uma meta (deixa guardar na mesma). */
    val reasonable = mapOf(
        "kcal" to 1200.0..4500.0,
        "protein" to 40.0..300.0,
        "carbs" to 50.0..600.0,
        "fat" to 30.0..200.0,
        "fiber" to 15.0..70.0,
        "salt" to 1.0..6.0,
    )
}

/** Validação do perfil (ecrã 02). Devolve a mensagem de erro, ou null se estiver tudo válido. */
object ProfileValidator {
    // Um erro por campo, para aparecer por baixo do campo errado.
    fun ageError(age: Int?): String? = when {
        age == null -> "Escreve a idade."
        age < 18 -> "A NutriDespensa é só para adultos saudáveis (18 anos ou mais). Não serve para menores, gravidez ou doença."
        age > 100 -> "Confirma a idade (máximo 100)."
        else -> null
    }

    fun heightError(cm: Double?): String? = when (cm) {
        null -> "Escreve a altura."
        !in 120.0..230.0 -> "Tem de estar entre 120 e 230 cm."
        else -> null
    }

    fun weightError(kg: Double?): String? = when (kg) {
        null -> "Escreve o peso."
        !in 35.0..250.0 -> "Tem de estar entre 35 e 250 kg."
        else -> null
    }

    /** O primeiro erro do perfil, ou null se estiver tudo certo. */
    fun validate(age: Int?, heightCm: Double?, weightKg: Double?): String? =
        ageError(age) ?: heightError(heightCm) ?: weightError(weightKg)
}
