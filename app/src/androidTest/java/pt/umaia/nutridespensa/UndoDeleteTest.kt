package pt.umaia.nutridespensa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.ManualShoppingItem
import pt.umaia.nutridespensa.data.Meal
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.ui.Field
import pt.umaia.nutridespensa.ui.screens.DayEditorScreen
import pt.umaia.nutridespensa.ui.screens.ShoppingScreen
import pt.umaia.nutridespensa.ui.MessageHost
import pt.umaia.nutridespensa.ui.rememberMessages
import pt.umaia.nutridespensa.ui.screens.PantryScreen
import pt.umaia.nutridespensa.ui.theme.NutriDespensaTheme

/** Apagar na Despensa e anular, com produtos de teste em memória (não usa a conta nem a Firestore). */
class UndoDeleteTest {

    @get:Rule val rule = createComposeRule()

    private fun product(name: String) = Product(name, name, per100 = Nutrients(), source = Source.MANUAL, stock = Stock.HAVE)
    private val products = mutableStateListOf(product("Arroz"), product("Atum"), product("Massa"))

    private val ranOut = mutableListOf<String>()

    private fun show() = rule.setContent {
        NutriDespensaTheme {
            val messages = rememberMessages()
            Box {
                PantryScreen(products.sortedBy { it.name }, {}, {}, { ranOut += it.name }, { p ->
                    products.remove(p)
                    messages.showDeleted(p) { products.add(it) }
                })
                MessageHost(messages, Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp))
            }
        }
    }

    private fun delete(name: String) {
        rule.onNodeWithContentDescription("Apagar $name").performClick()
        rule.onNodeWithText("Apagar").performClick()
        rule.waitForIdle()
    }

    @Test fun undoBringsTheRowBackAndItCanBeDeletedAgain() {
        show()
        delete("Atum")
        assertEquals(listOf("Arroz", "Massa"), products.map { it.name })
        rule.onNodeWithText("«Atum» apagado").assertIsDisplayed()

        rule.onNodeWithText("Anular").performClick()
        rule.waitForIdle()
        assertEquals(3, products.size)
        rule.onNodeWithText("Atum").assertIsDisplayed()
        delete("Atum")
        assertEquals(2, products.size)
    }

    @Test fun trashButtonAsksBeforeDeleting() {
        show()
        rule.onNodeWithContentDescription("Apagar Atum").performClick()
        rule.onNodeWithText("Apagar «Atum»?").assertIsDisplayed()
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals(3, products.size)

        rule.onNodeWithContentDescription("Apagar Atum").performClick()
        rule.onNodeWithText("Apagar").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Arroz", "Massa"), products.map { it.name })
        rule.onNodeWithText("«Atum» apagado").assertIsDisplayed()
    }

    @Test fun cartButtonAsksBeforeMovingToTheShoppingList() {
        show()
        rule.onNodeWithContentDescription("Atum acabou, adicionar à lista de compras").performClick()
        rule.onNodeWithText("«Atum» acabou?").assertIsDisplayed()
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals(emptyList<String>(), ranOut)

        rule.onNodeWithContentDescription("Atum acabou, adicionar à lista de compras").performClick()
        rule.onNodeWithText("Adicionar à lista").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Atum"), ranOut)
    }

    @Test fun swipingNoLongerDeletes() {
        show()
        rule.onNodeWithText("Atum").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(3, products.size)
    }

    @Test fun dietFoodIsRemovedWithTheTrashButton() {
        val removed = mutableListOf<Pair<Int, Int>>()
        val diet = Diet("d", "Dieta 1", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.PANTRY, "Atum", "Atum", 80.0)))))
        rule.setContent {
            NutriDespensaTheme {
                DayEditorScreen(diet, Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0),
                    FoodCatalog(products.associateBy { it.id }, emptyMap()), emptyList(), true,
                    onBack = {}, onSave = {}, onRemoveItem = { m, i -> removed += m to i }, onAnalyze = {}, onNewProductToBuy = {})
            }
        }
        rule.onNodeWithContentDescription("Remover Atum").performClick()
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals(0, removed.size)
        rule.onNodeWithContentDescription("Remover Atum").performClick()
        rule.onNodeWithText("Remover").performClick()
        rule.waitForIdle()
        assertEquals(listOf(0 to 0), removed)
    }

    @Test fun manualShoppingItemAsksBeforeDeleting() {
        val deleted = mutableListOf<String>()
        rule.setContent {
            NutriDespensaTheme {
                ShoppingScreen(emptyList(), emptyList(), listOf(ManualShoppingItem("m1", "Guardanapos", false)),
                    onCheck = { _, _ -> }, onEdit = {}, onRemove = {}, onFinish = {}, onAddManual = {},
                    onCheckManual = { _, _ -> }, onDeleteManual = { deleted += it.id })
            }
        }
        rule.onNodeWithContentDescription("Apagar Guardanapos").performClick()
        rule.onNodeWithText("Apagar «Guardanapos»?").assertIsDisplayed()
        rule.onNodeWithText("Cancelar").performClick()
        rule.waitForIdle()
        assertEquals(emptyList<String>(), deleted)
        rule.onNodeWithContentDescription("Apagar Guardanapos").performClick()
        rule.onNodeWithText("Apagar").performClick()
        rule.waitForIdle()
        assertEquals(listOf("m1"), deleted)
    }

    @Test fun passwordCanBeShownAndHidden() {
        rule.setContent { NutriDespensaTheme { Field("Palavra-passe", "segredo", {}, password = true) } }
        // O que se vê no campo (o valor interno é sempre o texto verdadeiro).
        fun visible() = rule.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals("•••••••", visible())
        rule.onNodeWithContentDescription("Mostrar palavra-passe").performClick()
        rule.waitForIdle()
        assertEquals("segredo", visible())
        rule.onNodeWithContentDescription("Esconder palavra-passe").performClick()
        rule.waitForIdle()
        assertEquals("•••••••", visible())
    }

    @Test fun undoRestoresEveryProductDeletedInARow() {
        show()
        delete("Atum")
        delete("Massa")
        rule.onNodeWithText("2 produtos apagados").assertIsDisplayed()
        rule.onNodeWithText("Anular").performClick()
        rule.waitForIdle()
        assertEquals(setOf("Arroz", "Atum", "Massa"), products.map { it.name }.toSet())
    }
}
