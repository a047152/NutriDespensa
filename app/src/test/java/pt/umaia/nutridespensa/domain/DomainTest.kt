package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

class GoalCalculatorTest {
    private val ana = Profile(age = 25, sex = Sex.FEMALE, heightCm = 165.0, weightKg = 60.0, activity = Activity.MODERATE)

    @Test fun bmr_mifflinStJeor_female() {
        // 10·60 + 6,25·165 − 5·25 − 161 = 1345,25
        assertEquals(1345.25, GoalCalculator.bmr(ana), 0.01)
    }

    @Test fun bmr_mifflinStJeor_male() {
        val joao = ana.copy(sex = Sex.MALE)
        assertEquals(1511.25, GoalCalculator.bmr(joao), 0.01)
    }

    @Test fun targets_maintain_isTdeeRounded() {
        val t = GoalCalculator.targets(ana, Goal.MAINTAIN)
        // 1345,25 × 1,55 = 2085,1 → 2090 (arredondado a 10)
        assertEquals(2090.0, t.kcal, 0.0)
        assertEquals(84.0, t.protein, 0.0) // 60 kg × 1,4
        assertEquals(70.0, t.fat, 0.0)     // 30 % de 2090 / 9
        // hidratos = resto da energia
        assertEquals(((2090 - 84 * 4 - 70 * 9) / 4.0), t.carbs, 1.0)
    }

    @Test fun targets_lose_isLowerThanGain() {
        val lose = GoalCalculator.targets(ana, Goal.LOSE)
        val gain = GoalCalculator.targets(ana, Goal.GAIN)
        assertTrue(lose.kcal < gain.kcal)
        assertEquals(1770.0, lose.kcal, 10.0) // −15 %
    }

    @Test fun profile_rejectsMinors() {
        assertNotNull(ProfileValidator.validate(17, 160.0, 55.0))
        assertNull(ProfileValidator.validate(18, 160.0, 55.0))
        assertNotNull(ProfileValidator.validate(30, 300.0, 55.0))
    }
}

class LabelParserTest {

    @Test fun parsesTypicalPortugueseLabel_textOnly() {
        val text = """
            Declaração nutricional  por 100 g
            Energia 1569 kJ / 375 kcal
            Lípidos 7,0 g
            dos quais saturados 1,3 g
            Hidratos de carbono 59 g
            dos quais açúcares 1,0 g
            Fibra 10 g
            Proteínas 13 g
            Sal 0,02 g
        """.trimIndent()
        val r = LabelParser.parseText(text)
        assertEquals(375.0, r.values.kcal!!, 0.0)
        assertEquals(7.0, r.values.fat!!, 0.0)
        assertEquals(1.3, r.values.saturates!!, 0.0)
        assertEquals(59.0, r.values.carbs!!, 0.0)
        assertEquals(1.0, r.values.sugars!!, 0.0)
        assertEquals(10.0, r.values.fiber!!, 0.0)
        assertEquals(13.0, r.values.protein!!, 0.0)
        assertEquals(0.02, r.values.salt!!, 0.0)
        assertFalse(r.perPortionOnly)
    }

    @Test fun usesFirstColumnWhenValuesAreInSeparateBlocks() {
        // Nomes à esquerda; colunas "por 100 g" (x=400) e "por porção" (x=600) na mesma altura.
        val lines = listOf(
            LabelParser.Line("Lípidos", 10, 100, 120, 120),
            LabelParser.Line("3,5 g", 400, 101, 460, 121),
            LabelParser.Line("1,1 g", 600, 100, 660, 120),
            LabelParser.Line("Proteínas", 10, 140, 140, 160),
            LabelParser.Line("9,0 g", 400, 141, 460, 161),
            LabelParser.Line("2,9 g", 600, 140, 660, 160),
        )
        val r = LabelParser.parse(lines)
        assertEquals(3.5, r.values.fat!!, 0.0)
        assertEquals(9.0, r.values.protein!!, 0.0)
    }

    @Test fun missingLinesStayNull() {
        val r = LabelParser.parseText("Energia 97 kcal\nProteínas 9 g")
        assertNull(r.values.fat)
        assertNull(r.values.salt)
    }

    @Test fun detectsPerPortionOnly() {
        val r = LabelParser.parseText("Por porção (30 g)\nEnergia 120 kcal")
        assertTrue(r.perPortionOnly)
    }

    @Test fun ignoresPercentDailyValue() {
        val r = LabelParser.parseText("Sal 12% 1,5 g")
        assertEquals(1.5, r.values.salt!!, 0.0)
    }
}

class NutrientValidatorTest {
    private val good = Nutrients(kcal = 97.0, fat = 5.0, saturates = 3.3, carbs = 4.0, sugars = 4.0, fiber = 0.0, protein = 9.0, salt = 0.1)

    @Test fun validLabelHasNoIssues() {
        assertTrue(NutrientValidator.issues(good).isEmpty())
    }

    @Test fun missingFieldsAreNotRead() {
        val i = NutrientValidator.issues(good.copy(fat = null, salt = null))
        assertEquals(FieldIssue.NOT_READ, i[Nutrient.FAT])
        assertEquals(FieldIssue.NOT_READ, i[Nutrient.SALT])
    }

    @Test fun proteinOver100IsSuspicious() {
        // ex.: OCR leu "90" em vez de "9,0"... e depois 190
        val i = NutrientValidator.issues(good.copy(protein = 190.0))
        assertEquals(FieldIssue.SUSPICIOUS, i[Nutrient.PROTEIN])
    }

    @Test fun saturatesAboveFatIsSuspicious() {
        val i = NutrientValidator.issues(good.copy(saturates = 33.0))
        assertEquals(FieldIssue.SUSPICIOUS, i[Nutrient.SATURATES])
    }

    @Test fun energyInconsistentWithMacrosIsSuspicious() {
        // 9·5 + 4·4 + 4·9 = 97 kcal; 970 kcal é um erro de leitura (vírgula perdida).
        val i = NutrientValidator.issues(good.copy(kcal = 970.0))
        assertEquals(FieldIssue.SUSPICIOUS, i[Nutrient.KCAL])
    }
}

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
        val t = pt.umaia.nutridespensa.data.Totals(mapOf(Nutrient.SALT to 6.2))
        val salt = Analyzer.analyze(t, targets).first { it.nutrient == Nutrient.SALT }
        assertEquals(Status.EXCESS, salt.status)
        assertEquals(-1.2, salt.gap, 0.001)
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
        val d = diet(DietItem(ItemOrigin.INSA, "fiambre", "Fiambre", 300.0)) // 6,6 g sal
        val s = SuggestionEngine(catalog, targets).suggest(d)
        val replace = s.firstOrNull { it.type == SuggestionType.REPLACE }
        assertNotNull(replace)
        assertEquals("Fiambre → Peito de peru, fatiado", replace!!.title)
    }

    @Test fun ignoredSuggestionsAreNotRepeated() {
        val d = diet(DietItem(ItemOrigin.INSA, "arroz", "Arroz branco, cozido", 300.0))
        val engine = SuggestionEngine(catalog, targets)
        val first = engine.suggest(d)
        val again = engine.suggest(d, ignored = first.map { it.key }.toSet())
        assertTrue(again.none { a -> first.any { it.key == a.key } })
    }
}
