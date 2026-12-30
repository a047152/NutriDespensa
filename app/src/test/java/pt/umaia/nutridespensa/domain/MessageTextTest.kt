package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.ui.MessageText
import pt.umaia.nutridespensa.ui.openIssues
import pt.umaia.nutridespensa.ui.toDraft

class MessageTextTest {

    private fun product(name: String) = Product(name, name, per100 = Nutrients(), source = Source.MANUAL, stock = Stock.HAVE)

    @Test fun saysWhereTheProductWasSaved() {
        assertEquals("“Atum” guardado na despensa", MessageText.saved("Atum", Stock.HAVE, editing = false))
        assertEquals("“Atum” guardado na lista de compras", MessageText.saved("Atum", Stock.TO_BUY, editing = false))
        assertEquals("Alterações guardadas em “Atum”", MessageText.saved("Atum", Stock.HAVE, editing = true))
        assertEquals("“Atum” passou para a lista de compras", MessageText.ranOut("Atum"))
    }

    @Test fun countsDeletedProductsAndShortensLongNames() {
        assertEquals("“Atum” apagado", MessageText.deleted(listOf(product("Atum"))))
        assertEquals("“Atum” removido da dieta", MessageText.removed("Atum"))
        assertEquals("2 produtos apagados", MessageText.deleted(listOf(product("Atum"), product("Arroz"))))
        assertEquals("“" + "a".repeat(39) + "…” apagado", MessageText.deleted(listOf(product("a".repeat(80)))))
    }

    @Test fun genericFoodBecomesOneProductKnownByTheDiets() {
        val rice = GenericFood("r", "Arroz branco", "Cereais", Nutrients(130.0, 0.3, 0.1, 28.6, 0.1, 0.4, 2.5, 0.0))
        val draft = rice.toDraft(Stock.HAVE)
        assertEquals(emptyMap<Nutrient, FieldIssue>(), draft.openIssues())
        assertEquals(FoodCatalog.insaProductId("r"), draft.newId)
        val listed = FoodCatalog(emptyMap(), mapOf("r" to rice)).toBuy(DietItem(ItemOrigin.INSA, "r", rice.name, 100.0))!!
        assertEquals(draft.newId, listed.id)
        assertEquals(Source.INSA, listed.source)
    }

    @Test fun longFoodListsAreShortened() {
        assertEquals("Atum, Arroz", MessageText.foodNames(listOf("Atum", "Arroz")))
        assertEquals("a, b, c e mais 2", MessageText.foodNames(listOf("a", "b", "c", "d", "e")))
        assertEquals("Arroz, cozido · Atum", MessageText.foodNames(listOf("Arroz, cozido", "Atum")))
    }

    @Test fun targetsHaveToMatchTheEnergy() {
        assertEquals(2601.0, GoalCalculator.energyMismatch(2000.0, 150.0, 300.0, 89.0)!!, 0.0)
        assertEquals(null, GoalCalculator.energyMismatch(2000.0, 100.0, 250.0, 67.0))
    }

    @Test fun shoppingDoneSeparatesProductsFromManualItems() {
        assertEquals("1 produto passou para a despensa", MessageText.shoppingDone(1, 0))
        assertEquals("2 produtos passaram para a despensa. 1 item à mão saiu da lista", MessageText.shoppingDone(2, 1))
        assertEquals("3 itens à mão saíram da lista", MessageText.shoppingDone(0, 3))
    }
}
