package pt.umaia.nutridespensa.domain

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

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
