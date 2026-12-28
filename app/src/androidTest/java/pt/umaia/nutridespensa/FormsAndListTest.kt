package pt.umaia.nutridespensa

import pt.umaia.nutridespensa.ui.OfflineBanner
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToIndexAction
import pt.umaia.nutridespensa.ui.rememberMessages
import pt.umaia.nutridespensa.ui.MessageHost
import pt.umaia.nutridespensa.ui.Messages
import pt.umaia.nutridespensa.domain.StockRules
import pt.umaia.nutridespensa.domain.SuggestionType
import pt.umaia.nutridespensa.ui.screens.OtherWays
import pt.umaia.nutridespensa.ui.screens.NotFoundBox
import androidx.compose.ui.test.isToggleable
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.isFocused
import pt.umaia.nutridespensa.ui.screens.MOVE_DELAY_MILLIS
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsNotFocused
import pt.umaia.nutridespensa.ui.screens.DietSavedDialog
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.ui.screens.GenericFoodSheet
import pt.umaia.nutridespensa.ui.toDraft
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.ui.screens.SettingsScreen
import pt.umaia.nutridespensa.data.Goal
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.junit4.StateRestorationTester
import pt.umaia.nutridespensa.ui.screens.CompareScreen
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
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

    @Test fun onlyTheUseTodayButtonActivatesADiet() {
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
        rule.onNodeWithContentDescription("Usar Dieta 2 hoje").assertDoesNotExist()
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
                    onCheck = { _, _ -> }, onEdit = {}, onRemove = {}, onFinish = {}, onAddProduct = {},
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
        rule.onNodeWithText("Guardar alterações").performClick()
        assertEquals(0, next)
    }

    @Test fun editingGoalsSavesChanges() {
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, null, null, {}, editing = true) { _, _ -> } } }
        rule.onNodeWithText("2 de 2").assertDoesNotExist()
        rule.onNodeWithText("Guardar alterações").assertIsDisplayed()
    }

    @Test fun missingNameIsOnlyShownAfterTouchingTheField() {
        var draft by mutableStateOf(ProductDraft(source = Source.MANUAL, stock = Stock.HAVE))
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, {}) } }
        rule.onNodeWithText("Falta o nome").assertDoesNotExist()
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Pão")
        rule.onNodeWithText("Pão").performTextClearance()
        rule.onNodeWithText("Falta o nome").assertIsDisplayed()
    }

    @Test fun onlyTheEditFormSaysHowTheProductWasAdded() {
        var draft by mutableStateOf(ProductDraft(source = Source.MANUAL, stock = Stock.HAVE))
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, {}) } }
        // A etiqueta tinha “· por 100 g” em todas as origens; o título “Valores por 100 g” fica.
        for (source in Source.entries) for (id in listOf(null, "x")) {
            draft = draft.copy(source = source, editingId = id)
            rule.waitForIdle()
            rule.onNodeWithText(when {
                id != null -> "Editar produto"
                source == Source.LABEL || source == Source.OFF -> "Confirmar valores"
                else -> "Novo produto"
            }).assertIsDisplayed()
            rule.onNodeWithText("· por 100", substring = true).assertDoesNotExist()
            if (id == null) rule.onNodeWithText(source.addedText).assertDoesNotExist()
            else rule.onNodeWithText(source.addedText).assertIsDisplayed()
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

    @Test fun insaFoodNotAtHomeOffersSubstitutes() {
        var opened = 0
        val rice = GenericFood("r", "Arroz branco", "Cereais", Nutrients(kcal = 130.0))
        val diet = Diet("d", "Dieta 1", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.INSA, "r", rice.name, 150.0)))))
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(emptyMap(), mapOf("r" to rice)), emptyList(), true,
                onBack = {}, onSave = {}, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {}, onSubstitutes = { opened++ })
        } }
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
        rule.waitForIdle()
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
        rule.onNodeWithText("Criar").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("Ceia")
        rule.onNodeWithText("Criar").performClick()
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
                    Targets(2100.0, 87.0, 283.0, 71.0, 25.0, 5.0), FoodCatalog(mapOf("x" to food), emptyMap()), 1, {}, {})
            }
        }
        rule.onNodeWithText("150 kcal a mais".nb()).assertIsDisplayed()
        rule.onNodeWithText("Carboidratos", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Excede").assertIsDisplayed()                      // gordura +10
        assertEquals(2, rule.onAllNodesWithText("Excede muito").fetchSemanticsNodes().size)  // proteína +43 e sal +5
        assertEquals(2, rule.onAllNodesWithText("OK").fetchSemanticsNodes().size)            // carboidratos +2 e fibra
    }

    @Test fun editingUsesOnlyTheTwoQuantities() {
        var draft by mutableStateOf(ProductDraft(editingId = "n", name = "Nutella", values = nutella.per100, stock = Stock.HAVE, quantity = 1))
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, {}) } }
        rule.onNodeWithText("Já tenho").assertDoesNotExist()
        rule.onNodeWithText("Por comprar").assertDoesNotExist()
        rule.onAllNodesWithContentDescription("Menos uma unidade").onFirst().performClick()
        assertEquals(1, draft.quantity)                                   // sem nada por comprar, não desce de 1
        rule.onAllNodesWithContentDescription("Mais uma unidade").onLast().performClick()
        rule.onAllNodesWithContentDescription("Menos uma unidade").onFirst().performClick()
        assertEquals(Stock.TO_BUY to 1, draft.stock to draft.quantity)    // 0 em casa: só na lista
        rule.onAllNodesWithContentDescription("Mais uma unidade").onFirst().performClick()
        assertEquals(Triple(Stock.HAVE, 1, 1), Triple(draft.stock, draft.quantity, draft.extraToBuy))
    }

    @Test fun relatedNutrientsAreSideBySide() {
        rule.setContent { NutriDespensaTheme { ConfirmScreen(ProductDraft(), {}, {}, {}, {}) } }
        fun top(t: String) = rule.onNodeWithText(t).getUnclippedBoundsInRoot().top
        assertEquals(top("Gordura"), top("Saturados"))
        assertEquals(top("Carboidratos"), top("Açúcares"))
    }

    @Test fun shoppingButtonExplainsWhyItIsOff() {
        var p by mutableStateOf(nutella.copy(stock = Stock.TO_BUY))
        rule.setContent { NutriDespensaTheme { ShoppingScreen(emptyList(), listOf(p), emptyList(), { _, c -> p = p.copy(inCart = c) }, {}, {}, {}, {}, { _, _ -> }, {}) } }
        rule.onNodeWithText("Marca o que já compraste.").assertIsDisplayed()
        rule.onNodeWithText("Nutella").performClick()
        rule.onNodeWithText("Marca o que já compraste.").assertDoesNotExist()
        rule.onNodeWithText("Compras feitas (1)").assertIsEnabled()
    }

    @Test fun impossibleValueTypedByHandHasToBeConfirmed() {
        val ok = Nutrients(kcal = 97.0, fat = 5.0, saturates = 3.0, carbs = 4.0, sugars = 4.0, fiber = 0.0, protein = 9.0, salt = 0.1)
        var draft by mutableStateOf(ProductDraft(name = "Iogurte", values = ok, stock = Stock.HAVE))
        var saved = 0
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, { saved++ }) } }
        rule.onNodeWithText("Guardar na despensa").assertIsEnabled()
        rule.onNodeWithText("3").performTextClearance()
        rule.onAllNodes(hasSetTextAction())[5].performTextInput("11")
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithText("Maior do que a gordura").assertExists()
        rule.onNodeWithText("Guardar (falta confirmar 1)").performClick()
        assertEquals(0, saved)
        rule.onNodeWithText("Está certo").performScrollTo().performClick()
        rule.onNodeWithText("Maior do que a gordura").assertDoesNotExist()
        rule.onNodeWithText("Guardar na despensa").assertIsEnabled()
    }

    @Test fun oldProductWithOddValuesCanStillBeSaved() {
        val odd = Nutrients(1.0, 1.0, 11.0, 1.0, 1.0, 1.0, 1.0, 1.0)
        val draft = ProductDraft(editingId = "p", name = "Pao", values = odd, savedValues = odd, stock = Stock.HAVE)
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, {}, {}, {}, {}) } }
        rule.onNodeWithText("Maior do que a gordura").assertExists()
        rule.onNodeWithText("Guardar alterações").assertIsEnabled()
    }

    private val goals = Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0)

    @Test fun stockNumberIsWholeWithVeryLargeText() {
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 2f)) {
                NutriDespensaTheme { PantryScreen(listOf(nutella.copy(quantity = 88)), {}, {}, {}, {}) }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("88", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        assertEquals(false, layouts[0].hasVisualOverflow)
        assertEquals(1, layouts[0].lineCount)
    }

    @Test fun pantrySearchIgnoresAccents() {
        rule.setContent { NutriDespensaTheme { PantryScreen(listOf(nutella, nutella.copy(id = "p", name = "Pão")), {}, {}, {}, {}) } }
        rule.onNode(hasSetTextAction()).performTextInput("pao")
        rule.onNodeWithText("Pão").assertIsDisplayed()
        rule.onNodeWithText("Nutella").assertDoesNotExist()
    }

    @Test fun severalFoodsAreAddedWithoutReopeningTheSheet() {
        var diet by mutableStateOf(Diet.empty("d", "Dieta 1"))
        val bread = nutella.copy(id = "p", name = "Pão")
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(mapOf("n" to nutella, "p" to bread), emptyMap()), emptyList(), true, {}, { diet = it }, { _, _ -> }, {}, {})
        } }
        rule.onAllNodesWithText("+ Adicionar alimento").onFirst().performClick()
        for (name in listOf("Nutella", "Pão")) {
            rule.onAllNodesWithText(name).onLast().performClick()
            rule.onNodeWithText("Adicionar").performClick()
            rule.onNodeWithText("Adicionado: $name", substring = true).assertExists()
        }
        assertEquals(listOf("Nutella", "Pão"), diet.meals[0].items.map { it.name })
        rule.onNodeWithText("Concluir").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Concluir").assertDoesNotExist()
    }

    @Test fun suggestionsCanBeSavedOnceOneIsApplied() {
        var saved = 0
        val diet = Diet.empty("d", "Dieta 1")
        var session by mutableStateOf(SuggestionSession(diet, diet))
        rule.setContent { NutriDespensaTheme { SuggestionsScreen(session, emptyList(), goals, FoodCatalog(emptyMap(), emptyMap()), {}, {}, {}, {}, {}, { saved++ }) } }
        rule.onNodeWithText("Guardar dieta").assertDoesNotExist()
        session = session.copy(changes = listOf("x"))
        rule.onNodeWithText("Guardar dieta").performClick()
        assertEquals(1, saved)
    }

    @Test fun comparisonWithoutChangesHasNothingToSave() {
        val diet = Diet.empty("d", "Dieta 1")
        var session by mutableStateOf(SuggestionSession(diet, diet))
        var saved = 0; var back = 0
        rule.setContent { NutriDespensaTheme { CompareScreen(session, goals, FoodCatalog(emptyMap(), emptyMap()), { back++ }, {}, { saved++ }) } }
        rule.onNodeWithText("Guardar dieta").assertDoesNotExist()
        rule.onNodeWithText("Concluir").performClick()
        session = session.copy(changes = listOf("x"))
        rule.onNodeWithText("Guardar dieta").performClick()
        assertEquals(1 to 1, back to saved)
    }

    @Test fun savedDietWindowGoesToTheShoppingList() {
        var list = 0
        rule.setContent { NutriDespensaTheme { DietSavedDialog(listOf("Nutella"), { list++ }, {}) } }
        rule.onNodeWithText("Ainda não tens em casa: Nutella.").assertIsDisplayed()
        rule.onNodeWithText("Ver lista de compras").performClick()
        assertEquals(1, list)
    }

    @Test fun incompleteProductSaysWhatIsMissingAndGoesThere() {
        var draft by mutableStateOf(ProductDraft(source = Source.MANUAL, stock = Stock.HAVE))
        var saved = 0
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, { saved++ }) } }
        rule.onNodeWithText("Guardar (faltam 8 campos)").performClick()
        assertEquals(0, saved)
        rule.onNodeWithText("Falta o nome").assertIsDisplayed()
        rule.onAllNodes(hasSetTextAction())[0].assertIsFocused()
        assertEquals(7, rule.onAllNodesWithText("Falta o valor").fetchSemanticsNodes().size)
        draft = draft.copy(name = "Pão")
        rule.onNodeWithText("Guardar (faltam 7 campos)").performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[0].assertIsNotFocused()
    }

    @Test fun quantityCanBeTypedInThePantryAndInTheList() {
        val changes = mutableListOf<Int>()
        var list by mutableStateOf(false)
        rule.setContent { NutriDespensaTheme {
            if (!list) PantryScreen(listOf(nutella.copy(quantity = 2)), {}, {}, {}, {}, onQuantity = { _, d -> changes += d })
            else ShoppingScreen(emptyList(), listOf(nutella.copy(stock = Stock.TO_BUY)), emptyList(), { _, _ -> }, {}, {}, {}, {}, { _, _ -> }, {},
                onUnits = { _, n -> changes += n })
        } }
        rule.onNodeWithText("2").performClick()
        rule.onNode(hasSetTextAction() and hasText("2")).performTextReplacement("12")
        rule.onNodeWithText("Guardar").performClick()
        list = true
        rule.onNodeWithText("1 unidade").performClick()
        rule.onNodeWithContentDescription("Mais uma unidade").performClick()
        rule.onNodeWithText("Guardar").performClick()
        assertEquals(listOf(10, 2), changes)
    }

    @Test fun boughtItemsHaveTheirOwnHeading() {
        var p by mutableStateOf(nutella.copy(stock = Stock.TO_BUY))
        rule.setContent { NutriDespensaTheme { ShoppingScreen(emptyList(), listOf(p), emptyList(), { _, c -> p = p.copy(inCart = c) }, {}, {}, {}, {}, { _, _ -> }, {}) } }
        rule.onNodeWithText("Já no carrinho").assertDoesNotExist()
        rule.onNodeWithText("Nutella").performClick()
        rule.onNodeWithText("Já no carrinho").assertDoesNotExist()        // espera um pouco, para a lista não fugir do dedo
        rule.mainClock.advanceTimeBy(MOVE_DELAY_MILLIS + 100)
        rule.onNodeWithText("Já no carrinho").assertIsDisplayed()
    }

    @Test fun mealIsRenamedByTappingItsName() {
        var diet by mutableStateOf(Diet.empty("d", "Dieta 1"))
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(emptyMap(), emptyMap()), emptyList(), true, {}, { diet = it }, { _, _ -> }, {}, {})
        } }
        val old = diet.meals[1].name
        rule.onNodeWithText(old).performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement(diet.meals[0].name)
        rule.onNodeWithText("Guardar").assertIsNotEnabled()               // já existe
        rule.onNode(hasSetTextAction()).performTextReplacement("Ceia")
        rule.onNode(hasSetTextAction()).performImeAction()
        assertEquals("Ceia", diet.meals[1].name)
    }

    @Test fun foodWhoseProductIsGoneCanBeReplaced() {
        val diet = Diet("d", "Dieta 1", listOf(Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "x", "Antigo", 40.0)))))
        var replaced: DietItem? = null
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(mapOf("n" to nutella), emptyMap()), emptyList(), true, {}, {}, { _, _ -> }, {}, {},
                onReplaceItem = { _, _, new -> replaced = new })
        } }
        rule.onNodeWithText("Escolher outro").performClick()
        rule.onNodeWithText("Nutella").performClick()
        rule.onNodeWithText("Trocar").performClick()
        rule.waitForIdle()                                               // o painel desce primeiro
        assertEquals("n" to 40.0, replaced!!.refId to replaced!!.grams)
    }

    @Test fun insaFoodsAreGroupedAndSearchable() {
        val foods = listOf(GenericFood("b", "Banana", "Fruta", Nutrients(95.0)), GenericFood("p", "Pão", "Cereais", Nutrients(250.0)))
        var manual = 0
        rule.setContent { NutriDespensaTheme { GenericFoodSheet(foods, {}, { manual++ }) {} } }
        rule.onNodeWithText("Fruta").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("xyz")
        rule.onNodeWithText("Nada encontrado com “xyz”.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Limpar pesquisa").performClick()
        rule.onNodeWithText("Banana").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("xyz")
        rule.onNodeWithText("Introduzir à mão").performClick()
        rule.waitForIdle()
        assertEquals(1, manual)
    }

    @Test fun typingTheBarcodeIsTheFirstOfTheOtherWays() {
        var typed = 0
        rule.setContent { NutriDespensaTheme { OtherWays({}, {}, onTypeCode = { typed++ }) } }
        val type = rule.onNodeWithText("Escrever o código de barras")
        assertTrue(type.getUnclippedBoundsInRoot().top < rule.onNodeWithText("Tabela INSA").getUnclippedBoundsInRoot().top)
        type.performClick()
        assertEquals(1, typed)
    }

    /** Só a janela: nenhuma conta é apagada nos testes. */
    @Test fun deletingTheAccountNeedsThePassword() {
        val sent = mutableListOf<String?>()
        rule.setContent { NutriDespensaTheme { SettingsScreen("ana@exemplo.pt", null, 0, {}, {}, onDeleteAccount = { sent += it }) } }
        rule.onNodeWithText("Apagar conta").assertDoesNotExist()          // só dentro de “Conta”
        rule.onNodeWithText("Conta").performClick()
        val delete = rule.onNodeWithText("Apagar conta").getUnclippedBoundsInRoot()
        val close = rule.onNodeWithText("Fechar").getUnclippedBoundsInRoot()
        assertEquals(close.top.value, delete.top.value, 1f)
        assertTrue(delete.right < close.left)
        rule.onNodeWithText("Apagar conta").performClick()
        rule.onNodeWithText("Não se pode anular", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Apagar para sempre").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("segredo123")
        rule.onNodeWithText("Apagar para sempre").performClick()
        assertEquals(listOf<String?>("segredo123"), sent)
    }

    @Test fun typedGoalsCanGoBackToTheCalculatedOnes() {
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, Goal.MAINTAIN, Targets(2000.0, 150.0, 300.0, 89.0), {}, editing = true) { _, _ -> } } }
        rule.onNodeWithText("Repor valores calculados").performScrollTo().performClick()
        rule.onNodeWithText("Repor valores calculados").assertDoesNotExist()
    }

    @Test fun tappingAGoalIsReadyToType() {
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, null, null, {}, editing = true) { _, _ -> } } }
        rule.onNodeWithText("Fibra (mín.)").performClick()
        rule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("31")
        rule.onNode(hasSetTextAction()).assertTextContains("31")
    }

    @Test fun firstProfileAsksForSexAndActivity() {
        var saved: Profile? = null
        rule.setContent { NutriDespensaTheme { ProfileScreen(null, null) { saved = it } } }
        val fields = rule.onAllNodes(hasSetTextAction())
        rule.onNodeWithText("Seguinte").performClick()
        fields[0].assertIsFocused()                                       // vai ao primeiro campo em falta
        fields[0].performTextInput("25"); fields[1].performTextInput("165"); fields[2].performTextInput("60")
        rule.onNodeWithText("Sou adulto", substring = true).performClick()
        rule.onNodeWithText("Seguinte").performClick()
        assertEquals(null, saved)
        assertEquals(2, rule.onAllNodesWithText("Escolhe uma opção.").fetchSemanticsNodes().size)
        rule.onNodeWithText("Masculino").performClick()
        rule.onNodeWithText("Escolher").performClick()
        rule.onNodeWithText(Activity.LIGHT.label).performClick()
        rule.onNodeWithText("Seguinte").performClick()
        assertEquals(Profile(25, Sex.MALE, 165.0, 60.0, Activity.LIGHT), saved)
    }

    /** O Android recria o ecrã ao rodar um tablet ou ao mudar a letra: o que se escreveu fica. */
    @Test fun formsKeepWhatWasTypedWhenTheScreenIsRecreated() {
        val restore = StateRestorationTester(rule)
        var goals by mutableStateOf(false)
        restore.setContent { NutriDespensaTheme {
            if (goals) GoalsScreen(profile, null, null, {}, editing = true) { _, _ -> } else ProfileScreen(profile, {}, editing = true) {}
        } }
        rule.onNodeWithText("25").performTextReplacement("45")
        rule.onNodeWithText("Masculino").performClick()
        restore.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("45").assertIsDisplayed()
        goals = true
        rule.onNodeWithText("Fibra (mín.)").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("31")
        restore.emulateSavedInstanceStateRestore()
        rule.onNode(hasSetTextAction()).assertTextContains("31")
    }

    @Test fun changingTheGoalAsksBeforeReplacingTypedTargets() {
        var changed = false
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, null, null, {}, editing = true, onChanged = { changed = it }) { _, _ -> } } }
        rule.onNodeWithText("Refazer as metas?").assertDoesNotExist()
        rule.onNodeWithText("Fibra (mín.)").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("31")
        rule.waitForIdle()
        assertEquals(true, changed)
        rule.onNodeWithText("Manter").performClick()              // o que já estava escolhido: não muda nada
        rule.onNode(hasSetTextAction()).assertTextContains("31")
        rule.onNodeWithText("Perder peso").performClick()
        rule.onNodeWithText("Cancelar").performClick()
        rule.onNode(hasSetTextAction()).assertTextContains("31")
        rule.onNodeWithText("Perder peso").performClick()
        rule.onNodeWithText("Refazer").performClick()
        rule.onNodeWithText("25 g".nb()).assertExists()
        rule.onNodeWithText("Ganhar músculo").performClick()      // nada escrito à mão: não pergunta
        rule.onNodeWithText("Refazer as metas?").assertDoesNotExist()
    }

    @Test fun targetsThatDoNotAddUpAreExplained() {
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, Goal.MAINTAIN, Targets(2000.0, 150.0, 300.0, 89.0), {}, editing = true) { _, _ -> } } }
        rule.onNodeWithText("mais do que a meta de energia", substring = true).assertExists()
        rule.onNodeWithText("Guardar alterações").assertIsEnabled()
    }

    @Test fun signingOutAlwaysAsks() {
        var out = 0
        rule.setContent { NutriDespensaTheme { SettingsScreen("ana@exemplo.pt", null, 0, {}, { out++ }) } }
        rule.onNodeWithText("Terminar sessão").performClick()
        assertEquals(0, out)
        rule.onNodeWithText("Terminar").performClick()
        assertEquals(1, out)
    }

    @Test fun pantryCountsWhatTheSearchFound() {
        rule.setContent { NutriDespensaTheme { PantryScreen(listOf(nutella, nutella.copy(id = "p", name = "Pão")), {}, {}, {}, {}) } }
        rule.onNodeWithText("2 produtos").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("pao")
        rule.onNodeWithText("1 de 2 produtos").assertIsDisplayed()
    }

    @Test fun genericFoodIsFoundAndCanBeSaved() {
        val banana = GenericFood("banana", "Banana", "Fruta", Nutrients(95.0, 0.3, 0.1, 21.8, 19.0, 2.0, 1.2, 0.0))
        var draft by mutableStateOf<ProductDraft?>(null)
        rule.setContent { NutriDespensaTheme {
            draft?.let { ConfirmScreen(it, { f -> draft = f(it) }, {}, {}, {}) }
                ?: GenericFoodSheet(listOf(banana, GenericFood("maca", "Maçã", "Fruta", banana.per100)), {}) { draft = it.toDraft(Stock.HAVE) }
        } }
        rule.onNode(hasSetTextAction()).performTextInput("bana")
        rule.onNodeWithText("Maçã").assertDoesNotExist()
        rule.onNodeWithText("95 kcal /100 g".nb()).performClick()
        rule.onNodeWithText("Guardar na despensa").assertIsEnabled()
        assertEquals(Source.INSA, draft!!.source)
    }

    @Test fun dietOnlyTagsWhatIsToBuy() {
        val rice = GenericFood("r", "Arroz branco", "Cereais", Nutrients(kcal = 130.0))
        val diet = Diet("d", "Dieta 1", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.INSA, "r", rice.name, 150.0)))))
        var products by mutableStateOf(emptyMap<String, Product>())
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, Targets(2100.0, 110.0, 250.0, 70.0), FoodCatalog(products, mapOf("r" to rice)), emptyList(), true,
                onBack = {}, onSave = {}, onRemoveItem = { _, _ -> }, onAnalyze = {}, onNewProductToBuy = {})
        } }
        rule.onNodeWithText("INSA").assertDoesNotExist()
        rule.onNodeWithText("Por comprar").assertIsDisplayed()
        products = mapOf("insa-r" to Product("insa-r", rice.name, per100 = rice.per100, source = Source.INSA, stock = Stock.HAVE))
        rule.waitForIdle()
        rule.onNodeWithText("Por comprar").assertDoesNotExist()
    }

    @Test fun keyboardGoesToTheNextFieldOfTheForm() {
        var draft by mutableStateOf(ProductDraft(source = Source.MANUAL, stock = Stock.HAVE))
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, {}) } }
        val f = rule.onAllNodes(hasSetTextAction())
        f[0].performClick()
        for (i in 0..1) { f[i].performImeAction(); f[i + 1].assertIsFocused() }
        f[2].performImeAction()                                            // do peso salta a lista de medidas
        rule.onNode(hasSetTextAction() and isFocused()).performTextInput("250")
        assertEquals(250.0, draft.values.kcal!!, 0.0)
    }

    @Test fun windowsOpenReadyToTypeOverTheOldNumber() {
        val changes = mutableListOf<Int>()
        rule.setContent { NutriDespensaTheme { PantryScreen(listOf(nutella.copy(quantity = 2)), {}, {}, {}, {}, onQuantity = { _, d -> changes += d }) } }
        rule.onNodeWithText("2").performClick()
        rule.waitForIdle()
        rule.onNode(hasSetTextAction() and isFocused()).performTextInput("15")
        rule.onNodeWithText("Guardar").performClick()
        assertEquals(listOf(13), changes)
    }

    @Test fun formQuantityCanBeTyped() {
        var draft by mutableStateOf(ProductDraft(editingId = "n", name = "Nutella", values = nutella.per100, stock = Stock.HAVE, quantity = 7))
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, {}) } }
        rule.onNodeWithText("7").performScrollTo().performClick()
        rule.onNode(hasSetTextAction() and isFocused()).performTextInput("12")
        rule.onNodeWithText("Guardar").performClick()
        assertEquals(12, draft.quantity)
    }

    @Test fun liquidsAreShownInMillilitresAndWithTheirBrand() {
        val milk = Product("l", "Leite", "Marca A", per100 = Nutrients(46.0, 1.6, 1.0, 4.8, 4.8, 0.0, 3.2, 0.1), source = Source.MANUAL, stock = Stock.HAVE, packageUnit = "ml")
        val other = milk.copy(id = "l2", brand = "Marca B")
        val diet = Diet("d", "Dieta 1", listOf(Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "l", "Leite", 200.0)))))
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(listOf(milk, other).associateBy { it.id }, emptyMap()), emptyList(), true, {}, {}, { _, _ -> }, {}, {})
        } }
        rule.onNodeWithText("200 ml · 92 kcal".nb()).assertIsDisplayed()
        rule.onNodeWithText("+ Adicionar alimento").performClick()
        rule.onNodeWithText("Marca A · 46 kcal".nb(), substring = true).assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("marca b")
        rule.onNodeWithText("Marca A", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Marca B · 46 kcal".nb(), substring = true).performClick()
        rule.onNodeWithText("Quantidade (ml)").assertIsDisplayed()
    }

    @Test fun withoutSubstitutesAnotherFoodCanBeChosen() {
        val diet = Diet("d", "Dieta 1", listOf(Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "n", "Nutella", 30.0)))))
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(mapOf("n" to nutella), emptyMap()), emptyList(), true, {}, {}, { _, _ -> }, {}, {})
        } }
        rule.onNodeWithContentDescription("Substituir Nutella").performClick()
        rule.onNodeWithText("Escolher outro alimento").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Trocar Nutella").assertIsDisplayed()
    }

    @Test fun noticeOpensTheChoiceOfAnotherFood() {
        val diet = Diet("d", "Dieta 1", listOf(Meal("Almoço"), Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "x", "Antigo", 40.0)))))
        var asked = 0
        var open by mutableStateOf(false)
        rule.setContent { NutriDespensaTheme {
            val catalog = FoodCatalog(mapOf("n" to nutella), emptyMap())
            if (!open) AnalysisScreen(diet, goals, catalog, 0, {}, {}, onChooseOther = { asked++; open = true })
            else DayEditorScreen(diet, goals, catalog, emptyList(), true, {}, {}, { _, _ -> }, {}, {}, chooseOther = true)
        } }
        rule.onNodeWithText("Escolher outro").performClick()
        rule.waitForIdle()
        assertEquals(1, asked)
        rule.onNodeWithText("Trocar Antigo").assertIsDisplayed()
    }

    @Test fun ignoredSuggestionsCanBeSeenAgain() {
        val diet = Diet.empty("d", "Dieta 1")
        var session by mutableStateOf(SuggestionSession(diet, diet))
        rule.setContent { NutriDespensaTheme { SuggestionsScreen(session, emptyList(), goals, FoodCatalog(emptyMap(), emptyMap()), {}, {}, {}, {}, {},
            onRestoreIgnored = { session = session.copy(ignored = emptySet()) }) } }
        rule.onNodeWithText("Rever as ignoradas").assertDoesNotExist()
        session = session.copy(ignored = setOf("x"))
        rule.onNodeWithText("Não há mais sugestões.").assertIsDisplayed()
        rule.onNodeWithText("Rever as ignoradas").performClick()
        assertEquals(emptySet<String>(), session.ignored)
    }

    @Test fun missingGoalSaysWhyItCannotBeSaved() {
        var saved = 0
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, null, null, {}, editing = true) { _, _ -> saved++ } } }
        rule.onNodeWithText("Metas diárias (calculadas, podes editar)").assertExists()
        rule.onNodeWithText("Fibra (mín.)").performClick()
        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNodeWithText("Escreve um número maior do que 0.").assertExists()
        // Com outra meta aberta, “Guardar” leva de volta à que está errada, sem gravar nada.
        rule.onNodeWithText("Energia").performScrollTo().performClick()
        rule.onNodeWithText("Guardar alterações").performClick()
        assertEquals(0, saved)
        rule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("31")
        rule.onNodeWithText("Guardar alterações").performClick()
        assertEquals(1, saved)
        rule.onNodeWithText("Metas diárias (podes editar)").assertExists()
    }

    @Test fun firstProfileHasAWayOut() {
        var out = 0
        rule.setContent { NutriDespensaTheme { ProfileScreen(null, null, onSignOut = { out++ }, email = "ana@exemplo.pt") {} } }
        rule.onNodeWithText("Terminar sessão").performClick()
        rule.onNodeWithText("ana@exemplo.pt", substring = true).assertIsDisplayed()
        assertEquals(0, out)
        rule.onNodeWithText("Terminar").performClick()
        assertEquals(1, out)
    }

    @Test fun addButtonsStayInPlaceWhileTheListScrolls() {
        var added = 0
        rule.setContent { NutriDespensaTheme { ShoppingScreen(emptyList(), List(30) { nutella.copy(id = "$it", name = "Produto $it", stock = Stock.TO_BUY) }, emptyList(),
            { _, _ -> }, {}, {}, {}, { added++ }, { _, _ -> }, {}) } }
        val buttons = listOf("+ Adicionar da despensa", "+ Adicionar novo produto", "Compras feitas")
        fun places() = buttons.map { rule.onNodeWithText(it).assertIsDisplayed().getUnclippedBoundsInRoot().top }
        rule.onNodeWithText("+ Adicionar").assertDoesNotExist()
        val before = places()
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        rule.waitForIdle()
        assertEquals(before, places())
        rule.onNodeWithText("+ Adicionar novo produto").performClick()
        assertEquals(1, added)
    }

    private val broccoli = GenericFood("b", "Brócolos, cozidos", "Hortícolas", Nutrients(kcal = 25.0))
    private fun dietWith(grams: Double) = Diet("d", "Dieta 1", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.INSA, "b", broccoli.name, grams)))))

    @Test fun choosingOneUnitOfAnInsaFoodIsShown() {
        var products by mutableStateOf(emptyList<Product>())
        rule.setContent { NutriDespensaTheme { ShoppingScreen(listOf(dietWith(150.0)), products, emptyList(), { _, _ -> }, {}, {}, {}, {}, { _, _ -> }, {},
            generic = mapOf("b" to broccoli)) } }
        rule.onNodeWithText("Escolher quantidade").assertIsDisplayed()
        rule.onNodeWithText("Brócolos (cozidos)").assertIsDisplayed()
        // Marcar e desmarcar grava o produto, mas ninguém escolheu quantos.
        val touched = Product("insa-b", broccoli.name, per100 = broccoli.per100, source = Source.INSA, stock = Stock.TO_BUY)
        products = listOf(touched)
        rule.waitForIdle()
        rule.onNodeWithText("Escolher quantidade").assertIsDisplayed()
        products = listOf(StockRules.withUnitsToBuy(touched, 1))
        rule.waitForIdle()
        rule.onNodeWithText("Escolher quantidade").assertDoesNotExist()
        rule.onNodeWithText("1 unidade".nb()).assertIsDisplayed()
    }

    @Test fun halfGramsAreShownAndKept() {
        var diet by mutableStateOf(dietWith(2.5))
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(emptyMap(), mapOf("b" to broccoli)), emptyList(), true, {}, { diet = it }, { _, _ -> }, {}, {})
        } }
        rule.onNodeWithText("2,5 g", substring = true).assertDoesNotExist()   // o espaço não parte a linha
        rule.onNodeWithText("2,5 g".nb(), substring = true).performClick()
        rule.onNodeWithText("Guardar").performClick()
        assertEquals(2.5, diet.allItems.single().grams, 0.0)
    }

    @Test fun shoppingListSaysHowMuchIsLeft() {
        val p = List(3) { nutella.copy(id = "$it", name = "Produto $it", stock = Stock.TO_BUY, inCart = it == 0) }
        rule.setContent { NutriDespensaTheme { ShoppingScreen(emptyList(), p, listOf(ManualShoppingItem("m", "Pilhas", false)), { _, _ -> }, {}, {}, {}, {}, { _, _ -> }, {}) } }
        rule.onNodeWithText("Faltam 3 de 4").assertIsDisplayed()
        rule.onNodeWithText("Item à mão").assertDoesNotExist()
    }

    @Test fun labelWithValuesPerPortionIsConverted() {
        var draft by mutableStateOf(ProductDraft(source = Source.MANUAL, stock = Stock.HAVE, name = "Barra"))
        var saved = 0
        rule.setContent { NutriDespensaTheme { ConfirmScreen(draft, { draft = it(draft) }, {}, {}, { saved++ }) } }
        rule.onNodeWithText("O rótulo só tem valores por porção").performScrollTo().performClick()
        rule.onAllNodes(hasSetTextAction())[4].performTextInput("200")
        rule.onNodeWithText("Converter para 100 g".nb()).performClick()
        rule.onNodeWithText("Falta o tamanho da porção").assertExists()
        rule.onAllNodes(hasSetTextAction())[3].performTextInput("40")
        rule.onNodeWithText("Falta o tamanho da porção").assertDoesNotExist()
        rule.onNodeWithText("Converter para 100 g".nb()).performClick()
        rule.waitForIdle()
        assertEquals(500.0, draft.values.kcal!!, 0.0)
        assertEquals(0, saved)                                             // converter não guarda
        rule.onNodeWithText("Valores por 100 g".nb()).assertExists()
    }

    @Test fun searchThatFindsNothingAtHomeGoesToTheInsaTable() {
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(Diet.empty("d", "Dieta 1"), goals, FoodCatalog(mapOf("n" to nutella), mapOf("b" to broccoli)), listOf(broccoli), true, {}, {}, { _, _ -> }, {}, {})
        } }
        rule.onAllNodesWithText("+ Adicionar alimento").onFirst().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("broc")
        rule.onNodeWithText("Procurar na tabela INSA").performClick()
        rule.onNodeWithText("Brócolos (cozidos)").assertIsDisplayed()
    }

    @Test fun tappingTheHandleExplainsIt() {
        var hints = 0
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(Diet.empty("d", "Dieta 1"), goals, FoodCatalog(emptyMap(), emptyMap()), emptyList(), true, {}, {}, { _, _ -> }, {}, {}, onDragHint = { hints++ })
        } }
        rule.onAllNodesWithContentDescription("Mudar a ordem de", substring = true).onFirst().performClick()
        assertEquals(1, hints)
    }

    @Test fun suggestionsAreSplitInTwoGroups() {
        val diet = dietWith(100.0)
        val swap = Suggestion(SuggestionType.REPLACE, "Brócolos → Couve", "Da despensa", "+2 kcal", "", diet, reason = "Não tens", missingIn = "Almoço")
        val add = Suggestion(SuggestionType.ADD, "Atum · 80 g", "Da despensa", "+20 g proteína", "", diet)
        rule.setContent { NutriDespensaTheme { SuggestionsScreen(SuggestionSession(diet, diet), listOf(swap, add), goals, FoodCatalog(emptyMap(), mapOf("b" to broccoli)), {}, {}, {}, {}, {}) } }
        val first = rule.onNodeWithText("Não tens em casa").getUnclippedBoundsInRoot().top
        val second = rule.onNodeWithText("Para chegares às metas").getUnclippedBoundsInRoot().top
        assertTrue(first < rule.onNodeWithText("Brócolos → Couve".nb()).getUnclippedBoundsInRoot().top)
        assertTrue(rule.onNodeWithText("Brócolos → Couve".nb()).getUnclippedBoundsInRoot().top < second)
    }

    @Test fun goalPhraseHidesWhenEnergyIsTyped() {
        rule.setContent { NutriDespensaTheme { GoalsScreen(profile, Goal.MAINTAIN, Targets(1500.0, 150.0, 300.0, 89.0), {}, editing = true) { _, _ -> } } }
        rule.onNodeWithText("Comes o mesmo que gastas").assertDoesNotExist()
        rule.onNodeWithText("Repor valores calculados").performScrollTo().performClick()
        rule.onNodeWithText("Comes o mesmo que gastas").assertExists()
    }

    @Test fun savedProductOffersToAddAnother() {
        var next = 0
        lateinit var messages: Messages
        rule.setContent { NutriDespensaTheme { messages = rememberMessages(); MessageHost(messages) } }
        rule.runOnIdle { messages.showWithNext("Guardado") { next++ } }
        rule.onNodeWithText("Adicionar outro").performClick()
        rule.waitForIdle()
        assertEquals(1, next)
        rule.runOnIdle { messages.showWithNext("Guardado") { next++ } }
        rule.waitForIdle()
        rule.runOnIdle { messages.dropNext() }
        rule.waitForIdle()
        rule.onNodeWithText("Adicionar outro").assertDoesNotExist()
        assertEquals(1, next)
    }

    @Test fun codeNotFoundCanBeCorrected() {
        var corrected = 0
        var camera by mutableStateOf(false)
        rule.setContent { NutriDespensaTheme { NotFoundBox("5601234567890", camera) { corrected++ } } }
        rule.onNodeWithText("Corrigir o código").performClick()
        assertEquals(1, corrected)
        rule.onNodeWithText("Introduzir à mão").assertDoesNotExist()      // já está nas “Outras formas”
        camera = true
        rule.waitForIdle()
        rule.onNodeWithText("Introduzir à mão").assertDoesNotExist()
        rule.onNodeWithText("fotografa o rótulo", substring = true).assertIsDisplayed()
    }

    @Test fun savedNoteShowsOnlyAfterAChange() {
        var diet by mutableStateOf(dietWith(100.0))
        rule.mainClock.autoAdvance = false
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(emptyMap(), mapOf("b" to broccoli)), emptyList(), true, {}, { diet = it }, { _, _ -> }, {}, {})
        } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Guardado").assertDoesNotExist()
        diet = dietWith(200.0)
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Guardado").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(3500)
        rule.onNodeWithText("Guardado").assertDoesNotExist()
    }

    @Test fun hugeAmountIsQuestionedAndRemoveIsApart() {
        var diet by mutableStateOf(dietWith(100.0))
        rule.setContent { NutriDespensaTheme {
            DayEditorScreen(diet, goals, FoodCatalog(emptyMap(), mapOf("b" to broccoli)), emptyList(), true, {}, { diet = it }, { _, _ -> }, {}, {})
        } }
        rule.onNodeWithText("100 g".nb(), substring = true).performClick()
        val remove = rule.onNodeWithText("Remover").getUnclippedBoundsInRoot()
        val cancel = rule.onNodeWithText("Cancelar").getUnclippedBoundsInRoot()
        assertTrue(cancel.left - remove.right > 24.dp)
        rule.onNode(hasSetTextAction()).performTextReplacement("20000")
        rule.onNodeWithText("Confirma se está certo", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Guardar").performClick()                     // só avisa
        assertEquals(20000.0, diet.allItems.single().grams, 0.0)
    }

    @Test fun pantrySearchSurvivesAndOffersToAdd() {
        var added = 0
        val restore = StateRestorationTester(rule)
        restore.setContent { NutriDespensaTheme { PantryScreen(listOf(nutella.copy(brand = "Ferrero", packageAmount = 200.0, quantity = 2)), { added++ }, {}, {}, {}) } }
        rule.onNodeWithText("Ferrero · 2 × 200 g".nb(), substring = false).assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("xpto")
        restore.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Nada encontrado com “xpto”.").assertIsDisplayed()
        rule.onNodeWithText("Adicionar produto").performClick()
        assertEquals(1, added)
    }

    @Test fun listCheckboxIsReadWithTheProductName() {
        val checks = mutableListOf<Boolean>()
        rule.setContent { NutriDespensaTheme { ShoppingScreen(emptyList(), listOf(nutella.copy(stock = Stock.TO_BUY)), emptyList(), { _, c -> checks += c }, {}, {}, {}, {}, { _, _ -> }, {}) } }
        rule.onNode(isToggleable() and hasText("Nutella", substring = true)).performClick()
        assertEquals(listOf(true), checks)
    }

    @Test fun dietsShowTheGoal() {
        rule.setContent { NutriDespensaTheme { DaysScreen(listOf(dietWith(100.0)), "d", FoodCatalog(emptyMap(), mapOf("b" to broccoli)), {}, {}, {}, {}, goalKcal = 2100.0) } }
        rule.onNodeWithText("25 de 2", substring = true).assertIsDisplayed()
    }

    @Test fun ranOutProductsAreUndoneTogether() {
        val undone = mutableListOf<String>()
        lateinit var messages: Messages
        rule.setContent { NutriDespensaTheme { messages = rememberMessages(); MessageHost(messages) } }
        rule.runOnIdle { messages.showLeftList("Outro") { undone += "lista" } }
        rule.runOnIdle { messages.showRanOut("Atum") { undone += "Atum" } }
        rule.runOnIdle { messages.showRanOut("Massa") { undone += "Massa" } }
        rule.onNodeWithText("2 produtos passaram para a lista de compras").assertIsDisplayed()
        rule.onNodeWithText("Anular").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Massa", "Atum"), undone)
    }

    @Test fun everythingRemovedFromADietComesBackInOneSave() {
        val start = Diet("d", "Dieta 1", listOf(Meal("Almoço", listOf("A", "B", "C").map { DietItem(ItemOrigin.PANTRY, it, it, 10.0) }), Meal("Ceia")))
        var diet = start
        var saves = 0
        lateinit var messages: Messages
        rule.setContent { NutriDespensaTheme { messages = rememberMessages(); MessageHost(messages) } }
        fun remove(name: String) = rule.runOnIdle {
            val i = diet.meals[0].items.indexOfFirst { it.name == name }
            val item = diet.meals[0].items[i]
            diet = diet.copy(meals = listOf(diet.meals[0].copy(items = diet.meals[0].items - item), diet.meals[1]))
            messages.showRemoved("d", name, { it.restoreItem("Almoço", 0, i, item) }) { diet = it(diet); saves++ }
        }
        remove("A"); remove("C")
        rule.onNodeWithText("2 removidos da dieta").assertIsDisplayed()
        rule.onNodeWithText("Anular").performClick()
        rule.waitForIdle()
        assertEquals(start, diet)
        assertEquals(1, saves)
    }

    @Test fun insaFoodCanBeBoughtByWeight() {
        var weight = 0.0; var units = 0
        var product by mutableStateOf(Product("insa-b", broccoli.name, per100 = broccoli.per100, source = Source.INSA, stock = Stock.TO_BUY))
        rule.setContent { NutriDespensaTheme { ShoppingScreen(listOf(dietWith(150.0)), listOf(product), emptyList(), { _, _ -> }, {}, {}, {}, {}, { _, _ -> }, {},
            generic = mapOf("b" to broccoli), onUnits = { _, n -> units = n }, onWeight = { p, g -> weight = g; product = StockRules.withWeightToBuy(p, g) }) } }
        rule.onNodeWithText("Escolher quantidade").performClick()
        rule.onNodeWithText("kg").performClick()
        rule.onNodeWithText("Guardar").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("1,5")
        rule.onNodeWithText("Guardar").performClick()
        assertEquals(1500.0, weight, 0.0)
        rule.onNodeWithText("1,5 kg".nb()).performClick()                 // abre com o peso que lá estava
        rule.onNode(hasSetTextAction() and hasText("1,5")).assertExists()
        rule.onNodeWithText("Unidades").performClick()
        rule.onNodeWithContentDescription("Mais uma unidade").performClick()
        rule.onNodeWithText("Guardar").performClick()
        assertEquals(2, units)
    }

    @Test fun otherProductsAreStillCountedInUnits() {
        rule.setContent { NutriDespensaTheme { ShoppingScreen(emptyList(), listOf(nutella.copy(stock = Stock.TO_BUY)), emptyList(), { _, _ -> }, {}, {}, {}, {}, { _, _ -> }, {}) } }
        rule.onNodeWithText("1 unidade").performClick()
        rule.onNodeWithText("kg").assertDoesNotExist()
    }

    @Test fun pantryButtonKeepsItsTextWhileScrolling() {
        rule.setContent { NutriDespensaTheme { PantryScreen(List(30) { nutella.copy(id = "$it", name = "Produto $it") }, {}, {}, {}, {}) } }
        rule.onNodeWithText("Adicionar", useUnmergedTree = true).assertIsDisplayed()
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        rule.waitForIdle()
        rule.onNodeWithText("Adicionar", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun offlineBannerOnlyPromisesWhatIsTrue() {
        var signedIn by mutableStateOf(false)
        rule.setContent { NutriDespensaTheme { OfflineBanner(2, signedIn) } }
        rule.onNodeWithText("Sem rede. Liga-te à internet para entrar.").assertIsDisplayed()
        signedIn = true
        rule.waitForIdle()
        rule.onNodeWithText("Podes continuar a usar a app.", substring = true).assertIsDisplayed()
    }

    @Test fun dietNameCannotBeRepeated() {
        var created = 0
        rule.setContent { NutriDespensaTheme { DaysScreen(listOf(dietWith(100.0)), "d", FoodCatalog(emptyMap(), mapOf("b" to broccoli)), {}, {}, { created++ }, {}, goalKcal = 2100.0) } }
        rule.onNodeWithText("Nova dieta", useUnmergedTree = true).performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("dieta 1")
        rule.onNodeWithText("Já tens esta dieta").assertIsDisplayed()
        rule.onNodeWithText("Criar").assertIsNotEnabled()
        assertEquals(0, created)
    }
}
