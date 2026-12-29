package pt.umaia.nutridespensa.domain

import pt.umaia.nutridespensa.ui.screens.dietNameError
import pt.umaia.nutridespensa.ui.screens.copyDietName
import pt.umaia.nutridespensa.ui.SuggestionSession
import pt.umaia.nutridespensa.ui.nb
import pt.umaia.nutridespensa.ui.toDraft
import pt.umaia.nutridespensa.data.Totals
import pt.umaia.nutridespensa.ui.openIssues
import pt.umaia.nutridespensa.ui.withUnits
import pt.umaia.nutridespensa.ui.changedFrom
import pt.umaia.nutridespensa.ui.ProductDraft
import pt.umaia.nutridespensa.ui.screens.nextDietName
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
import pt.umaia.nutridespensa.ui.MessageText
import pt.umaia.nutridespensa.ui.screens.shoppingLines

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

    @Test fun profile_errorsBelongToTheirField() {
        assertNotNull(ProfileValidator.ageError(17))
        assertNull(ProfileValidator.ageError(18))
        assertNotNull(ProfileValidator.heightError(300.0))
        assertNull(ProfileValidator.heightError(160.0))
        assertNotNull(ProfileValidator.weightError(20.0))
        assertNotNull(ProfileValidator.weightError(null))
        assertNull(ProfileValidator.weightError(55.0))
    }

    @Test fun nextDietNameIsNeverInUse() {
        fun d(name: String) = Diet.empty(name, name)
        assertEquals("Dieta 1", nextDietName(emptyList()))
        assertEquals("Dieta 2", nextDietName(listOf(d("Dieta 1"))))
        assertEquals("Dieta 3", nextDietName(listOf(d("Dieta 2"))))       // a 1 foi apagada
        assertEquals("Dieta 3", nextDietName(listOf(d("Treino"), d(" dieta 2 "))))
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

    @Test fun gReadAsNineIsNotADigit() {
        val r = LabelParser.parseText("Lípidos 6,79\nHidratos de carbono 52 9\nProteínas 7,5 g\nFibra 1,9")
        assertEquals(6.7, r.values.fat!!, 0.0)
        assertEquals(52.0, r.values.carbs!!, 0.0)
        assertEquals(1.9, r.values.fiber!!, 0.0) // aqui o 9 é mesmo um algarismo
    }

    @Test fun nineStaysWhenTheTableHasNoUnits() {
        val r = LabelParser.parseText("Lípidos (g) 19\nSal (g) 0,19")
        assertEquals(19.0, r.values.fat!!, 0.0)
        assertEquals(0.19, r.values.salt!!, 0.0)
    }

    @Test fun nineAfterDecimalsIsTheUnit() {
        val r = LabelParser.parseText("Proteínas 7,5 g\nSal 0,19")
        assertEquals(0.1, r.values.salt!!, 0.0)
    }

    @Test fun lostCommasAreRestored() {
        val r = LabelParser.parseText("Lípidos 02g\nHidratos de carbono 451 g")
        assertEquals(0.2, r.values.fat!!, 0.0)
        assertEquals(45.1, r.values.carbs!!, 0.0)
    }

    @Test fun energyShowsWhichCommaWasLost() {
        val r = LabelParser.parseText("Energia 37 kcal\nLípidos 0,2 g\nHidratos de carbono 5,4 g\nAçúcares 54 g\nProteínas 34 g")
        assertEquals(3.4, r.values.protein!!, 0.001)
        assertEquals(5.4, r.values.sugars!!, 0.001)
    }

    @Test fun correctValuesWithoutCommaAreKept() {
        val r = LabelParser.parseText("Energia 630 kcal\nLípidos 52 g\nHidratos de carbono 7,5 g\nFibra 7,5 g\nProteínas 30 g")
        assertEquals(52.0, r.values.fat!!, 0.0)
        assertEquals(30.0, r.values.protein!!, 0.0)
    }

    /** Texto que o ML Kit leu mesmo em 5 fotos de rótulos, com as posições. Um valor que não foi lido fica vazio. */
    @Test fun realPhotos() {
        val photos = javaClass.getResource("/rotulos-mlkit.txt")!!.readText().lines().filter { it.isNotBlank() }.groupBy({ it.substringBefore('|') }) {
            val p = it.substringAfter('|').split('|')
            val (l, t, r, b, a) = p.takeLast(5)
            LabelParser.Line(p.dropLast(5).joinToString("|"), l.toInt(), t.toInt(), r.toInt(), b.toInt(), a.toFloat())
        }
        fun read(n: Int) = LabelParser.parse(photos.getValue("$n")).values
        assertEquals("óleo de coco", Nutrients(900.0, 100.0, 95.0, 0.0, 0.0, null, 0.0, null), read(1))
        assertEquals("manteiga de amendoim", Nutrients(630.0, 52.0, 7.5, 7.4, null, 7.5, 30.0, 0.005), read(2))
        // A coluna por 100 ml está quase toda ilegível: não pode ir buscar os valores por porção.
        assertEquals("bebida", Nutrients(fat = 0.2, protein = 34.0), read(3))
        assertEquals("chocolate", Nutrients(582.0, 39.7, 15.5, 45.1, 40.2, 4.2, 9.0, 0.21), read(4))
        assertEquals("azeite", Nutrients(kcal = 822.0, fat = 91.0, saturates = 15.0, sugars = 0.0), read(5))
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

class PackageSizeTest {

    private fun label(text: String) = LabelParser.parseText(text.trimIndent()).packageSize

    @Test fun parsesUnitsAndMultipacks() {
        assertEquals(PackageSize(500.0, "g"), PackageSize.parse("500 g"))
        assertEquals(PackageSize(1500.0, "ml"), PackageSize.parse("1,5 L"))
        assertEquals(PackageSize(330.0, "ml"), PackageSize.parse("33 cl"))
        assertEquals(PackageSize(500.0, "g"), PackageSize.parse("4 x 125 g"))
        assertEquals(PackageSize(1000.0, "g"), PackageSize.parse("1.000 g"))
        assertEquals(PackageSize(1000.0, "g"), PackageSize.parse("1,000 kg"))
        assertNull(PackageSize.parse("6 ovos"))
    }

    @Test fun readsNetWeightFromLabel() {
        assertEquals(PackageSize(400.0, "g"), label("""
            Declaração nutricional por 100 g
            Lípidos 7,0 g
            Peso líquido: 400 g
        """))
        assertEquals(PackageSize(80.0, "g"), label("Peso líquido\n80 g"))
        assertEquals(PackageSize(1000.0, "g"), label("Arroz agulha\n1 kg ℮"))
    }

    @Test fun readsNetWeightBesideTheKeyword() {
        val lines = listOf(
            LabelParser.Line("Peso líquido", 10, 100, 130, 120),
            LabelParser.Line("7,0 g", 400, 300, 460, 320),
            LabelParser.Line("250 g", 140, 101, 200, 121),
        )
        assertEquals(PackageSize(250.0, "g"), PackageSize.fromLabel(lines))
    }

    @Test fun ignoresNutritionTableAndPortions() {
        assertNull(label("por 100 g\n100 g\nLípidos\n7,0 g\nHidratos\n59 g"))
        assertNull(label("Por porção\n150 g\nLípidos 7,0 g"))
    }
}

class BarcodeValidatorTest {

    @Test fun acceptsValidCodes() {
        assertNull(BarcodeValidator.validate("4006381333931")) // EAN-13
        assertNull(BarcodeValidator.validate("96385074"))      // EAN-8
        assertNull(BarcodeValidator.validate("036000291452"))  // UPC-A
    }

    @Test fun rejectsTyposAndWrongLength() {
        assertNotNull(BarcodeValidator.validate("4006381333932"))
        assertNotNull(BarcodeValidator.validate("400638133"))
        assertNotNull(BarcodeValidator.validate(""))
    }
}

class MeasureTest {
    @Test fun picksNaturalMeasure() {
        assertEquals(Measure.KG, Measure.forAmount(1500.0, "g"))
        assertEquals(Measure.G, Measure.forAmount(500.0, "g"))
        assertEquals(Measure.L, Measure.forAmount(1000.0, "ml"))
        assertEquals(Measure.ML, Measure.forAmount(330.0, "ml"))
        assertEquals(Measure.G, Measure.forAmount(null, "g"))
    }
}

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

class AccountRulesTest {
    @Test fun emailMustLookLikeAnAddress() {
        assertNull(AccountRules.emailError(" ana@exemplo.pt "))
        listOf("", "ana", "ana@", "ana@exemplo", "ana @exemplo.pt", "@exemplo.pt", "a@b@c.pt").forEach { assertNotNull(it, AccountRules.emailError(it)) }
    }

    @Test fun passwordNeedsSixCharactersAndAnEqualConfirmation() {
        assertNotNull(AccountRules.passwordError("12345"))
        assertNull(AccountRules.passwordError("123456"))
        assertEquals("Repete a palavra-passe.", AccountRules.confirmError("abcdef", ""))
        assertEquals("As palavras-passe não são iguais.", AccountRules.confirmError("abcdef", "abcdeF"))
        assertNull(AccountRules.confirmError("abcdef", "abcdef"))
    }
}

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
