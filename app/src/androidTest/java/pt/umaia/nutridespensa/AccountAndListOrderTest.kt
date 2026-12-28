package pt.umaia.nutridespensa

import pt.umaia.nutridespensa.ui.screens.MOVE_DELAY_MILLIS
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.data.Meal
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.GenericFood
import androidx.compose.ui.test.performImeAction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.ui.BottomBar
import pt.umaia.nutridespensa.ui.Routes
import pt.umaia.nutridespensa.domain.StockRules
import androidx.compose.ui.test.onNodeWithContentDescription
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
import pt.umaia.nutridespensa.ui.screens.PantryScreen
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
        var signIn: String? = null
        var answer: RegisterError? = RegisterError(email = "Já existe uma conta com este e-mail.", taken = true)
        rule.setContent {
            NutriDespensaTheme {
                RegisterScreen(true, onBack = {}, onCreate = { e, p, done -> sent += e to p; done(answer) }, onCreated = { createdEmail = it }, onSignIn = { signIn = it })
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
        rule.onNodeWithText("Entrar com este e-mail").performClick()
        assertEquals("ana@exemplo.pt", signIn)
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
                    onEdit = {}, onRemove = {}, onFinish = {}, onAddProduct = {}, onCheckManual = { _, _ -> }, onDeleteManual = {})
            }
        }
        fun top(t: String) = rule.onNodeWithText(t).getUnclippedBoundsInRoot().top
        assertTrue(top("Abacate") < top("Brócolos"))
        rule.onNodeWithText("Abacate").performClick()
        rule.mainClock.advanceTimeBy(MOVE_DELAY_MILLIS + 100)
        rule.waitForIdle()
        assertTrue(top("Abacate") > top("Pilhas"))
        rule.onNodeWithText("Abacate").performClick()
        rule.mainClock.advanceTimeBy(MOVE_DELAY_MILLIS + 100)
        rule.waitForIdle()
        assertTrue(top("Abacate") < top("Brócolos"))
    }

    @Test fun bottomBarHasSettingsAndEveryLabelFits() {
        val tapped = mutableListOf<String>()
        rule.setContent {
            // Letra do telemóvel no máximo e ecrã de 360 dp de largura.
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NutriDespensaTheme { Column(Modifier.width(360.dp)) { BottomBar(Routes.SETTINGS) { tapped += it } } }
            }
        }
        listOf("Início", "Despensa", "Dieta", "Lista", "Definições").forEach { label ->
            val results = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            // Cada separador tem 65 dp num ecrã de 360 dp.
            val width = with(rule.density) { results.single().run { getLineRight(0) - getLineLeft(0) }.toDp() }
            assertTrue("“$label” tem $width", width <= 64.dp)
        }
        rule.onNodeWithText("Definições").performClick()
        assertEquals(listOf(Routes.SETTINGS), tapped)
    }

    @Test fun pantryProductsAreAddedToTheListAndStayInThePantry() {
        fun p(id: String, name: String, extra: Int = 0) =
            Product(id, name, per100 = Nutrients(kcal = 100.0), source = Source.MANUAL, stock = Stock.HAVE, quantity = 2, extraToBuy = extra)
        var products by mutableStateOf(listOf(p("a", "Arroz"), p("b", "Bolachas"), p("c", "Café", extra = 1)))
        rule.setContent {
            NutriDespensaTheme {
                ShoppingScreen(emptyList(), products, emptyList(), { _, _ -> }, {}, {}, {}, {}, { _, _ -> }, {}, onAddFromPantry = { units ->
                    products = products.map { x -> units[x.id]?.let { StockRules.buyMore(x, it) } ?: x }
                })
            }
        }
        rule.onNodeWithText("+ Adicionar da despensa").performClick()
        rule.onNodeWithText("Já está na lista").assertIsDisplayed()
        rule.onNodeWithText("Arroz").performClick()
        rule.onNodeWithContentDescription("Mais uma unidade").performClick()
        rule.onNodeWithText("Adicionar à lista (1)").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Arroz").assertIsDisplayed()
        rule.onNodeWithText("Bolachas").assertDoesNotExist()
        assertEquals(listOf(2, 0, 1), products.map { it.extraToBuy })
        assertTrue(products.all { it.stock == Stock.HAVE && it.quantity == 2 })
    }

    @Test fun newProductButtonOpensTheSameScreenAsThePantry() {
        var opened = 0
        rule.setContent {
            NutriDespensaTheme { ShoppingScreen(emptyList(), emptyList(), emptyList(), { _, _ -> }, {}, {}, {}, { opened++ }, { _, _ -> }, {}) }
        }
        rule.onNodeWithText("+ Item à mão").assertDoesNotExist()
        rule.onNodeWithText("+ Adicionar novo produto").performClick()
        assertEquals(1, opened)
    }

    @Test fun cartButtonExplainsTheSum() {
        val milk = Product("l", "Leite", per100 = Nutrients(kcal = 46.0), source = Source.MANUAL, stock = Stock.HAVE, quantity = 2, extraToBuy = 3)
        rule.setContent { NutriDespensaTheme { PantryScreen(listOf(milk), {}, {}, {}, {}) } }
        rule.onNodeWithContentDescription("Leite acabou, adicionar à lista de compras").performClick()
        rule.onNodeWithText("Na lista de compras ficam 5: 2 da despensa e 3 que já lá estavam.", substring = true).assertIsDisplayed()
    }

    @Test fun lastKeyOfTheKeyboardSubmitsTheForm() {
        var sent = 0
        rule.setContent { NutriDespensaTheme { RegisterScreen(true, onBack = {}, onCreate = { _, _, _ -> sent++ }, onCreated = {}) } }
        val f = rule.onAllNodes(hasSetTextAction())
        f[0].performTextInput("ana@exemplo.pt"); f[1].performTextInput("segredo123"); f[2].performTextInput("segredo123")
        f[2].performImeAction()
        assertEquals(1, sent)
    }

    @Test fun insaFoodOfADietIsOnTheListUntilItIsAtHome() {
        val rice = GenericFood("r", "Arroz branco", "Cereais", Nutrients(kcal = 130.0))
        val diet = Diet("d", "Dieta 1", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.INSA, "r", rice.name, 150.0)))))
        var products by mutableStateOf(emptyList<Product>())
        rule.setContent { NutriDespensaTheme {
            ShoppingScreen(listOf(diet), products, emptyList(), { _, _ -> }, {}, {}, {}, {}, { _, _ -> }, {},
                generic = mapOf("r" to rice), onHaveAtHome = { products = listOf(StockRules.bought(it)) })
        } }
        rule.onNodeWithText("150 g · 1 dieta".nb()).assertIsDisplayed()
        rule.onNodeWithContentDescription("Tirar Arroz branco da lista").performClick()
        rule.onNodeWithText("“Dieta 1”", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Já tenho").performClick()
        rule.onNodeWithText("Arroz branco").assertDoesNotExist()
        assertEquals(Stock.HAVE, products.single().stock)
    }
}
