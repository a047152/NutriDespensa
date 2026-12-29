package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.tan

/**
 * Extrai os valores nutricionais do texto que o ML Kit leu num rótulo português.
 *
 * O ML Kit devolve linhas com a posição na imagem. Numa tabela nutricional o nome do
 * nutriente fica à esquerda e os valores (por 100 g, por porção, %DR) à direita, muitas
 * vezes em blocos separados. Por isso, para cada nutriente procuramos:
 *   1. um número na mesma linha de texto, depois do nome;
 *   2. senão, o valor da 1.ª coluna (por 100 g) à mesma altura, contando com a inclinação da foto.
 * Pelo caminho corrige as trocas habituais do ML Kit: o "g" lido como "9" e a vírgula perdida.
 * Esta classe não depende do Android, para poder ser testada com testes unitários.
 */
object LabelParser {

    /** Uma linha de texto com a caixa onde foi encontrada (coordenadas da imagem). */
    data class Line(val text: String, val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0,
                    /** Inclinação do texto na foto, em graus. */
                    val angle: Float = 0f) {
        val centerX get() = (left + right) / 2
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

    /** Um valor em gramas encontrado na tabela. */
    private class Cell(
        val value: Double,
        /** Dois algarismos sem vírgula: "34 g" pode ser mesmo 34 ou ser 3,4. */
        val maybeComma: Boolean,
        val left: Int = 0, val centerX: Int = 0, val centerY: Int = 0, val height: Int = 0,
    )

    // Ordem importa: "saturados" e "açúcares" antes dos nomes gerais em que aparecem incluídos.
    // Contam-se as letras que o ML Kit costuma trocar: "scturados", "prolein", "5al".
    private val patterns: List<Pair<Nutrient, Regex>> = listOf(
        Nutrient.SATURATES to Regex("(?<!in|un)s[aoc][tl]ur"),
        Nutrient.SUGARS to Regex("acuca|acucar|sugar"),
        Nutrient.FAT to Regex("lipid|gordura|\\bfat\\b"),
        Nutrient.CARBS to Regex("hidrato|carbo"),
        Nutrient.FIBER to Regex("fibra|fibre|fiber"),
        Nutrient.PROTEIN to Regex("pro[tl]ein"),
        Nutrient.SALT to Regex("\\b[s5]al\\b|\\bsalt\\b"),
        Nutrient.KCAL to Regex("energia|energy|valor energ"),
    )

    // Um valor e a sua unidade. Aceita as letras que o ML Kit confunde com algarismos (o, l, I, A).
    private val cellRegex = Regex("(?<![\\w.,])([\\doOlI|A]{1,4}(?:\\s?[.,]\\s?[\\doOlI|A]{1,3})?)\\s?([kKmµu]\\S*|%|[gGqs9])?(?![\\w%]|[.,]\\d)")
    private val kcalRegex = Regex("([\\doOlI]{1,4}(?:[.,]\\d{1,2})?)\\s*k\\s?[ceo][ao][l1i]", RegexOption.IGNORE_CASE)
    private const val GRAMS = "gGqs9"

    fun parse(lines: List<Line>): Result {
        val raw = lines.joinToString("\n") { it.text }
        // Texto na vertical (morada, lote) não faz parte da tabela.
        val level = lines.filter { abs(it.angle) <= 45 }
        val names = level.mapNotNull { l -> nutrientOf(l)?.let { it to l } }.groupBy({ it.first }, { it.second })
        val macros = names - Nutrient.KCAL
        val inGrams = !raw.contains("(g)") && (macros.flatMap { (n, ls) -> ls.map { tail(it, n) } } + level.map { it.text }.filter(::isValuesOnly))
            .any { t -> cellRegex.findAll(t).any { it.groupValues[2].isNotEmpty() && it.groupValues[2] in GRAMS } }

        val found = mutableMapOf<Nutrient, Cell>()
        for ((n, ls) in macros) ls.firstNotNullOfOrNull { cells(tail(it, n), inGrams).firstOrNull() }?.let { found[n] = it }

        // Valores em blocos à parte: junta cada um ao nome que está à mesma altura.
        val all = level.filter { it.right > it.left && isValuesOnly(it.text) }.flatMap { cells(it.text, inGrams, it) }
        val tolerance = median(all.map { it.height }) * 0.75
        val near = macros.flatMap { (n, ls) ->
            ls.filter { it.right > it.left }.flatMap { l ->
                all.filter { it.left >= l.right - l.height }.map { Triple(n, it, abs(it.centerY - l.yAt(it.centerX))) }
            }
        }.filter { it.third <= tolerance }.sortedBy { it.third }
        val columnEnd = firstColumnEnd(near.map { it.second }.distinct())
        val taken = mutableSetOf<Cell>()
        for ((n, cell, _) in near) if (n !in found && cell !in taken && cell.centerX < columnEnd) {
            found[n] = cell
            taken += cell
        }

        var values = Nutrients(kcal = findKcal(names[Nutrient.KCAL].orEmpty(), level, columnEnd))
        for ((n, cell) in found) values = values.with(n, cell.value)
        values = restoreCommas(values, found.filterValues { it.maybeComma }.keys)

        val norm = normalize(raw)
        val per100 = Regex("100\\s*(g|ml)").containsMatchIn(norm)
        val perPortion = Regex("por\\s*(porcao|dose|unidade)|per\\s*serving").containsMatchIn(norm)
        return Result(values, perPortionOnly = perPortion && !per100, rawText = raw, packageSize = PackageSize.fromLabel(lines))
    }

    /** Versão só com texto (sem posições): cada linha procura o número na própria linha. */
    fun parseText(text: String): Result = parse(text.lines().filter { it.isNotBlank() }.map { Line(it) })

    private fun nutrientOf(line: Line): Nutrient? = normalize(line.text).let { t -> patterns.firstOrNull { it.second.containsMatchIn(t) }?.first }

    /** O que vem depois do nome do nutriente (normalize mantém o comprimento, por isso os índices coincidem). */
    private fun tail(line: Line, n: Nutrient): String =
        patterns.first { it.first == n }.second.find(normalize(line.text))?.let { line.text.substring(it.range.last + 1) }.orEmpty()

    /** Altura a que a linha do nome passa em [x], se for prolongada com a sua inclinação. */
    private fun Line.yAt(x: Int): Double = centerY + (x - centerX) * tan(Math.toRadians(angle.toDouble()))

    private fun isValuesOnly(text: String) = text.any { it.isDigit() } && cellRegex.replace(text, "").all { it in " <>|/-~" }

    private fun cells(text: String, inGrams: Boolean, at: Line? = null): List<Cell> = cellRegex.findAll(text).mapNotNull { m ->
        val (number, unit) = m.destructured
        if (number.none { it.isDigit() } || (unit.isNotEmpty() && unit !in GRAMS)) return@mapNotNull null
        var s = digits(number)
        // Todos os valores têm "g" e este acaba em 9: o 9 é o "g" (6,79 = 6,7 g).
        if (unit.isEmpty() && inGrams && s.length > 1 && s.endsWith('9') && s[s.length - 2].isDigit()) s = s.dropLast(1)
        val comma = '.' in s
        // Nenhum valor começa por zero sem vírgula: 02 g é 0,2 g.
        if (!comma && s.length > 1 && s.startsWith('0')) s = "0." + s.drop(1)
        var value = s.toDoubleOrNull() ?: return@mapNotNull null
        // Não há mais de 100 g em 100 g: falta a vírgula.
        val over = !comma && value > 100
        if (over) value = if (value < 1000) value / 10 else value / 100
        val box = at ?: Line("")
        val x = { i: Int -> box.left + (box.right - box.left) * i / text.length.coerceAtLeast(1) }
        Cell(value, !comma && !over && value >= 10, x(m.range.first), x((m.range.first + m.range.last + 1) / 2), box.centerY, box.height)
    }.toList()

    private fun digits(s: String) = s.filter { it != ' ' }.map {
        when (it) { 'o', 'O' -> '0'; 'l', 'I', '|' -> '1'; 'A' -> '4'; ',' -> '.'; else -> it }
    }.joinToString("")

    /** Onde acaba a 1.ª coluna: um espaço grande separa-a dos valores por porção. */
    private fun firstColumnEnd(cells: List<Cell>): Double {
        val gap = 2 * median(cells.map { it.height })
        return cells.map { it.centerX }.sorted().zipWithNext().firstOrNull { (a, b) -> b - a > gap }?.let { (a, b) -> (a + b) / 2.0 } ?: Double.MAX_VALUE
    }

    private fun median(l: List<Int>) = if (l.isEmpty()) 0 else l.sorted()[l.size / 2]

    private fun findKcal(names: List<Line>, all: List<Line>, columnEnd: Double): Double? {
        fun kcal(text: String) = kcalRegex.find(text)?.let { digits(it.groupValues[1]).toDoubleOrNull() }
        names.firstNotNullOfOrNull { kcal(it.text) }?.let { return it }
        val column = all.filter { it.centerX < columnEnd }
        for (name in names.filter { it.right > it.left }) {
            // kJ e kcal podem estar em linhas separadas: a da esquerda é a de 100 g.
            column.filter { it.top >= name.top - name.height && it.top <= name.bottom + 2 * name.height }
                .sortedBy { it.left }.firstNotNullOfOrNull { kcal(it.text) }?.let { return it }
            // O número e "kcal" separados: "3378 kJ/822" e "kcal".
            kcal(column.filter { abs(it.centerY - name.yAt(it.centerX)) <= name.height * 0.6 }.sortedBy { it.left }.joinToString(" ") { it.text })?.let { return it }
        }
        // Energia sem a palavra "Energia" (ex.: "1569 kJ / 375 kcal" numa linha própria).
        return column.firstNotNullOfOrNull { kcal(it.text) }
    }

    /**
     * Vírgulas perdidas que só se descobrem pelas contas: "34 g" de proteína num leite com 37 kcal são 3,4 g.
     * Só mexe quando os valores lidos não podem estar certos e há uma única correção que bate certo.
     */
    private fun restoreCommas(read: Nutrients, candidates: Set<Nutrient>): Nutrients {
        var v = read
        fun move(n: Nutrient) { v[n]?.let { v = v.with(n, it / 10) } }

        val macros = listOf(Nutrient.FAT, Nutrient.CARBS, Nutrient.PROTEIN)
        val kcal = v.kcal
        if (kcal != null && macros.all { v[it] != null } && NutrientValidator.issues(v)[Nutrient.KCAL] != null) {
            val options = macros.filter { it in candidates }.fold(listOf(emptySet<Nutrient>())) { sets, n -> sets + sets.map { it + n } }
            options.filter { set ->
                val e = NutrientValidator.expectedKcal(set.fold(v) { x, n -> x.with(n, x[n]!! / 10) })
                e != null && abs(kcal - e) <= maxOf(10.0, kcal * 0.08)
            }.singleOrNull()?.forEach(::move)
        }
        if (Nutrient.SATURATES in candidates && v.fat.let { it != null && v.saturates!! > it && v.saturates!! / 10 <= it }) move(Nutrient.SATURATES)
        if (Nutrient.SUGARS in candidates && v.carbs.let { it != null && v.sugars!! > it && v.sugars!! / 10 <= it }) move(Nutrient.SUGARS)
        return v
    }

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

    /** Energia pelos macronutrientes (Regulamento UE 1169/2011: 9 kcal/g lípidos, 4 carboidratos e proteína, 2 fibra). */
    fun expectedKcal(v: Nutrients): Double? {
        return 9 * (v.fat ?: return null) + 4 * (v.carbs ?: return null) + 4 * (v.protein ?: return null) + 2 * (v.fiber ?: 0.0)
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

        val kcal = v.kcal
        val expected = expectedKcal(v)
        if (kcal != null && expected != null) {
            val diff = kotlin.math.abs(kcal - expected)
            if (diff > 40 && diff > expected * 0.2) flag(Nutrient.KCAL)
        }
        return out
    }
}
