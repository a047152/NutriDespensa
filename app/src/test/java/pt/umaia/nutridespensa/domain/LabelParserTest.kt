package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Nutrients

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
