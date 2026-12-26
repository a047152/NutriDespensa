package pt.umaia.nutridespensa.domain

/** Regras do registo de uma conta nova. Devolvem o que está mal, ou null se estiver bem. */
object AccountRules {
    /** Mínimo aceite pelo Firebase Authentication. */
    const val MIN_PASSWORD = 6

    // Simples de propósito: quem decide se o endereço existe é o Firebase.
    private val email = Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@.]{2,}")

    fun emailError(value: String): String? = when {
        value.isBlank() -> "Escreve o teu e-mail."
        !email.matches(value.trim()) -> "E-mail inválido."
        else -> null
    }

    fun passwordError(value: String): String? = when {
        value.isEmpty() -> "Escolhe uma palavra-passe."
        value.length < MIN_PASSWORD -> "Mínimo $MIN_PASSWORD caracteres."
        else -> null
    }

    fun confirmError(password: String, confirm: String): String? = when {
        confirm.isEmpty() -> "Repete a palavra-passe."
        confirm != password -> "As palavras-passe não são iguais."
        else -> null
    }
}
