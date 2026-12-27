package pt.umaia.nutridespensa.domain

import java.text.Normalizer

/** Pesquisa por nome sem ligar a acentos nem a maiúsculas: “pao” encontra “Pão”. */
object Search {
    private val marks = Regex("\\p{M}+")
    private fun plain(s: String) = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(marks, "")

    fun same(a: String, b: String): Boolean = plain(a) == plain(b)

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
