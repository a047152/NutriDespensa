package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.screens.copyDietName
import pt.umaia.nutridespensa.ui.screens.dietNameError

class NamesAndWeightTest {
    private val potato = Product("insa-p", "Batata, cozida", per100 = Nutrients(kcal = 80.0), source = Source.INSA, stock = Stock.TO_BUY)

    @Test fun insaNamesReadTheSameEverywhere() {
        val typed = potato.copy(id = "t", name = "Feijão cozido", source = Source.MANUAL)
        val c = FoodCatalog(mapOf("insa-p" to potato, "t" to typed), emptyMap())
        assertEquals("Batata (cozida)", c.listName(DietItem(ItemOrigin.INSA, "p", "Batata, cozida", 1.0)))
        assertEquals("Batata (cozida)", c.listName(DietItem(ItemOrigin.PANTRY, "insa-p", "Batata, cozida", 1.0)))
        assertEquals("Feijão cozido", c.listName(DietItem(ItemOrigin.PANTRY, "t", "Feijão cozido", 1.0)))
    }

    @Test fun weightReplacesUnitsAndBack() {
        val p = StockRules.withWeightToBuy(potato.copy(quantity = 3), 1500.0)
        assertEquals(1500.0 to 1, p.packageAmount to p.unitsToBuy)
        assertEquals(1500.0, StockRules.bought(p).packageAmount)
        val back = StockRules.withUnitsToBuy(StockRules.withoutWeight(p), 2)
        assertEquals(null to 2, back.packageAmount to back.unitsToBuy)
        // Um produto com embalagem própria, ou que já há em casa, não perde o peso dela.
        assertFalse(StockRules.canWeigh(p.copy(source = Source.LABEL)))
        assertEquals(1500.0, StockRules.withoutWeight(p.copy(stock = Stock.HAVE)).packageAmount)
    }

    @Test fun productNamesStopAtSixtyLetters() {
        val full = "a".repeat(60)
        assertEquals(full, Search.limitName("a".repeat(59), full + "bb".drop(2)))
        assertEquals(full, Search.limitName(full, full + "b"))
        assertEquals(full, Search.limitName(full, "b$full"))                  // a meio não corta o fim
        assertEquals("a".repeat(79), Search.limitName("a".repeat(80), "a".repeat(79)))
        val long = "Iogurte grego natural ".repeat(4)
        assertTrue(Search.shortName(long).length <= 60 && long.startsWith(Search.shortName(long) + " "))
    }

    @Test fun dietNamesAreUniqueAndShort() {
        val diets = listOf(Diet.empty("a", "Dieta 1"), Diet.empty("b", "Verão"))
        assertEquals("Já tens esta dieta", dietNameError(diets, " dieta 1 "))
        assertEquals(null, dietNameError(diets, "Dieta 1", current = "Dieta 1"))
        assertEquals("Já tens esta dieta", dietNameError(diets, "Verão", current = "Dieta 1"))
        assertEquals("Usa até 30 letras", dietNameError(diets, "a".repeat(31)))
        assertEquals(30, copyDietName(diets, "a".repeat(30)).length)
    }

    @Test fun restoredFoodFindsItsMealAfterAMove() {
        val item = DietItem(ItemOrigin.PANTRY, "x", "X", 10.0)
        val moved = Diet.empty("d", "D").moveMeal(0, 3)
        assertEquals(listOf(item), moved.restoreItem("Pequeno-almoço", 0, 0, item).meals[3].items)
    }
}
