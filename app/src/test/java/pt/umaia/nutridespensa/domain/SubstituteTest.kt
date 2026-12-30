package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.ui.SuggestionSession

class SubstituteTest {
    private fun p(id: String, kcal: Double, fat: Double, carbs: Double, protein: Double, stock: Stock = Stock.HAVE) =
        Product(id, id, per100 = Nutrients(kcal, fat, 0.0, carbs, 0.0, 0.0, protein, 0.0), source = Source.MANUAL, stock = stock)
    private fun g(id: String, name: String, kcal: Double, fat: Double, carbs: Double, protein: Double) =
        GenericFood(id, name, "x", Nutrients(kcal, fat, 0.0, carbs, 0.0, 0.0, protein, 0.0))

    private val chicken = p("Frango", 106.0, 1.5, 0.0, 23.0, Stock.TO_BUY)
    private val tuna = p("Atum", 110.0, 1.0, 0.0, 25.0)
    private val eggs = p("Ovos", 150.0, 10.5, 0.6, 12.5)
    private val rice = p("Arroz", 350.0, 0.6, 78.0, 7.0)
    private val pasta = p("Massa", 348.0, 2.0, 70.0, 12.0)
    private val oil = p("Azeite", 822.0, 91.3, 0.0, 0.0)
    private val targets = Targets(2100.0, 110.0, 250.0, 70.0, 25.0, 5.0)

    private fun engine(vararg ps: Product, generic: List<GenericFood> = emptyList()) =
        SuggestionEngine(FoodCatalog(ps.associateBy { it.id }, generic.associateBy { it.id }), targets)
    private fun diet(vararg items: Pair<Product, Double>) =
        Diet("d", "Dieta", listOf(Meal("Almoço", items.map { (p, q) -> DietItem(ItemOrigin.PANTRY, p.id, p.name, q) })))
    private fun List<Suggestion>.swaps() = filter { it.reason != null }

    @Test fun missingFoodIsReplacedByTheMostSimilarOneAtHome() {
        val s = engine(chicken, tuna, eggs, rice, oil).suggest(diet(chicken to 150.0, oil to 10.0)).swaps().single()
        assertEquals("Atum", s.foodId)
        assertEquals("Não tens Frango em casa · Almoço", s.reason)
        assertEquals("Almoço", s.missingIn)
        // 150 g de frango têm 34,5 g de proteína, o mesmo que cerca de 140 g de atum.
        assertEquals(140.0, s.result.allItems.first().grams, 0.0)
        assertEquals("Azeite", s.result.allItems.last().name)
    }

    @Test fun eachMissingFoodGetsItsOwnSubstitute() {
        val noRice = rice.copy(stock = Stock.TO_BUY)
        val s = engine(chicken, noRice, tuna, pasta, oil).suggest(diet(chicken to 150.0, noRice to 80.0)).swaps()
        assertEquals(listOf("Atum", "Massa"), s.map { it.foodId })
    }

    @Test fun insaFoodNotAtHomeAlsoGetsASubstitute() {
        val turkey = g("t", "Peru, peito, grelhado", 135.0, 2.5, 0.0, 28.0)
        val hake = g("h", "Pescada, cozida", 100.0, 1.0, 0.0, 22.0)
        val d = Diet("d", "Dieta", listOf(Meal("Almoço", listOf(DietItem(ItemOrigin.INSA, "t", turkey.name, 100.0)))))
        val fromPantry = engine(tuna, generic = listOf(turkey, hake)).suggest(d).swaps().single()
        assertEquals("Atum", fromPantry.foodId)
        assertEquals("Não tens Peru, peito (grelhado) em casa · Almoço", fromPantry.reason)
        // Sem nada parecido em casa, propõe outro da tabela; depois de aplicado, não propõe logo trocá-lo outra vez.
        val e = engine(oil, generic = listOf(turkey, hake))
        val swap = e.suggest(d).swaps().single()
        assertEquals("h", swap.foodId)
        val session = SuggestionSession(d, swap.result, listOf(swap.changeText))
        assertTrue(e.suggest(session.working, chosen = session.chosen).swaps().isEmpty())
        // Já comprado: não há nada a trocar.
        val bought = p("insa-t", 135.0, 2.5, 0.0, 28.0)
        assertTrue(engine(bought, tuna, generic = listOf(turkey, hake)).suggest(d).swaps().isEmpty())
    }

    @Test fun foodAtHomeIsNotReplaced() {
        assertTrue(engine(chicken, tuna, rice).suggest(diet(tuna to 100.0, rice to 80.0)).swaps().isEmpty())
    }

    @Test fun ignoringShowsTheNextOptionAndThenStops() {
        val e = engine(chicken, tuna, p("Peru", 105.0, 2.0, 0.0, 22.0), oil)
        val d = diet(chicken to 150.0)
        val first = e.suggest(d).swaps().single()
        val second = e.suggest(d, setOf(first.key)).swaps().single()
        assertTrue(first.foodId != second.foodId)
        assertTrue(e.suggest(d, setOf(first.key, second.key)).swaps().isEmpty())
    }

    @Test fun genericFoodsAreUsedOnlyWhenNothingAtHomeIsSimilarAndNeverTheSameFood() {
        val same = g("f", "Frango, peito, grelhado", 106.0, 1.5, 0.0, 23.0)
        val turkey = g("t", "Peru, peito, grelhado", 135.0, 2.5, 0.0, 28.0)
        val d = diet(chicken to 150.0)
        assertEquals("t", engine(chicken, oil, rice, generic = listOf(same, turkey)).suggest(d).swaps().single().foodId)
        assertEquals("Atum", engine(chicken, tuna, generic = listOf(same, turkey)).suggest(d).swaps().single().foodId)
        assertTrue(engine(chicken, oil, rice).suggest(d).swaps().isEmpty())
    }

    @Test fun unknownNutrientsAreNotTreatedAsZero() {
        val unknown = tuna.copy(id = "u", name = "Sem dados", per100 = Nutrients(kcal = 110.0))
        assertTrue(engine(chicken, unknown).suggest(diet(chicken to 150.0)).swaps().isEmpty())
    }

    @Test fun anyItemCanBeReplacedEvenWhenItIsAtHome() {
        val turkey = p("Peru", 105.0, 2.0, 0.0, 22.0)
        val e = engine(tuna, turkey, chicken, rice)
        val o = e.options(diet(tuna to 100.0, rice to 80.0), 0, 0, max = 6)
        // “Frango” está por comprar e o arroz já está na refeição: só sobra o peru.
        assertEquals(listOf("Peru"), o.map { it.foodId })
        assertNull(o.single().reason)
        assertNull(o.single().missingIn)
        assertEquals(listOf("Peru", "Arroz"), o.single().result.allItems.map { it.name })
        // Continua a não haver sugestão automática para o que há em casa.
        assertTrue(e.suggest(diet(tuna to 100.0, rice to 80.0)).swaps().isEmpty())
    }

    @Test fun quantityNeverGoesBelowOneUnit() {
        assertEquals(1, StockRules.changeQuantity(tuna.copy(quantity = 2), -1).quantity)
        assertEquals(1, StockRules.changeQuantity(tuna, -1).quantity)
        assertEquals(StockRules.MAX, StockRules.changeQuantity(tuna.copy(quantity = StockRules.MAX), 1).quantity)
        assertEquals(3, StockRules.changeQuantity(tuna.copy(quantity = 1, extraToBuy = 3), 1).extraToBuy)
    }

    @Test fun `comprar mais da despensa nao tira o produto de casa`() {
        val more = StockRules.buyMore(tuna.copy(stock = Stock.HAVE, quantity = 2), 3)
        assertEquals(Stock.HAVE, more.stock)
        assertEquals(2, more.quantity)
        assertEquals(3, more.unitsToBuy)
        // Depois de “Compras feitas” juntam-se às que já havia.
        assertEquals(5, StockRules.finishShopping(listOf(more.copy(inCart = true))).single().quantity)
    }
}
