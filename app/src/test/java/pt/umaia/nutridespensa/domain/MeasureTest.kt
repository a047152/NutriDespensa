package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MeasureTest {
    @Test fun picksNaturalMeasure() {
        assertEquals(Measure.KG, Measure.forAmount(1500.0, "g"))
        assertEquals(Measure.G, Measure.forAmount(500.0, "g"))
        assertEquals(Measure.L, Measure.forAmount(1000.0, "ml"))
        assertEquals(Measure.ML, Measure.forAmount(330.0, "ml"))
        assertEquals(Measure.G, Measure.forAmount(null, "g"))
    }
}
