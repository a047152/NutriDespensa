package pt.umaia.nutridespensa.domain

import java.text.Normalizer

/** Pesquisa por nome sem ligar a acentos nem a maiúsculas: “pao” encontra “Pão”. */
object Search {
    private val marks = Regex("\\p{M}+")
    private fun plain(s: String) = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(marks, "")

    fun same(a: String, b: String): Boolean = plain(a) == plain(b)

    fun matches(query: String, vararg texts: String?): Boolean =
        query.isBlank() || plain(query) in plain(texts.filterNotNull().joinToString(" "))
}
