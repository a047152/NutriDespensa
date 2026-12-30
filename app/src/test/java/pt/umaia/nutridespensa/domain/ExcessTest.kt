package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.DietItem
import pt.umaia.nutridespensa.data.GenericFood
import pt.umaia.nutridespensa.data.ItemOrigin
import pt.umaia.nutridespensa.data.Meal
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients
import pt.umaia.nutridespensa.data.Product
import pt.umaia.nutridespensa.data.Source
import pt.umaia.nutridespensa.data.Stock
import pt.umaia.nutridespensa.data.Targets
import pt.umaia.nutridespensa.data.Totals

class ExcessTest {
    private val targets = Targets(kcal = 2100.0, protein = 87.0, carbs = 283.0, fat = 71.0, fiber = 25.0, salt = 5.0)

    private fun label(n: Nutrient, v: Double) =
        Analyzer.analyze(pt.umaia.nutridespensa.data.Totals(mapOf(n to v)), targets).first { it.nutrient == n }.label

    @Test fun macrosExceedFrom10AndMuchAbove30Grams() {
        assertEquals("OK", label(Nutrient.CARBS, 292.0))
        assertEquals("Excede", label(Nutrient.CARBS, 293.0))
        assertEquals("Excede", label(Nutrient.CARBS, 313.0))
        assertEquals("Excede muito", label(Nutrient.CARBS, 314.0))
        assertEquals("Excede", label(Nutrient.PROTEIN, 97.0))
        assertEquals("Excede", label(Nutrient.FAT, 81.0))
        // Conta o que se vê no ecrã: 96,6 aparece como 97.
        assertEquals("Excede", label(Nutrient.PROTEIN, 96.6))
    }

    @Test fun saltExceedsAbove1AndMuchFrom5Grams() {
        assertEquals("OK", label(Nutrient.SALT, 6.0))
        assertEquals("Excede", label(Nutrient.SALT, 6.1))
        assertEquals("Excede", label(Nutrient.SALT, 9.9))
        assertEquals("Excede muito", label(Nutrient.SALT, 10.0))
    }

    @Test fun fiberNeverExceedsAndEnergyOnlyAbove100() {
        assertEquals("OK", label(Nutrient.FIBER, 90.0))
        assertEquals("OK", label(Nutrient.KCAL, 2200.0))
        assertEquals("Excede", label(Nutrient.KCAL, 2201.0))
        assertEquals("Excede", label(Nutrient.KCAL, 3000.0))
    }

    private val rice = Product("rice", "Arroz carolino", per100 = Nutrients(350.0, 0.6, 0.2, 78.0, 0.2, 1.0, 7.0, 0.0), source = Source.MANUAL, stock = Stock.HAVE)
    private val milk = Product("milk", "Leite meio-gordo", per100 = Nutrients(47.0, 1.6, 1.0, 4.8, 4.8, 0.0, 3.3, 0.1), source = Source.MANUAL, stock = Stock.HAVE)
    private val sweet = Product("sweet", "Batata-doce", per100 = Nutrients(86.0, 0.1, 0.0, 20.0, 4.2, 3.0, 1.6, 0.1), source = Source.MANUAL, stock = Stock.HAVE)
    private val tuna = Product("tuna", "Atum", per100 = Nutrients(110.0, 1.0, 0.3, 0.0, 0.0, 0.0, 25.0, 1.0), source = Source.MANUAL, stock = Stock.HAVE)
    /** O resto do dia, para a dieta ter um tamanho normal. */
    private val rest = Product("rest", "Resto do dia", per100 = Nutrients(1600.0, 60.0, 0.0, 180.0, 0.0, 0.0, 80.0, 0.0), source = Source.MANUAL, stock = Stock.HAVE)
    private val generic = listOf(
        GenericFood("boiled", "Arroz branco, cozido", "Cereais", Nutrients(130.0, 0.3, 0.1, 28.6, 0.1, 0.4, 2.5, 0.0)),
        GenericFood("lettuce", "Alface", "Legumes", Nutrients(15.0, 0.2, 0.0, 1.5, 1.2, 1.5, 1.3, 0.0)),
        GenericFood("skimmed", "Leite magro", "Laticínios", Nutrients(34.0, 0.2, 0.1, 4.9, 4.9, 0.0, 3.4, 0.1)),
    ).associateBy { it.id }
    private val catalog = FoodCatalog(listOf(rice, milk, sweet, tuna, rest).associateBy { it.id }, generic)
    private val diet = Diet("d", "D", listOf(
        Meal("Almoço", listOf(DietItem(ItemOrigin.PANTRY, "rice", "Arroz carolino", 100.0))),
        Meal("Lanche", listOf(DietItem(ItemOrigin.PANTRY, "milk", "Leite meio-gordo", 250.0))),
        Meal("Jantar", listOf(DietItem(ItemOrigin.PANTRY, "rest", "Resto do dia", 100.0))),
    ))
    /** Metas iguais aos totais, menos na energia: assim o único problema é a energia. */
    private fun engine(over: Double) = catalog.totals(diet).let { t ->
        SuggestionEngine(catalog, Targets(t[Nutrient.KCAL] - over, t[Nutrient.PROTEIN], t[Nutrient.CARBS], t[Nutrient.FAT], 0.0, 5.0))
    }

    @Test fun energyExcessSuggestsLighterFoodsWithTheSameRole() {
        val s = engine(150.0).suggest(diet).filter { it.type == SuggestionType.REPLACE }
        // Nem atum (outro papel), nem alface (leve demais), nem o mesmo arroz cozido.
        assertEquals("Arroz carolino 100 g → Batata-doce 100 g", s.first().title)
        assertTrue(s.first().effect.startsWith("−264 kcal"))
        assertTrue(s.any { it.foodId == "skimmed" })
        assertTrue(s.all { catalog.totals(it.result)[Nutrient.KCAL] < catalog.totals(diet)[Nutrient.KCAL] })
        assertEquals(s.map { it.replacedId }.distinct(), s.map { it.replacedId })
    }

    @Test fun upTo100KcalOverSuggestsNothing() {
        assertTrue(engine(100.0).suggest(diet).isEmpty())
    }

    @Test fun ignoredLighterSwapIsNotRepeated() {
        val e = engine(150.0)
        val first = e.suggest(diet).first()
        assertTrue(e.suggest(diet, ignored = setOf(first.key)).none { it.key == first.key })
    }
}
