package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Activity
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.Goal
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Meal
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Profile
import pt.umaia.nutridespensa.data.Sex
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.data.Totals
import pt.umaia.nutridespensa.ui.ProductDraft
import pt.umaia.nutridespensa.ui.SuggestionSession
import pt.umaia.nutridespensa.ui.changedFrom
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.ui.openIssues
import pt.umaia.nutridespensa.ui.screens.copyDietName
import pt.umaia.nutridespensa.ui.screens.shoppingLines
import pt.umaia.nutridespensa.ui.withUnits

class SuggestionTextTest {
    private fun suggestion(effect: String, reason: String? = null) =
        Suggestion(SuggestionType.REPLACE, "A → B", "Da despensa", effect, "", Diet.empty("d", "D"), reason = reason)

    @Test fun highlightsTheNutrientBeingFixed() {
        assertEquals("−264 kcal" to listOf("−5,4 g proteína", "−60 g carboidratos"), suggestion("−264 kcal, −5,4 g proteína, −60 g carboidratos").effectParts())
        assertEquals("+20 g proteína" to listOf("+90 kcal"), suggestion("+20 g proteína, +90 kcal").effectParts())
        // Trocar um alimento que acabou não corrige nenhum nutriente: destaca a energia.
        assertEquals("+12 kcal" to listOf("−1,5 g proteína"), suggestion("−1,5 g proteína, +12 kcal", "Não tens A").effectParts())
        assertEquals("nutrientes iguais" to emptyList<String>(), suggestion("nutrientes iguais", "Não tens A").effectParts())
    }

    @Test fun leavingTheFormOnlyAsksWhenSomethingChanged() {
        val start = ProductDraft(name = "Atum", values = Nutrients(kcal = 100.0))
        assertFalse(start.changedFrom(start))
        assertFalse(start.copy(brand = "").changedFrom(start))
        assertFalse(start.copy(confirmed = setOf(Nutrient.KCAL)).changedFrom(start))
        assertTrue(start.copy(name = "Atum em azeite").changedFrom(start))
        assertTrue(start.copy(values = Nutrients(kcal = 101.0)).changedFrom(start))
        assertTrue(start.withUnits(2, 0).changedFrom(start))
    }

    @Test fun valuesTypedByHandAreCheckedToo() {
        val empty = ProductDraft()
        assertTrue(empty.openIssues().isEmpty())                                       // campos vazios não são avisos
        val odd = empty.copy(values = Nutrients(fat = 1.0, saturates = 11.0))
        assertEquals(setOf(Nutrient.SATURATES), odd.openIssues().keys)
        assertEquals("Maior do que a gordura", NutrientValidator.reason(Nutrient.SATURATES, odd.values))
        assertTrue(odd.copy(confirmed = setOf(Nutrient.SATURATES)).openIssues().isEmpty())
        // Num rótulo, o que não foi lido continua por preencher.
        val read = Nutrients(kcal = 97.0)
        assertTrue(Nutrient.FAT in ProductDraft(values = read, issues = NutrientValidator.issues(read)).openIssues())
    }

    @Test fun searchIgnoresAccentsAndCase() {
        assertTrue(Search.matches("pao", "Pão de forma"))
        assertTrue(Search.matches(" PÃO ", "pao integral"))
        assertTrue(Search.matches("", "Atum"))
        assertTrue(Search.matches("marca", "Leite", "Marca Branca"))
        assertFalse(Search.matches("atum", "Leite", null))
    }

    @Test fun comparisonSaysIfItGotCloserToTheGoal() {
        val t = Targets(kcal = 2100.0, protein = 110.0, carbs = 250.0, fat = 70.0, fiber = 25.0, salt = 5.0)
        fun check(n: Nutrient, v: Double) = Analyzer.analyze(Totals(mapOf(n to v)), t).first { it.nutrient == n }
        fun improved(n: Nutrient, from: Double, to: Double) = Analyzer.improved(check(n, from), check(n, to))
        assertEquals(true, improved(Nutrient.FIBER, 14.0, 22.0))
        assertEquals(true, improved(Nutrient.FIBER, 14.0, 26.0))
        assertEquals(false, improved(Nutrient.CARBS, 188.0, 163.0))
        assertEquals(false, improved(Nutrient.PROTEIN, 124.0, 129.0))
        assertEquals(null, improved(Nutrient.FAT, 69.0, 70.0))
        assertEquals(null, improved(Nutrient.CARBS, 188.0, 188.2))
    }

    @Test fun searchPutsTheLikelyFoodsFirst() {
        val names = listOf("Pão de arroz", "Barroz", "Arroz integral", "Arroz branco")
        assertEquals(listOf("Arroz branco", "Arroz integral", "Pão de arroz", "Barroz"), Search.ranked(names, "arroz") { it })
        assertEquals(names, Search.ranked(names, " ") { it })
    }

    @Test fun listsAreSortedWithoutAccentsAndWithNaturalNumbers() {
        assertEquals(listOf("Água", "arroz", "Dieta 2", "Dieta 10", "Óleo"), listOf("Óleo", "Dieta 10", "arroz", "Dieta 2", "Água").sortedBy(Search::sortKey))
    }

    @Test fun numberAndUnitStayTogether() {
        assertEquals("+30\u00A0g · 95\u00A0kcal\u00A0/100\u00A0g", "+30 g · 95 kcal /100 g".nb())
        assertEquals("2 gomas", "2 gomas".nb())
        assertEquals("cerca de 50\u00A0% cacau", "cerca de 50 % cacau".nb())
    }

    @Test fun missingAmountMatchesTheNumbersOnTheScreen() {
        val t = Targets(kcal = 3050.0, protein = 125.0, carbs = 410.0, fat = 102.0, fiber = 25.0, salt = 5.0)
        val checks = Analyzer.analyze(Totals(mapOf(Nutrient.KCAL to 402.5, Nutrient.PROTEIN to 6.1)), t).associateBy { it.nutrient }
        assertEquals(2647.0, checks.getValue(Nutrient.KCAL).shownGap, 0.0)       // 3050 − 403
        assertEquals(118.9, checks.getValue(Nutrient.PROTEIN).shownGap, 1e-6)
    }

    @Test fun suggestionsStartAgainWhenTheDietChanged() {
        val diet = Diet.empty("d", "Dieta 1")
        val working = SuggestionSession(diet, diet).copy(changes = listOf("x"))
        assertTrue(working === SuggestionSession.of(working, diet))
        val edited = diet.renameMeal(0, "Brunch")
        assertEquals(SuggestionSession(edited, edited), SuggestionSession.of(working, edited))   // senão gravava-se a versão antiga por cima
        assertEquals("e", SuggestionSession.of(working, diet.copy(id = "e")).original.id)
    }

    @Test fun mealsAreRenamedOnlyToFreeNames() {
        val diet = Diet.empty("d", "Dieta 1")
        assertEquals("Brunch", diet.renameMeal(0, " Brunch ").meals[0].name)
        assertEquals(diet, diet.renameMeal(0, diet.meals[1].name))
        assertEquals(null, diet.mealNameError(diet.meals[0].name, 0))
    }

    @Test fun copiedDietsGetAFreeName() {
        val a = Diet.empty("a", "Dieta 1")
        assertEquals("Dieta 1 (cópia)", copyDietName(listOf(a), a.name))
        assertEquals("Dieta 1 (cópia 2)", copyDietName(listOf(a, Diet.empty("b", "Dieta 1 (cópia)")), a.name))
    }

    @Test fun typedGoalsAreToldApartFromCalculatedOnes() {
        val p = Profile(25, Sex.FEMALE, 165.0, 60.0, Activity.LIGHT)
        val t = GoalCalculator.targets(p, Goal.MAINTAIN)
        assertTrue(GoalCalculator.isCalculated(p, Goal.MAINTAIN, t))
        assertFalse(GoalCalculator.isCalculated(p, Goal.MAINTAIN, t.copy(protein = t.protein + 5)))
    }

    @Test fun quantityToBuyCanBeSet() {
        val p = Product("x", "X", per100 = Nutrients(), source = Source.MANUAL, stock = Stock.TO_BUY)
        assertEquals(6, StockRules.withUnitsToBuy(p, 6).unitsToBuy)
        val home = StockRules.withUnitsToBuy(p.copy(stock = Stock.HAVE, quantity = 2, extraToBuy = 1), 4)
        assertEquals(2 to 4, home.quantity to home.unitsToBuy)
    }

    @Test fun foodsWithoutValuesAreListed() {
        val diet = Diet("d", "Dieta 1", listOf(Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "x", "Antigo", 40.0)))))
        assertEquals(listOf("Antigo"), FoodCatalog(emptyMap(), emptyMap()).withoutValues(diet))
    }

    @Test fun preparationIsSplitFromTheName() {
        assertEquals("Batata" to "cozida", Search.splitPreparation("Batata, cozida"))
        assertEquals("Massa (esparguete, cozida)", Search.displayName("Massa (esparguete), cozida"))
        assertEquals("Arroz integral" to "cru", Search.splitPreparation("Arroz integral cru"))
        assertEquals("Feijão encarnado, seco, demolhado" to "cozido", Search.splitPreparation("Feijão encarnado, seco, demolhado, cozido"))
        assertEquals("Pão de forma" to null, Search.splitPreparation("Pão de forma"))
        assertEquals("Assado" to null, Search.splitPreparation("Assado"))
    }

    @Test fun rawAndCookedOfTheSameFoodAreTogetherOnTheList() {
        val foods = listOf("Cenoura, crua", "Brócolos, cozidos", "Couve").map { GenericFood(it, it, "Hortícolas", Nutrients(kcal = 25.0)) }
        val diet = Diet("d", "Dia", listOf(Meal("Almoço", foods.map { DietItem(ItemOrigin.INSA, it.id, it.name, 80.0) })))
        val raw = Product("x", "Brócolos", per100 = Nutrients(), source = Source.MANUAL, stock = Stock.TO_BUY)
        val lines = shoppingLines(listOf(diet), mapOf(raw.id to raw), foods.associateBy { it.id })
        assertEquals(listOf("Brócolos", "Brócolos, cozidos", "Cenoura, crua", "Couve"), lines.map { it.product.name })
        assertEquals(listOf(null, "Brócolos", null, null), lines.map { it.sameAs })
        assertEquals(listOf(true, false, false, false), lines.map { it.counted })
        // Um nome escrito pela pessoa não se divide.
        assertEquals("Feijão cozido" to null, shoppingLines(emptyList(), mapOf("f" to raw.copy(id = "f", name = "Feijão cozido"))).single().nameParts)
    }

    @Test fun shortcutsFollowTheUsualPortion() {
        assertEquals(listOf(5, 10, 15, 20), SuggestionEngine.shortcuts(Nutrients(kcal = 822.0)))
        assertEquals(listOf(10, 20, 30, 50), SuggestionEngine.shortcuts(Nutrients(kcal = 600.0)))
        assertEquals(listOf(50, 100, 150, 200), SuggestionEngine.shortcuts(Nutrients(kcal = 60.0)))
        assertEquals(listOf(50, 100, 150, 200), SuggestionEngine.shortcuts(null))
    }

    @Test fun differencesUnderOneGramAreHiddenExceptTheOneToFix() {
        val small = Totals() + Nutrients(kcal = 32.0, protein = 0.4, carbs = 3.0, salt = 0.6).forGrams(100.0)
        assertEquals("+3 g carboidratos, +32 kcal", SuggestionEngine.differenceText(small))
        assertEquals("+0,6 g sal, +32 kcal", SuggestionEngine.effectText(small, Nutrient.SALT))
        assertEquals("valores quase iguais", SuggestionEngine.differenceText(Totals()))
    }

    @Test fun sameFoodInAMealIsSummed() {
        val egg = DietItem(ItemOrigin.INSA, "ovo", "Ovo", 50.0)
        val diet = Diet("d", "Dia", listOf(Meal("Almoço", listOf(egg)), Meal("Jantar")))
        assertEquals(listOf(egg.copy(grams = 110.0)), diet.addItem(0, egg.copy(grams = 60.0)).meals[0].items)
        assertEquals(listOf(egg), diet.addItem(1, egg).meals[1].items)
        // O mesmo id noutra origem é outro alimento.
        assertEquals(2, diet.addItem(0, egg.copy(origin = ItemOrigin.PANTRY)).meals[0].items.size)
        // Uma sugestão de adicionar também soma, na refeição escolhida.
        val proposed = diet.copy(meals = listOf(diet.meals[0], Meal("Jantar", listOf(egg.copy(grams = 30.0)))))
        val added = Suggestion(SuggestionType.ADD, "Ovo", "Tabela INSA", "", "", proposed, mealIdx = 1).inMeal(0).result
        assertEquals(listOf(egg.copy(grams = 80.0)), added.meals[0].items)
        assertEquals(emptyList<DietItem>(), added.meals[1].items)
    }

    @Test fun missingFoodsHaveTheNameOfTheShoppingList() {
        val potato = GenericFood("b", "Batata, cozida", "Tubérculos", Nutrients(kcal = 80.0))
        val diet = Diet("d", "Dia", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.INSA, "b", potato.name, 100.0)))))
        assertEquals(listOf("Batata (cozida)"), FoodCatalog(emptyMap(), mapOf("b" to potato)).missingNames(diet))
        assertEquals("Pão de forma", Search.displayName("Pão de forma"))
    }
}
