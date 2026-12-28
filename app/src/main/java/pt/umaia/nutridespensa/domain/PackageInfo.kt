package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Stock

/** Conteúdo de uma embalagem, sempre em g ou ml (ex.: "4 x 125 g" → 500 g; "1,5 L" → 1500 ml). */
data class PackageSize(val amount: Double, val unit: String) {

    companion object {
        private val amountRegex = Regex(
            "(?<![\\d.,])(?:(\\d{1,2})\\s*[x×]\\s*)?(\\d{1,4}(?:[.,]\\d{1,3})?)\\s*(kg|gr|g|ml|cl|dl|litros?|l)(?![a-z0-9])"
        )
        private val netWeight = Regex("peso\\s*(liq|net)|net\\s*(weight|wt)|conteudo\\s*liq|quantidade\\s*liq|volume\\s*liq")
        private val portion = Regex("porcao|porcoes|dose|serving|unidade")

        /** Primeira quantidade encontrada num texto curto (ex.: o campo "quantity" do Open Food Facts). */
        fun parse(text: String): PackageSize? =
            amountRegex.findAll(LabelParser.normalize(text)).firstNotNullOfOrNull(::toSize)

        /**
         * Procura o peso total nas linhas lidas do rótulo:
         *   1. junto de "peso líquido" (na mesma linha, à direita ou na linha logo abaixo);
         *   2. senão, uma linha só com a quantidade ("500 g ℮", "4 x 125 g", "1 kg").
         * As quantidades da tabela nutricional (valores, "por 100 g", porções) são ignoradas.
         */
        fun fromLabel(lines: List<LabelParser.Line>): PackageSize? {
            lines.forEachIndexed { i, line ->
                val norm = LabelParser.normalize(line.text)
                val key = netWeight.find(norm) ?: return@forEachIndexed
                parse(norm.substring(key.range.last + 1))?.let { return it }
                val hasBoxes = line.right > line.left
                val near = if (hasBoxes) lines.filter {
                    it !== line && it.centerY >= line.top && it.top <= line.bottom + line.height &&
                        it.right >= line.left && it.left <= line.right + 6 * line.height
                }.sortedBy { kotlin.math.abs(it.centerY - line.centerY) } else listOfNotNull(lines.getOrNull(i + 1))
                near.firstNotNullOfOrNull { onlyAmount(it.text)?.first }?.let { return it }
            }
            val mentionsPortion = lines.any { portion.containsMatchIn(LabelParser.normalize(it.text)) }
            return lines.firstNotNullOfOrNull { l ->
                val (size, explicit) = onlyAmount(l.text) ?: return@firstNotNullOfOrNull null
                // Sem mais indicações, até 100 g pode ser um valor da tabela e acima disso pode ser a porção.
                size.takeIf { explicit || (it.amount > 100 && !mentionsPortion) }
            }
        }

        /** Quantidade se a linha não tiver mais nada. O 2.º valor diz se é claramente uma embalagem (℮, kg, L, "4 x"). */
        private fun onlyAmount(text: String): Pair<PackageSize, Boolean>? {
            val norm = LabelParser.normalize(text).trim()
            val m = amountRegex.find(norm) ?: return null
            if (m.range.first != 0) return null
            val rest = norm.substring(m.range.last + 1).trim(' ', '.', ':')
            if (rest !in listOf("", "e", "℮")) return null
            val size = toSize(m) ?: return null
            val explicit = rest.isNotEmpty() || m.groupValues[1].isNotEmpty() || m.groupValues[3].let { it == "kg" || it.startsWith("l") }
            return size to explicit
        }

        private fun toSize(m: MatchResult): PackageSize? {
            val (count, number, unit) = m.destructured
            val small = unit in listOf("g", "gr", "ml")
            // "1.000 g" é mil gramas, mas "1,000 kg" é um quilo.
            val thousands = small && Regex("\\d{1,3}[.,]\\d{3}").matches(number)
            val n = (if (thousands) number.replace(Regex("[.,]"), "") else number.replace(',', '.')).toDoubleOrNull() ?: return null
            val factor = when (unit) { "kg" -> 1000.0; "cl" -> 10.0; "dl" -> 100.0; "g", "gr", "ml" -> 1.0; else -> 1000.0 }
            val total = Math.round(n * factor * (count.toIntOrNull() ?: 1) * 100) / 100.0
            if (total <= 0) return null
            return PackageSize(total, if (unit in listOf("kg", "g", "gr")) "g" else "ml")
        }
    }
}

/** Medidas que o utilizador pode escolher. O produto é sempre guardado em g ou ml ([base]). */
enum class Measure(val label: String, val base: String, val factor: Double) {
    G("g", "g", 1.0), KG("kg", "g", 1000.0), ML("ml", "ml", 1.0), L("L", "ml", 1000.0);

    companion object {
        /** Medida mais natural para mostrar um valor guardado: 1500 g → kg, 330 ml → ml. */
        fun forAmount(amount: Double?, base: String): Measure {
            val big = amount != null && amount >= 1000
            return if (base == "ml") (if (big) L else ML) else (if (big) KG else G)
        }
    }
}

/** Mudanças entre “Tenho” e “Por comprar”. O mesmo produto pode estar nos dois ao mesmo tempo. */
object StockRules {
    const val MAX = 99
    private fun plus(a: Int, b: Int) = (a + b).coerceAtMost(MAX)

    /** Comprou: o que estava por comprar junta-se ao que já há em casa. */
    fun bought(p: Product): Product =
        if (p.stock == Stock.TO_BUY) p.copy(stock = Stock.HAVE, extraToBuy = 0, inCart = false, unitsChosen = false)
        else p.copy(quantity = plus(p.quantity, p.extraToBuy), extraToBuy = 0, inCart = false, unitsChosen = false)

    /** Botões “−” e “+” da despensa: mais ou menos uma embalagem, nunca abaixo de 1. */
    fun changeQuantity(p: Product, delta: Int): Product = p.copy(quantity = (p.quantity + delta).coerceIn(1, MAX))

    /** Botão do carrinho na despensa: passa a estar só por comprar. As unidades de casa juntam-se às que já estavam na lista. */
    fun ranOut(p: Product): Product =
        if (p.stock == Stock.TO_BUY) p
        else p.copy(stock = Stock.TO_BUY, quantity = plus(p.quantity, p.extraToBuy), extraToBuy = 0, inCart = false)

    /** Lista de compras, “Adicionar da despensa”: quer comprar mais, mas continua a tê-lo em casa. */
    fun buyMore(p: Product, units: Int): Product =
        if (p.stock == Stock.TO_BUY) p else p.copy(extraToBuy = units.coerceIn(1, MAX), inCart = false, unitsChosen = true)

    /** Lista de compras: muda só as embalagens a comprar. */
    fun withUnitsToBuy(p: Product, units: Int): Product = units.coerceIn(1, MAX).let {
        if (p.stock == Stock.TO_BUY) p.copy(quantity = it, unitsChosen = true) else p.copy(extraToBuy = it, unitsChosen = true)
    }

    /** Alimentos da tabela INSA compram-se muitas vezes a peso (batatas, cenouras). Só enquanto não houver em casa, para não mudar o que lá está. */
    fun canWeigh(p: Product) = p.source == Source.INSA && p.stock == Stock.TO_BUY && p.packageUnit == "g"

    /** Lista de compras: quer [grams] ao todo, em vez de um número de unidades. */
    fun withWeightToBuy(p: Product, grams: Double): Product = p.copy(packageAmount = grams, packageUnit = "g", quantity = 1, unitsChosen = true)

    /** Lista de compras: volta a contar em unidades um alimento que estava a peso. */
    fun withoutWeight(p: Product): Product = if (canWeigh(p)) p.copy(packageAmount = null) else p

    /** Editar produto: quantos há em casa e quantos faltam comprar. Se não houver nenhum em casa, fica só por comprar. */
    fun withUnits(have: Int, toBuy: Int): Units =
        if (have > 0) Units(Stock.HAVE, have.coerceAtMost(MAX), toBuy.coerceIn(0, MAX))
        else Units(Stock.TO_BUY, toBuy.coerceIn(1, MAX), 0)

    data class Units(val stock: Stock, val quantity: Int, val extraToBuy: Int)

    /** “Compras feitas”: só os produtos marcados na lista passam para a despensa. */
    fun finishShopping(products: List<Product>): List<Product> =
        products.filter { it.inCart && it.unitsToBuy > 0 }.map(::bought)

    data class Merge(val product: Product, val note: String)

    /** O que fazer quando se lê o código de um produto que já existe na despensa. */
    fun addAgain(p: Product, adding: Stock): Merge = when {
        // Já há em casa e quer comprar mais: continua em “Tenho” e entra também em “Por comprar”.
        p.stock == Stock.HAVE && adding == Stock.TO_BUY -> {
            val n = plus(p.extraToBuy, 1)
            Merge(p.copy(extraToBuy = n), "Já tens ${p.quantity} em casa. Fica também em “Por comprar”: $n.")
        }
        p.stock == adding -> {
            val n = plus(p.quantity, 1)
            Merge(p.copy(quantity = n),
                (if (adding == Stock.HAVE) "Já tens este produto." else "Este produto já estava por comprar.") +
                    " Somámos 1 unidade: de ${p.quantity} para $n.")
        }
        // Estava por comprar e agora chegou a casa: as unidades são as mesmas.
        else -> Merge(bought(p), "Este produto estava por comprar. Passa para a despensa.")
    }

    /** O mesmo código pode vir com ou sem zeros à esquerda (UPC-A tem 12 números, EAN-13 tem 13). */
    fun sameBarcode(a: String?, b: String?): Boolean =
        !a.isNullOrBlank() && !b.isNullOrBlank() && a.trimStart('0') == b.trimStart('0')
}

/** Validação de códigos de barras escritos à mão. */
object BarcodeValidator {
    /** Devolve a mensagem de erro, ou null se o código estiver certo (EAN-8, UPC-A, EAN-13). */
    fun validate(code: String): String? = when {
        code.isEmpty() || !code.all { it in '0'..'9' } -> "Escreve só os números do código."
        code.length !in listOf(8, 12, 13) -> "O código tem 8, 12 ou 13 números (escreveste ${code.length})."
        !checkDigitOk(code) -> "O código não está certo. Confirma os números."
        else -> null
    }

    /** O último número é calculado a partir dos outros, por isso apanha quase todos os enganos. */
    private fun checkDigitOk(code: String): Boolean {
        val sum = code.dropLast(1).reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 3 else 1 }.sum()
        return (10 - sum % 10) % 10 == code.last() - '0'
    }
}
