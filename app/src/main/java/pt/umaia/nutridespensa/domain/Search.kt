package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Product
import java.text.Normalizer

/** O nome como se mostra. Só a tabela INSA separa a preparação; “Feijão cozido” escrito pela pessoa fica como está. */
val Product.displayName: String get() = if (source == Source.INSA) Search.displayName(name) else name

/** Pesquisa por nome sem ligar a acentos nem a maiúsculas: “pao” encontra “Pão”. */
object Search {
    private val marks = Regex("\\p{M}+")
    private fun plain(s: String) = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(marks, "")

    fun same(a: String, b: String): Boolean = plain(a) == plain(b)

    private val preparation = Regex(",?\\s+(cozid[oa]s?|grelhad[oa]s?|assad[oa]s?|cru[as]?s?)$", RegexOption.IGNORE_CASE)
    private val detail = Regex("\\s*\\(([^()]+)\\)$")

    /**
     * Separa o nome de um alimento INSA da forma como foi preparado: “Batata, cozida” dá “Batata” e “cozida”.
     * Na loja compra-se a batata, por isso na lista de compras a preparação fica em segundo plano.
     */
    fun splitPreparation(name: String): Pair<String, String?> {
        val m = preparation.find(name.trim()) ?: return name.trim() to null
        val food = name.trim().removeRange(m.range)
        val how = m.groupValues[1].lowercase()
        // “Massa (esparguete), cozida”: junta tudo num só parêntese.
        val kind = detail.find(food) ?: return food to how
        return food.removeRange(kind.range) to "${kind.groupValues[1]}, $how"
    }

    /** “Batata, cozida” mostra-se “Batata (cozida)” em todos os ecrãs. */
    fun displayName(name: String): String = splitPreparation(name).let { (n, p) -> if (p == null) n else "$n ($p)" }

    /** Um nome maior do que isto enche três linhas e empurra os botões. */
    const val MAX_PRODUCT_NAME = 60

    /** Ao escrever, para nos 60. Um produto antigo com mais pode ficar como está, e escrever a meio nunca corta o fim. */
    fun limitName(old: String, new: String): String = when {
        new.length <= maxOf(MAX_PRODUCT_NAME, old.length) -> new
        new.startsWith(old) -> new.take(maxOf(MAX_PRODUCT_NAME, old.length))
        else -> old
    }

    /** Um nome comprido do Open Food Facts, cortado no fim de uma palavra. */
    fun shortName(name: String): String =
        if (name.length <= MAX_PRODUCT_NAME) name
        else name.take(MAX_PRODUCT_NAME + 1).substringBeforeLast(' ').take(MAX_PRODUCT_NAME).trimEnd(' ', ',', '-', '·')

    private val digits = Regex("\\d+")
    /** Para ordenar: sem acentos nem maiúsculas (“Água” antes de “Arroz”) e com “Dieta 2” antes de “Dieta 10”. */
    fun sortKey(s: String): String = plain(s).replace(digits) { it.value.padStart(6, '0') }

    /** Os resultados mais prováveis primeiro: nomes que começam pelo que se escreveu, depois palavras que começam, depois o resto. */
    fun <T> ranked(items: List<T>, query: String, name: (T) -> String): List<T> {
        val q = plain(query)
        if (q.isEmpty()) return items
        return items.sortedWith(compareBy({
            val n = plain(name(it))
            if (n.startsWith(q)) 0 else if (" $q" in n) 1 else 2
        }, { sortKey(name(it)) }))
    }

    fun matches(query: String, vararg texts: String?): Boolean =
        query.isBlank() || plain(query) in plain(texts.filterNotNull().joinToString(" "))
}
