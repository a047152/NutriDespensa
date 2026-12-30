package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.umaia.nutridespensa.data.Activity
import pt.umaia.nutridespensa.data.Diet
import pt.umaia.nutridespensa.data.Goal
import pt.umaia.nutridespensa.data.Profile
import pt.umaia.nutridespensa.data.Sex
import pt.umaia.nutridespensa.ui.screens.nextDietName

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
