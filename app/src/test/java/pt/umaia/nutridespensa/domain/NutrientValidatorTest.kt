package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Nutrient
import pt.umaia.nutridespensa.data.Nutrients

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
