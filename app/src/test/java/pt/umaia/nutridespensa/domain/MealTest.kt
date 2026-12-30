package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets

class MealTest {
    private val diet = Diet.empty("d", "Dieta")
    private val item = DietItem(ItemOrigin.PANTRY, "a", "Atum", 80.0)

    @Test fun mealsCanBeAddedWithAFreeName() {
        assertEquals("Ceia", diet.addMeal(" Ceia ").meals.last().name)
        assertEquals("Já tens esta refeição", diet.mealNameError("almoço"))
        assertEquals(diet, diet.addMeal("almoço"))
        assertEquals(diet, diet.addMeal("  "))
    }

    @Test fun aDietHasBetweenOneAndTenMeals() {
        val full = (1..20).fold(diet) { d, i -> d.addMeal("Extra $i") }
        assertEquals(Diet.MAX_MEALS, full.meals.size)
        val one = (1..20).fold(full) { d, _ -> d.removeMeal(0) }
        assertEquals(1, one.meals.size)
    }

    @Test fun removedMealComesBackToTheSamePlaceWithItsFood() {
        val d = diet.copy(meals = diet.meals.map { if (it.name == "Almoço") it.copy(items = listOf(item)) else it })
        val removed = d.removeMeal(1)
        assertEquals(listOf("Pequeno-almoço", "Lanche", "Jantar"), removed.meals.map { it.name })
        assertEquals(d, removed.restoreMeal(1, d.meals[1]))
    }

    @Test fun suggestedFoodGoesToTheChosenMeal() {
        val tuna = Product("a", "Atum", per100 = Nutrients(110.0, 1.0, 0.3, 0.0, 0.0, 0.0, 25.0, 1.0), source = Source.MANUAL, stock = Stock.HAVE)
        val engine = SuggestionEngine(FoodCatalog(mapOf("a" to tuna), emptyMap()), Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0))
        val s = engine.suggest(diet).first { it.type == SuggestionType.ADD }
        assertEquals("Lanche", s.result.meals[s.mealIdx!!].name)
        val moved = s.inMeal(3)
        assertEquals(listOf(0, 0, 0, 1), moved.result.meals.map { it.items.size })
        assertTrue(moved.changeText.endsWith("· Jantar"))
        // Escolher a proposta não duplica o alimento.
        assertEquals(s.result.meals, s.inMeal(s.mealIdx!!).result.meals)
    }

    @Test fun mealsCanBeMovedUpAndDown() {
        fun names(d: Diet) = d.meals.map { it.name }
        assertEquals(listOf("Almoço", "Lanche", "Jantar", "Pequeno-almoço"), names(diet.moveMeal(0, 3)))
        assertEquals(listOf("Pequeno-almoço", "Jantar", "Almoço", "Lanche"), names(diet.moveMeal(3, 1)))
        assertEquals(diet, diet.moveMeal(2, 2))
        assertEquals(diet, diet.moveMeal(0, 9))
    }
}
