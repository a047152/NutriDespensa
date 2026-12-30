package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AccountRulesTest {
    @Test fun emailMustLookLikeAnAddress() {
        assertNull(AccountRules.emailError(" ana@exemplo.pt "))
        listOf("", "ana", "ana@", "ana@exemplo", "ana @exemplo.pt", "@exemplo.pt", "a@b@c.pt").forEach { assertNotNull(it, AccountRules.emailError(it)) }
    }

    @Test fun passwordNeedsSixCharactersAndAnEqualConfirmation() {
        assertNotNull(AccountRules.passwordError("12345"))
        assertNull(AccountRules.passwordError("123456"))
        assertEquals("Repete a palavra-passe.", AccountRules.confirmError("abcdef", ""))
        assertEquals("As palavras-passe não são iguais.", AccountRules.confirmError("abcdef", "abcdeF"))
        assertNull(AccountRules.confirmError("abcdef", "abcdef"))
    }
}
