package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
