package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

class AnalyzerAndSuggestionTest {
    private val targets = Targets(kcal = 2100.0, protein = 110.0, carbs = 250.0, fat = 70.0, fiber = 25.0, salt = 5.0)

    private val generic = listOf(
        GenericFood("fiambre", "Fiambre", "Charcutaria", Nutrients(110.0, 4.0, 1.4, 1.5, 1.0, 0.0, 17.0, 2.2)),
        GenericFood("peru", "Peito de peru, fatiado", "Charcutaria", Nutrients(100.0, 1.5, 0.5, 1.0, 1.0, 0.0, 20.0, 1.4)),
        GenericFood("arroz", "Arroz branco, cozido", "Cereais", Nutrients(130.0, 0.3, 0.1, 28.6, 0.1, 0.4, 2.5, 0.0)),
    ).associateBy { it.id }

    private val atum = Product("atum", "Atum ao natural", per100 = Nutrients(110.0, 1.0, 0.3, 0.0, 0.0, 0.0, 25.0, 1.0),
        source = Source.LABEL, stock = Stock.HAVE)

    private val catalog = FoodCatalog(mapOf(atum.id to atum), generic)

    private fun diet(vararg items: DietItem) = Diet("d1", "Dia de treino", listOf(Meal("Almoço", items.toList()), Meal("Lanche")))

    @Test fun toleranceOf10PercentCountsAsOk() {
        val t = pt.umaia.nutridespensa.data.Totals(mapOf(Nutrient.KCAL to 1900.0, Nutrient.PROTEIN to 99.0, Nutrient.FAT to 60.0))
        val checks = Analyzer.analyze(t, targets).associateBy { it.nutrient }
        assertEquals(Status.OK, checks[Nutrient.KCAL]!!.status)       // −9,5 %
        assertEquals(Status.OK, checks[Nutrient.PROTEIN]!!.status)    // −10 % exatos ainda é OK
        assertEquals(Status.MISSING, checks[Nutrient.FAT]!!.status)   // −14 %
    }

    @Test fun saltIsAMaximum() {
        val t = pt.umaia.nutridespensa.data.Totals(mapOf(Nutrient.SALT to 7.0))
        val salt = Analyzer.analyze(t, targets).first { it.nutrient == Nutrient.SALT }
        assertEquals(Status.EXCESS, salt.status)
        assertEquals(-2.0, salt.gap, 0.001)
    }

    @Test fun suggestsPantryFoodForProteinDeficit() {
        val d = diet(DietItem(ItemOrigin.INSA, "arroz", "Arroz branco, cozido", 300.0))
        val s = SuggestionEngine(catalog, targets).suggest(d)
        val add = s.firstOrNull { it.type == SuggestionType.ADD }
        assertNotNull(add)
        assertTrue(add!!.title.startsWith("Atum ao natural"))
        assertEquals("Da despensa", add.originLabel)
        // aplicar acrescenta o atum ao lanche
        assertTrue(add.result.meals.first { it.name == "Lanche" }.items.any { it.refId == "atum" })
    }

    @Test fun suggestsSameCategorySubstituteForSaltExcess() {
        val d = diet(DietItem(ItemOrigin.INSA, "fiambre", "Fiambre", 400.0)) // 8,8 g sal
        val s = SuggestionEngine(catalog, targets).suggest(d)
        val replace = s.firstOrNull { it.type == SuggestionType.REPLACE }
        assertNotNull(replace)
        assertEquals("Fiambre → Peito de peru, fatiado", replace!!.title)
    }

    @Test fun suggestedPortionsAreRealistic() {
        val nutella = Nutrients(539.0, 30.9, 10.6, 57.5, 56.3, 0.0, 6.3, 0.107)
        assertEquals(30.0, SuggestionEngine.maxPortion(nutella), 0.0)
        assertEquals(10.0, SuggestionEngine.maxPortion(Nutrients(899.0, 99.9, 14.0, 0.0, 0.0, 0.0, 0.0, 0.0)), 0.0)  // azeite
        assertEquals(80.0, SuggestionEngine.maxPortion(Nutrients(359.0, 1.8, 0.4, 71.0, 3.0, 2.9, 13.0, 0.0)), 0.0)  // massa crua
        assertEquals(250.0, SuggestionEngine.maxPortion(Nutrients(55.0, 0.2, 0.0, 12.0, 11.0, 2.0, 0.3, 0.0)), 0.0)  // maçã
        assertEquals(100.0, SuggestionEngine.maxPortion(Nutrients(15.0, 0.2, 0.0, 1.5, 1.2, 1.5, 1.3, 0.0)), 0.0)  // alface
        assertEquals(30.0, SuggestionEngine.defaultPortion(nutella), 0.0)
        assertEquals(100.0, SuggestionEngine.defaultPortion(Nutrients(55.0, 0.2, 0.0, 12.0, 11.0, 2.0, 0.3, 0.0)), 0.0)  // maçã

        val p = Product("nutella", "Nutella", per100 = nutella, source = Source.OFF, stock = Stock.HAVE)
        val engine = SuggestionEngine(FoodCatalog(mapOf(p.id to p), generic), targets)
        val rice = DietItem(ItemOrigin.INSA, "arroz", "Arroz branco, cozido", 100.0)
        val s = engine.suggest(diet(rice))
        val grams = s.flatMap { it.result.allItems }.filter { it.refId == "nutella" }.map { it.grams }
        assertTrue(grams.isNotEmpty() && grams.all { it <= 30.0 })
        // Não propõe o mesmo alimento duas vezes, nem quando a dieta já tem uma porção dele.
        assertEquals(s.mapNotNull { it.foodId }.distinct(), s.mapNotNull { it.foodId })
        val full = engine.suggest(diet(rice, DietItem(ItemOrigin.PANTRY, "nutella", "Nutella", 30.0)))
        assertTrue(full.none { it.foodId == "nutella" })
    }

    @Test fun ignoredSuggestionsAreNotRepeated() {
        val d = diet(DietItem(ItemOrigin.INSA, "arroz", "Arroz branco, cozido", 300.0))
        val engine = SuggestionEngine(catalog, targets)
        val first = engine.suggest(d)
        val again = engine.suggest(d, ignored = first.map { it.key }.toSet())
        assertTrue(again.none { a -> first.any { it.key == a.key } })
    }
}
