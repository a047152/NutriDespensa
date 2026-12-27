package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import java.text.Normalizer

/**
 * Extrai os valores nutricionais do texto que o ML Kit leu num rótulo português.
 *
 * O ML Kit devolve linhas com a posição na imagem. Numa tabela nutricional o nome do
 * nutriente fica à esquerda e os valores (por 100 g, por porção, %DR) à direita, muitas
 * vezes em blocos separados. Por isso, para cada linha com um nome de nutriente procuramos:
 *   1. um número na mesma linha de texto, depois do nome;
 *   2. senão, a linha mais à esquerda (a 1.ª coluna = por 100 g) que esteja à mesma altura.
 * Esta classe não depende do Android, para poder ser testada com testes unitários.
 */
object LabelParser {

    /** Uma linha de texto com a caixa onde foi encontrada (coordenadas da imagem). */
    data class Line(val text: String, val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0) {
        val centerY get() = (top + bottom) / 2
        val height get() = (bottom - top).coerceAtLeast(1)
    }

    data class Result(
        val values: Nutrients,
        /** true se o rótulo indica valores "por porção" e não encontrámos a coluna por 100 g. */
        val perPortionOnly: Boolean,
        val rawText: String,
        /** Peso total da embalagem, se aparecer na foto. */
        val packageSize: PackageSize? = null,
    )

    // Ordem importa: "saturados" e "açúcares" antes dos nomes gerais em que aparecem incluídos.
    private val patterns: List<Pair<Nutrient, Regex>> = listOf(
        Nutrient.SATURATES to Regex("satur"),
        Nutrient.SUGARS to Regex("acuca|acucar|sugar"),
        Nutrient.FAT to Regex("lipid|gordura|\\bfat\\b"),
        Nutrient.CARBS to Regex("hidrato|carbo"),
        Nutrient.FIBER to Regex("fibra|fibre|fiber"),
        Nutrient.PROTEIN to Regex("protein"),
        Nutrient.SALT to Regex("\\bsal\\b|\\bsalt\\b"),
        Nutrient.KCAL to Regex("energia|energy|valor energ"),
    )

    private val number = Regex("(?<![\\d.,])(\\d{1,4}(?:[.,]\\d{1,2})?)(?![\\d])")
    private val kcalRegex = Regex("(\\d{1,4}(?:[.,]\\d{1,2})?)\\s*k\\s?ca[l1i]", RegexOption.IGNORE_CASE)

    fun parse(lines: List<Line>): Result {
        val raw = lines.joinToString("\n") { it.text }
        var values = Nutrients()
        val used = mutableSetOf<Nutrient>()

        for (line in lines) {
            val norm = normalize(line.text)
            val nutrient = patterns.firstOrNull { (n, re) -> n !in used && re.containsMatchIn(norm) }?.first ?: continue
            val value = if (nutrient == Nutrient.KCAL) findKcal(line, lines) else findValue(line, lines, nutrient)
            if (value != null) {
                values = values.with(nutrient, value)
                used += nutrient
            }
        }

        // Energia sem palavra "Energia" na mesma linha (ex.: "1569 kJ / 375 kcal" numa linha própria).
        if (values.kcal == null) {
            lines.firstNotNullOfOrNull { kcalRegex.find(it.text) }?.let { values = values.copy(kcal = toDouble(it.groupValues[1])) }
        }

        val norm = normalize(raw)
        val per100 = Regex("100\\s*(g|ml)").containsMatchIn(norm)
        val perPortion = Regex("por\\s*(porcao|dose|unidade)|per\\s*serving").containsMatchIn(norm)
        return Result(values, perPortionOnly = perPortion && !per100, rawText = raw, packageSize = PackageSize.fromLabel(lines))
    }

    /** Versão só com texto (sem posições): cada linha procura o número na própria linha. */
    fun parseText(text: String): Result = parse(text.lines().filter { it.isNotBlank() }.map { Line(it) })

    private fun findValue(line: Line, all: List<Line>, n: Nutrient): Double? {
        // 1. Mesma linha, depois do nome.
        sameLineNumber(line.text, n)?.let { return it }
        // 2. Linha à direita, à mesma altura (tolerância de meia altura de linha).
        return rowNeighbours(line, all).firstNotNullOfOrNull { firstNumber(it.text) }
    }

    private fun findKcal(line: Line, all: List<Line>): Double? {
        kcalRegex.find(line.text)?.let { return toDouble(it.groupValues[1]) }
        rowNeighbours(line, all).forEach { l -> kcalRegex.find(l.text)?.let { return toDouble(it.groupValues[1]) } }
        // kJ e kcal em linhas separadas: procura "kcal" logo abaixo da linha da energia.
        all.filter { it.top >= line.top && it.top <= line.bottom + 2 * line.height }
            .forEach { l -> kcalRegex.find(l.text)?.let { return toDouble(it.groupValues[1]) } }
        return null
    }

    private fun rowNeighbours(line: Line, all: List<Line>): List<Line> {
        if (line.right == 0 && line.left == 0) return emptyList()
        val tol = line.height * 0.6
        return all.filter { it !== line && it.left >= line.right - line.height && kotlin.math.abs(it.centerY - line.centerY) <= tol }
            .sortedBy { it.left }
    }

    private fun sameLineNumber(text: String, n: Nutrient): Double? {
        val norm = normalize(text)
        val m = patterns.first { it.first == n }.second.find(norm) ?: return null
        // Usa o texto original a partir do fim do nome (normalize preserva o comprimento).
        val tail = text.substring(m.range.last + 1)
        return firstNumber(tail)
    }

    private fun firstNumber(text: String): Double? {
        // Ignora valores de %DR ("12%") e kJ quando há kcal.
        val cleaned = text.replace(Regex("\\d+(?:[.,]\\d+)?\\s*%"), " ")
        return number.find(cleaned.replace("<", " "))?.groupValues?.get(1)?.let(::toDouble)
    }

    private fun toDouble(s: String) = s.replace(',', '.').toDoubleOrNull()

    /** Minúsculas sem acentos; mantém o comprimento do texto para os índices coincidirem. */
    fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s.lowercase()) {
            val base = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD).firstOrNull() ?: ch
            sb.append(base)
        }
        return sb.toString()
    }
}

/** Motivo para um campo precisar de confirmação no ecrã 07b. */
enum class FieldIssue(val label: String) { NOT_READ("Não lido"), SUSPICIOUS("Valor suspeito") }

/**
 * Regras de plausibilidade para valores por 100 g.
 * Um valor é suspeito se for impossível (ex. proteína > 100 g/100 g, saturados > lípidos,
 * açúcares > carboidratos, soma > 100 g) ou se a energia não bater certo com os macronutrientes.
 */
object NutrientValidator {

    val required = listOf(
        Nutrient.KCAL, Nutrient.FAT, Nutrient.SATURATES, Nutrient.CARBS,
        Nutrient.SUGARS, Nutrient.PROTEIN, Nutrient.SALT,
    )

    /** Porque é que o valor é suspeito, em poucas palavras, para caber por baixo do campo. */
    fun reason(n: Nutrient, v: Nutrients): String {
        val x = v[n] ?: return FieldIssue.NOT_READ.label
        return when {
            n != Nutrient.KCAL && x > 100 -> "Mais de 100 g em 100 g"
            n == Nutrient.SATURATES && x > (v.fat ?: x) -> "Maior do que a gordura"
            n == Nutrient.SUGARS && x > (v.carbs ?: x) -> "Maior do que os carboidratos"
            n == Nutrient.KCAL -> "Não bate certo com o resto"
            n == Nutrient.SALT -> FieldIssue.SUSPICIOUS.label
            else -> "A soma passa de 100 g"
        }
    }

    fun issues(v: Nutrients): Map<Nutrient, FieldIssue> {
        val out = mutableMapOf<Nutrient, FieldIssue>()
        for (n in required) if (v[n] == null) out[n] = FieldIssue.NOT_READ

        fun flag(n: Nutrient) { if (n !in out) out[n] = FieldIssue.SUSPICIOUS }

        for (n in Nutrient.entries) {
            val x = v[n] ?: continue
            if (x < 0) flag(n)
            if (n != Nutrient.KCAL && x > 100) flag(n)
        }
        v.kcal?.let { if (it > 900) flag(Nutrient.KCAL) }
        v.salt?.let { if (it > 50) flag(Nutrient.SALT) }
        if (v.saturates != null && v.fat != null && v.saturates > v.fat + 0.05) flag(Nutrient.SATURATES)
        if (v.sugars != null && v.carbs != null && v.sugars > v.carbs + 0.05) flag(Nutrient.SUGARS)

        val grams = listOfNotNull(v.fat, v.carbs, v.protein, v.fiber, v.salt).sum()
        if (grams > 100.5) {
            // A soma passa 100 g: marca o maior, que é o mais provável de estar mal lido.
            listOf(Nutrient.FAT, Nutrient.CARBS, Nutrient.PROTEIN).maxByOrNull { v[it] ?: 0.0 }?.let(::flag)
        }

        // Energia vs macros (Regulamento UE 1169/2011: 9 kcal/g lípidos, 4 carboidratos e proteína, 2 fibra).
        val kcal = v.kcal
        if (kcal != null && v.fat != null && v.carbs != null && v.protein != null) {
            val expected = 9 * v.fat + 4 * v.carbs + 4 * v.protein + 2 * (v.fiber ?: 0.0)
            val diff = kotlin.math.abs(kcal - expected)
            if (diff > 40 && diff > expected * 0.2) flag(Nutrient.KCAL)
        }
        return out
    }
}
