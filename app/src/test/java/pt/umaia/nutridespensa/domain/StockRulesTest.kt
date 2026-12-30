package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Meal
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.screens.shoppingLines

class StockRulesTest {

    private fun product(stock: Stock, quantity: Int, extra: Int = 0) = Product("p", "Atum", barcode = "036000291452",
        per100 = Nutrients(), source = Source.OFF, stock = stock, quantity = quantity, extraToBuy = extra)

    @Test fun addsOneWhenAlreadyInTheSameState() {
        assertEquals(product(Stock.HAVE, 3), StockRules.addAgain(product(Stock.HAVE, 2), Stock.HAVE).product)
        assertEquals(product(Stock.TO_BUY, 2), StockRules.addAgain(product(Stock.TO_BUY, 1), Stock.TO_BUY).product)
    }

    @Test fun ownedProductCanAlsoBeToBuy() {
        val once = StockRules.addAgain(product(Stock.HAVE, 2), Stock.TO_BUY).product
        assertEquals(Stock.HAVE, once.stock)
        assertEquals(2, once.quantity)
        assertEquals(1, once.unitsToBuy)
        assertEquals(2, StockRules.addAgain(once, Stock.TO_BUY).product.unitsToBuy)
    }

    @Test fun buyingAddsToWhatIsAtHome() {
        assertEquals(product(Stock.HAVE, 5), StockRules.bought(product(Stock.HAVE, 2, extra = 3)))
        assertEquals(product(Stock.HAVE, 2), StockRules.bought(product(Stock.TO_BUY, 2)))
        assertEquals(product(Stock.HAVE, 2), StockRules.addAgain(product(Stock.TO_BUY, 2), Stock.HAVE).product)
    }

    @Test fun runningOutAddsTheUnitsAtHomeToTheList() {
        assertEquals(product(Stock.TO_BUY, 4), StockRules.ranOut(product(Stock.HAVE, 1, extra = 3)))
        assertEquals(product(Stock.TO_BUY, 2), StockRules.ranOut(product(Stock.HAVE, 2)))
    }

    @Test fun finishShoppingMovesOnlyCheckedProducts() {
        val marked = product(Stock.TO_BUY, 2).copy(id = "a", inCart = true)
        val unmarked = product(Stock.TO_BUY, 1).copy(id = "b")
        val more = product(Stock.HAVE, 1, extra = 1).copy(id = "c", inCart = true)
        assertEquals(
            listOf(product(Stock.HAVE, 2).copy(id = "a"), product(Stock.HAVE, 2).copy(id = "c")),
            StockRules.finishShopping(listOf(marked, unmarked, more)),
        )
    }

    @Test fun matchesBarcodeWithLeadingZero() {
        assertTrue(StockRules.sameBarcode("036000291452", "0036000291452"))
        assertFalse(StockRules.sameBarcode("036000291452", "4006381333931"))
        assertFalse(StockRules.sameBarcode(null, null))
    }

    @Test fun shoppingListIncludesOwnedProductsToBuyMore() {
        val more = product(Stock.HAVE, 2, extra = 1).copy(id = "more")
        val only = product(Stock.HAVE, 2).copy(id = "only")
        val missing = product(Stock.TO_BUY, 1).copy(id = "missing")
        val diet = Diet("d", "Dia", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.PANTRY, "missing", "Atum", 80.0)))))
        val lines = shoppingLines(listOf(diet), listOf(more, only, missing).associateBy { it.id }).associateBy { it.product.id }
        assertEquals(setOf("more", "missing"), lines.keys)
        assertEquals(80.0, lines.getValue("missing").grams, 0.0)
        assertEquals(0.0, lines.getValue("more").grams, 0.0)
    }

    @Test fun insaFoodsNotAtHomeGoToTheShoppingList() {
        val rice = GenericFood("r", "Arroz", "Cereais", Nutrients(kcal = 130.0))
        val generic = mapOf("r" to rice)
        fun diet(name: String) = Diet(name, name, listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.INSA, "r", "Arroz", 80.0)))))
        val diets = listOf(diet("A"), diet("B"))
        val line = shoppingLines(diets, emptyMap(), generic).single()
        assertEquals(160.0, line.grams, 0.0)
        assertEquals(listOf("A", "B"), line.insaDiets)
        assertEquals(listOf("Arroz"), FoodCatalog(emptyMap(), generic).missingNames(diets[0]))
        // Comprado: sai da lista e deixa de precisar de substituto.
        val bought = mapOf(line.product.id to StockRules.bought(line.product))
        assertTrue(shoppingLines(diets, bought, generic).isEmpty())
        assertTrue(FoodCatalog(bought, generic).missingNames(diets[0]).isEmpty())
        assertTrue(FoodCatalog(emptyMap(), generic).isMissing(diets[0].allItems[0]))
        assertFalse(FoodCatalog(bought, generic).isMissing(diets[0].allItems[0]))
        // Marcado: há uma linha só. Um produto com o mesmo nome em casa também conta.
        assertEquals(1, shoppingLines(diets, mapOf(line.product.id to line.product.copy(inCart = true)), generic).size)
        assertTrue(shoppingLines(diets, mapOf("x" to product(Stock.HAVE, 1).copy(id = "x", name = "arroz")), generic).isEmpty())
        // Sem a dieta, deixa de ser preciso.
        assertTrue(shoppingLines(emptyList(), emptyMap(), generic).isEmpty())
    }
}
