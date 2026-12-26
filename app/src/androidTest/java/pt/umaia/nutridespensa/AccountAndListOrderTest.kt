package pt.umaia.nutridespensa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pt.umaia.nutridespensa.data.ManualShoppingItem
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.screens.LoginScreen
import pt.umaia.nutridespensa.ui.screens.RegisterError
import pt.umaia.nutridespensa.ui.screens.RegisterScreen
import pt.umaia.nutridespensa.ui.screens.ShoppingScreen
import pt.umaia.nutridespensa.ui.theme.NutriDespensaTheme

/** Registo de conta (sem falar com o Firebase) e ordem da lista de compras. */
@RunWith(AndroidJUnit4::class)
class AccountAndListOrderTest {
    @get:Rule val rule = createComposeRule()

    private fun field(i: Int) = rule.onAllNodes(hasSetTextAction())[i]
    private fun submit() = rule.onNode(hasText("Criar conta") and hasClickAction()).performClick()

    @Test fun accountIsOnlyCreatedWhenThePasswordsMatch() {
        val sent = mutableListOf<Pair<String, String>>()
        var createdEmail: String? = null
        var answer: RegisterError? = RegisterError(email = "Já existe uma conta com este e-mail.")
        rule.setContent {
            NutriDespensaTheme {
                RegisterScreen(true, onBack = {}, onCreate = { e, p, done -> sent += e to p; done(answer) }, onCreated = { createdEmail = it })
            }
        }
        submit()
        rule.onNodeWithText("Escreve o teu e-mail.").assertIsDisplayed()
        field(0).performTextInput("ana@exemplo.pt")
        field(1).performTextInput("segredo1")
        field(2).performTextInput("segredo2")
        submit()
        rule.onNodeWithText("As palavras-passe não são iguais.").assertIsDisplayed()
        assertEquals(0, sent.size)

        field(2).performTextClearance()
        field(2).performTextInput("segredo1")
        submit()
        // Um erro do servidor aparece no campo e não sai deste ecrã.
        rule.onNodeWithText("Já existe uma conta com este e-mail.").assertIsDisplayed()
        assertEquals(null, createdEmail)
        answer = null
        submit()
        assertEquals("ana@exemplo.pt", createdEmail)
        assertEquals("ana@exemplo.pt" to "segredo1", sent.last())
    }

    @Test fun withoutNetworkNothingIsSent() {
        var sent = 0
        rule.setContent { NutriDespensaTheme { RegisterScreen(false, onBack = {}, onCreate = { _, _, _ -> sent++ }, onCreated = {}) } }
        field(0).performTextInput("ana@exemplo.pt"); field(1).performTextInput("segredo1"); field(2).performTextInput("segredo1")
        submit()
        rule.onNodeWithText("É preciso rede para criar conta.").assertIsDisplayed()
        assertEquals(0, sent)
    }

    @Test fun loginOpensTheRegisterPageAndWelcomesTheNewAccount() {
        var opened: String? = null
        rule.setContent { NutriDespensaTheme { LoginScreen(true, "ana@exemplo.pt", accountCreated = true) { opened = it } } }
        rule.onNodeWithText("Conta criada. Entra com o teu e-mail e palavra-passe.").assertIsDisplayed()
        rule.onNodeWithText("ana@exemplo.pt").assertIsDisplayed()
        submit()
        assertEquals("ana@exemplo.pt", opened)
    }

    @Test fun checkedItemsGoToTheEndAndComeBack() {
        fun p(name: String) = Product(name, name, per100 = Nutrients(), source = Source.MANUAL, stock = Stock.TO_BUY)
        var products by mutableStateOf(listOf(p("Abacate"), p("Brócolos")))
        rule.setContent {
            NutriDespensaTheme {
                ShoppingScreen(emptyList(), products, listOf(ManualShoppingItem("m", "Pilhas", false)),
                    onCheck = { x, c -> products = products.map { if (it.id == x.id) it.copy(inCart = c) else it } },
                    onEdit = {}, onRemove = {}, onFinish = {}, onAddManual = {}, onCheckManual = { _, _ -> }, onDeleteManual = {})
            }
        }
        fun top(t: String) = rule.onNodeWithText(t).getUnclippedBoundsInRoot().top
        assertTrue(top("Abacate") < top("Brócolos"))
        rule.onNodeWithText("Abacate").performClick()
        rule.waitForIdle()
        assertTrue(top("Abacate") > top("Pilhas"))
        rule.onNodeWithText("Abacate").performClick()
        rule.waitForIdle()
        assertTrue(top("Abacate") < top("Brócolos"))
    }
}
