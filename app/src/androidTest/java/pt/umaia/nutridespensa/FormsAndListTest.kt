package pt.umaia.nutridespensa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import pt.umaia.nutridespensa.data.Activity
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.ManualShoppingItem
import pt.umaia.nutridespensa.data.Meal
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Profile
import pt.umaia.nutridespensa.data.Sex
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.domain.FoodCatalog
import pt.umaia.nutridespensa.domain.Suggestion
import pt.umaia.nutridespensa.domain.SuggestionEngine
import pt.umaia.nutridespensa.ui.ProductDraft
import pt.umaia.nutridespensa.ui.SuggestionSession
import pt.umaia.nutridespensa.ui.screens.AnalysisScreen
import pt.umaia.nutridespensa.ui.screens.ConfirmScreen
import pt.umaia.nutridespensa.ui.screens.DayEditorScreen
import pt.umaia.nutridespensa.ui.screens.DaysScreen
import pt.umaia.nutridespensa.ui.screens.GoalsScreen
import pt.umaia.nutridespensa.ui.screens.PantryScreen
import pt.umaia.nutridespensa.ui.screens.ProfileScreen
import pt.umaia.nutridespensa.ui.screens.ShoppingScreen
import pt.umaia.nutridespensa.ui.screens.SuggestionsScreen
import pt.umaia.nutridespensa.ui.theme.NutriDespensaTheme

/** Formulários, lista de compras e nomes dos botões, com dados de teste em memória (não usa a conta). */
class FormsAndListTest {

    @get:Rule val rule = createComposeRule()

    private val nutella = Product("n", "Nutella", per100 = Nutrients(539.0, 30.9, 10.6, 57.5, 56.3, 0.0, 6.3, 0.107),
        source = Source.MANUAL, stock = Stock.HAVE)
    private val profile = Profile(25, Sex.FEMALE, 165.0, 60.0, Activity.LIGHT)

    @Test fun pantryAddButtonHasASpokenName() {
        var added = 0
        rule.setContent { NutriDespensaTheme { PantryScreen(listOf(nutella), { added++ }, {}, {}, {}) } }
        rule.onNodeWithContentDescription("Adicionar produto").performClick()
        assertEquals(1, added)
    }

    @Test fun newDietButtonHasASpokenNameAndSuggestsAFreeName() {
        val catalog = FoodCatalog(emptyMap(), emptyMap())
        rule.setContent { NutriDespensaTheme { DaysScreen(listOf(Diet.empty("b", "Dieta 2")), "b", catalog, {}, {}, {}, {}) } }
        rule.onNodeWithContentDescription("Nova dieta").performClick()
        rule.onNodeWithText("Dieta 3").assertIsDisplayed()
    }

    @Test fun onlyTheCalendarButtonActivatesADiet() {
        val diets = listOf(Diet.empty("a", "Dieta 1"), Diet.empty("b", "Dieta 2"))
        var active by mutableStateOf("a")
        val opened = mutableListOf<String>()
        rule.setContent {
            NutriDespensaTheme {
                DaysScreen(diets, active, FoodCatalog(emptyMap(), emptyMap()),
                    onOpen = { opened += it.id }, onActivate = { active = it.id }, onCreate = {}, onDelete = {})
            }
        }
        rule.onNodeWithText("Dieta 2").performClick()
        assertEquals(listOf("b"), opened)
        assertEquals("a", active)
        rule.onNodeWithContentDescription("Usar Dieta 2 hoje").performClick()
        assertEquals("b", active)
        assertEquals(listOf("b"), opened)
        rule.onNodeWithContentDescription("Dieta 2 é a dieta de hoje").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Usar Dieta 1 hoje").assertIsDisplayed()
    }

    @Test fun foodStartsAtANormalPortion() {
        rule.setContent {
            NutriDespensaTheme {
                DayEditorScreen(Diet.empty("d", "Dieta 1"), Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0),
                    FoodCatalog(mapOf("n" to nutella), emptyMap()), emptyList(), true,
                    onBack = {}, onSave = {}, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {})
            }
        }
        rule.onAllNodesWithText("+ Adicionar alimento").onFirst().performClick()
        rule.onNodeWithText("Nutella").performClick()
        rule.onNodeWithText("30").assertIsDisplayed()
    }

    @Test fun shoppingListExplainsItselfOnlyWhenEmpty() {
        var manual by mutableStateOf(emptyList<ManualShoppingItem>())
        rule.setContent {
            NutriDespensaTheme {
                ShoppingScreen(emptyList(), emptyList(), manual,
                    onCheck = { _, _ -> }, onEdit = {}, onRemove = {}, onFinish = {}, onAddManual = {},
                    onCheckManual = { _, _ -> }, onDeleteManual = {})
            }
        }
        rule.onNodeWithText("marca o que já compraste", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Partilhar").assertDoesNotExist()
        manual = listOf(ManualShoppingItem("m", "Guardanapos", false))
        rule.waitForIdle()
        rule.onNodeWithText("marca o que já compraste", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Partilhar").assertIsDisplayed()
        rule.onNodeWithText("Compras feitas").assertIsDisplayed()
    }

    @Test fun profileErrorAppearsAfterLeavingTheField() {
        var next = 0
        rule.setContent { NutriDespensaTheme { ProfileScreen(profile, {}, editing = true) { next++ } } }
        rule.onNodeWithText("1 de 2").assertDoesNotExist()
        rule.onNodeWithText("Feminino").assertHeightIsAtLeast(48.dp)
        val height = rule.onNodeWithText("165")
        height.performClick()
        height.performTextClearance()
        rule.onNode(hasSetTextAction() and androidx.compose.ui.test.isFocused()).performTextInput("16")
        rule.onNodeWithText("Tem de estar entre 120 e 230 cm.").assertDoesNotExist()
        rule.onNodeWithText("60").performClick()
        rule.onNodeWithText("Tem de estar entre 120 e 230 cm.").assertIsDisplayed()
        rule.onNodeWithText("Seguinte").performClick()
        assertEquals(0, next)
    }

    @Test fun editingGoalsSavesChanges() {
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, null, null, {}, editing = true) { _, _ -> } } }
        rule.onNodeWithText("2 de 2").assertDoesNotExist()
        rule.onNodeWithText("Guardar alterações").assertIsDisplayed()
    }

    @Test fun missingNameIsOnlyShownAfterTouchingTheField() {
        var draft by mutableStateOf(ProductDraft(source = Source.MANUAL, stock = Stock.HAVE))
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, true, false, { draft = it(draft) }, {}, {}, {}) } }
        rule.onNodeWithText("Falta o nome").assertDoesNotExist()
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Pão")
        rule.onNodeWithText("Pão").performTextClearance()
        rule.onNodeWithText("Falta o nome").assertIsDisplayed()
    }

    @Test fun productFormHasNoOriginTag() {
        var draft by mutableStateOf(ProductDraft(source = Source.MANUAL, stock = Stock.HAVE))
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, true, false, { draft = it(draft) }, {}, {}, {}) } }
        // A etiqueta tinha “· por 100 g” em todas as origens; o título “Valores por 100 g” fica.
        for (source in Source.entries) for (id in listOf(null, "x")) {
            draft = draft.copy(source = source, editingId = id)
            rule.waitForIdle()
            rule.onNodeWithText(if (id == null) "Confirmar valores" else "Editar produto").assertIsDisplayed()
            rule.onNodeWithText("· por 100", substring = true).assertDoesNotExist()
        }
    }

    @Test fun dietWarnsAboutFoodThatRanOut() {
        var opened = 0
        var product by mutableStateOf(nutella)
        val diet = Diet("d", "Dieta 1", listOf(Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "n", "Nutella", 30.0)))))
        rule.setContent {
            NutriDespensaTheme {
                DayEditorScreen(diet, Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0),
                    FoodCatalog(mapOf("n" to product), emptyMap()), emptyList(), true,
                    onBack = {}, onSave = {}, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {}, onSubstitutes = { opened++ })
            }
        }
        rule.onNodeWithText("Ver substitutos").assertDoesNotExist()
        product = nutella.copy(stock = Stock.TO_BUY)
        rule.waitForIdle()
        rule.onNodeWithText("Não tens em casa", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Ver substitutos").performClick()
        assertEquals(1, opened)
    }

    @Test fun pantryQuantityButtonsStopAtOneUnit() {
        var product by mutableStateOf(nutella.copy(quantity = 1))
        var edited = 0
        rule.setContent {
            NutriDespensaTheme {
                PantryScreen(listOf(product), {}, { edited++ }, {}, {}, onQuantity = { p, d -> product = p.copy(quantity = p.quantity + d) })
            }
        }
        rule.onNodeWithContentDescription("Menos uma unidade de Nutella").assertIsNotEnabled().performClick()
        assertEquals(1, product.quantity)
        assertEquals(0, edited)
        rule.onNodeWithContentDescription("Mais uma unidade de Nutella").performClick()
        assertEquals(2, product.quantity)
        rule.onNodeWithContentDescription("Menos uma unidade de Nutella").assertIsEnabled().performClick()
        assertEquals(1, product.quantity)
        rule.onNodeWithContentDescription("Menos uma unidade de Nutella").assertIsNotEnabled()
    }

    @Test fun dietItemIsReplacedOnlyAfterConfirming() {
        val butter = nutella.copy(id = "m", name = "Creme de avelã")
        val toBuy = nutella.copy(id = "c", name = "Compota", stock = Stock.TO_BUY)
        val diet = Diet("d", "Dieta 1", listOf(
            Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "n", "Nutella", 30.0))),
            Meal("Jantar", listOf(DietItem(ItemOrigin.PANTRY, "c", "Compota", 30.0)))))
        val replaced = mutableListOf<String>()
        rule.setContent {
            NutriDespensaTheme {
                DayEditorScreen(diet, Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0),
                    FoodCatalog(listOf(nutella, butter, toBuy).associateBy { it.id }, emptyMap()), emptyList(), true,
                    onBack = {}, onSave = {}, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {},
                    onReplaceItem = { mi, ii, new -> replaced += "$mi-$ii-${new.name}" })
            }
        }
        // Só as exceções têm etiqueta.
        rule.onNodeWithText("Despensa").assertDoesNotExist()
        rule.onNodeWithText("Por comprar").assertIsDisplayed()
        rule.onNodeWithContentDescription("Substituir Nutella").performClick()
        rule.onNodeWithText("Substituir").assertIsNotEnabled()
        rule.onNodeWithText("Creme de avelã", substring = true).performClick()
        assertEquals(emptyList<String>(), replaced)
        rule.onNodeWithText("Substituir").performClick()
        assertEquals(listOf("0-0-Creme de avelã"), replaced)
    }

    @Test fun pantryLineDoesNotChangeWhileSyncing() {
        rule.setContent { NutriDespensaTheme { PantryScreen(listOf(nutella.copy(pendingSync = true)), {}, {}, {}, {}) } }
        rule.onNodeWithText("Nutella").assertIsDisplayed()
        rule.onNodeWithText("por sincronizar", substring = true).assertDoesNotExist()
    }

    @Test fun mealsAreAddedAndRemovedWithConfirmation() {
        var diet by mutableStateOf(Diet("d", "Dieta 1", listOf(Meal("Almoço"))))
        rule.setContent {
            NutriDespensaTheme {
                DayEditorScreen(diet, Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0), FoodCatalog(emptyMap(), emptyMap()), emptyList(), true,
                    onBack = {}, onSave = { diet = it }, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {},
                    onRemoveMeal = { diet = diet.removeMeal(it) })
            }
        }
        // A única refeição não se pode remover.
        rule.onNodeWithContentDescription("Remover refeição Almoço").assertDoesNotExist()
        rule.onNodeWithText("+ Adicionar refeição").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("almoço")
        rule.onNodeWithText("Já tens esta refeição").assertIsDisplayed()
        rule.onNodeWithText("Guardar").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("Ceia")
        rule.onNodeWithText("Guardar").performClick()
        assertEquals(listOf("Almoço", "Ceia"), diet.meals.map { it.name })
        rule.onNodeWithContentDescription("Remover refeição Ceia").performClick()
        assertEquals(2, diet.meals.size)
        rule.onNodeWithText("Remover").performClick()
        assertEquals(listOf("Almoço"), diet.meals.map { it.name })
    }

    @Test fun applyingASuggestionAsksForTheMeal() {
        val targets = Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0)
        val catalog = FoodCatalog(mapOf("n" to nutella), emptyMap())
        val diet = Diet.empty("d", "Dieta 1")
        val suggestion = SuggestionEngine(catalog, targets).suggest(diet).first()
        val applied = mutableListOf<Suggestion>()
        rule.setContent {
            NutriDespensaTheme {
                SuggestionsScreen(SuggestionSession(diet, diet), listOf(suggestion), targets, catalog,
                    onBack = {}, onApply = { applied += it }, onIgnore = {}, onCompare = {}, onOpenDay = {})
            }
        }
        rule.onNodeWithText("Aplicar").performClick()
        assertEquals(0, applied.size)
        rule.onNodeWithText("Jantar").performClick()
        rule.onAllNodesWithText("Adicionar").onLast().performClick()
        assertEquals("Nutella", applied.single().result.meals[3].items.single().name)
        assertEquals(1, applied.single().result.allItems.size)
    }

    @Test fun draggingTheHandleChangesTheMealOrder() {
        val food = List(5) { DietItem(ItemOrigin.PANTRY, "n", "Nutella", 10.0 + it) }
        var diet by mutableStateOf(Diet("d", "Dieta 1", listOf(Meal("Almoço", food), Meal("Jantar"), Meal("Ceia"))))
        var saves = 0
        rule.setContent {
            NutriDespensaTheme {
                DayEditorScreen(diet, Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0), FoodCatalog(mapOf("n" to nutella), emptyMap()),
                    emptyList(), true, onBack = {}, onSave = { diet = it; saves++ }, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {})
            }
        }
        fun names() = diet.meals.map { it.name }
        // Uma linha tem 56 dp: descer 2 linhas leva o almoço, com os alimentos, para o fim.
        rule.onNodeWithContentDescription("Mudar a ordem de Almoço").performTouchInput {
            down(center); repeat(14) { moveBy(Offset(0f, 8.dp.toPx() + 1f)) }
        }
        assertEquals(0, saves)
        rule.onNodeWithContentDescription("Mudar a ordem de Almoço").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("Jantar", "Ceia", "Almoço"), names())
        assertEquals(5, diet.meals.last().items.size)
        assertEquals(1, saves)
        // Largar no mesmo sítio não grava nada.
        rule.onNodeWithContentDescription("Mudar a ordem de Jantar").performTouchInput {
            down(center); repeat(4) { moveBy(Offset(0f, 8.dp.toPx())) }; repeat(4) { moveBy(Offset(0f, -8.dp.toPx())) }; up()
        }
        rule.waitForIdle()
        assertEquals(1, saves)
    }

    @Test fun secondDragStartsFromTheCurrentDiet() {
        var diet by mutableStateOf(Diet("d", "Dieta 1", listOf(Meal("Almoço"), Meal("Jantar"), Meal("Ceia"))))
        rule.setContent {
            NutriDespensaTheme {
                DayEditorScreen(diet, Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0), FoodCatalog(mapOf("n" to nutella), emptyMap()),
                    emptyList(), true, onBack = {}, onSave = { diet = it }, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {})
            }
        }
        fun drag(name: String, rows: Int) {
            val handle = rule.onNodeWithContentDescription("Mudar a ordem de $name")
            handle.performTouchInput { down(center); repeat(7) { moveBy(Offset(0f, rows * 9.dp.toPx())) } }
            rule.waitForIdle()
            handle.performTouchInput { up() }
            rule.waitForIdle()
        }
        drag("Almoço", 1)
        assertEquals(listOf("Jantar", "Almoço", "Ceia"), diet.meals.map { it.name })
        // Um alimento posto entre as duas trocas não se pode perder.
        rule.runOnIdle {
            diet = diet.copy(meals = diet.meals.map { if (it.name == "Ceia") it.copy(items = listOf(DietItem(ItemOrigin.PANTRY, "n", "Nutella", 10.0))) else it })
        }
        drag("Almoço", -1)
        assertEquals(listOf("Almoço", "Jantar", "Ceia"), diet.meals.map { it.name })
        assertEquals(1, diet.meals.last().items.size)
    }

    @Test fun analysisSaysExceedsWithoutTheAmount() {
        val food = nutella.copy(id = "x", per100 = Nutrients(2250.0, 81.0, 0.0, 285.0, 0.0, 60.0, 130.0, 10.0))
        rule.setContent {
            NutriDespensaTheme {
                AnalysisScreen(Diet("d", "Dieta 1", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.PANTRY, "x", "X", 100.0))))),
                    Targets(2100.0, 87.0, 283.0, 71.0, 25.0, 5.0), FoodCatalog(mapOf("x" to food), emptyMap()), 1, {}, {}, {})
            }
        }
        rule.onNodeWithText("+150").assertIsDisplayed()                        // energia, como antes
        rule.onNodeWithText("Carboidratos", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Excede").assertIsDisplayed()                      // gordura +10
        assertEquals(2, rule.onAllNodesWithText("Excede muito").fetchSemanticsNodes().size)  // proteína +43 e sal +5
        assertEquals(2, rule.onAllNodesWithText("OK").fetchSemanticsNodes().size)            // carboidratos +2 e fibra
    }
}
