package com.hypernova.launcher.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CalculatorTest {

    private fun display(input: String): String? = Calculator.evaluate(input)?.display

    @Test
    fun arithmeticWithPrecedence() {
        assertEquals("= 42", display("5*8+2"))
        assertEquals("= 26", display("2+8*3"))
        assertEquals("= 30", display("(2+8)*3"))
        assertEquals("= 7", display("15 % 8"))
        assertEquals("= 2.5", display("5/2"))
    }

    @Test
    fun powerIsRightAssociative() {
        // 2^(3^2) = 512, not (2^3)^2 = 64.
        assertEquals("= 512", display("2^3^2"))
    }

    @Test
    fun unaryMinus() {
        assertEquals("= -6", display("-2*3"))
        assertEquals("= 1", display("-2+3"))
        assertEquals("= 10", display("5--5"))
        assertEquals("= -4", display("(-2)*2"))
    }

    @Test
    fun unicodeOperatorsAndThousandsSeparators() {
        assertEquals("= 42", display("84 ÷ 2"))
        assertEquals("= 42", display("21 × 2"))
        assertEquals("= 2000", display("1,000*2"))
    }

    @Test
    fun aCommaIsADecimalPointUnlessItGroupsThousands() {
        assertEquals("= 2.5", display("1,5+1"))
        assertEquals("= 6.28", display("3,14*2"))
        assertEquals("1.5 km = 1500 m", display("1,5 km to m"))
        // India's grouping: pairs after the first thousand.
        assertEquals("= 25000", display("1,00,000/4"))
        assertEquals("= 24691356", display("12,345,678*2"))
        // Both marks: the later one is the decimal point.
        assertEquals("= 1235", display("1,234.5+0.5"))
        assertEquals("= 1235", display("1.234,5+0,5"))
    }

    @Test
    fun aCommaThatReadsNeitherWayIsNoResult() {
        assertNull(display("1,2,3+1"))
        assertNull(display("5,+1"))
        assertNull(display("1,5,+1"))
    }

    @Test
    fun bareNumbersAndJunkAreNotResults() {
        assertNull(display("5"))
        assertNull(display("chrome"))
        assertNull(display("5*"))
        assertNull(display("(5+2"))
        assertNull(display("5..2+1"))
        assertNull(display(""))
    }

    @Test
    fun divisionByZeroIsRejected() {
        assertNull(display("5/0"))
    }

    @Test
    fun lengthConversion() {
        assertEquals("12 km = 7.456454 mi", display("12 km to mi"))
        assertEquals("1 m = 100 cm", display("m to cm"))
    }

    @Test
    fun temperatureConversion() {
        assertEquals("100 °F = 37.777778 °C", display("100 f to c"))
        assertEquals("0 °C = 32 °F", display("0 c in f"))
    }

    @Test
    fun dataAndMassConversion() {
        assertEquals("2 GB = 2048 MB", display("2 gb to mb"))
        assertEquals("1 kg = 2.204623 lb", display("1 kg to lb"))
    }

    @Test
    fun crossCategoryConversionIsRejected() {
        assertNull(display("5 kg to km"))
        assertNull(display("5 xyz to m"))
    }

    // B64: small results keep their significant digits instead of "0".
    @Test
    fun smallResultsKeepTheirDigits() {
        assertEquals("= 0.0000004", Calculator.evaluate("4/10000000")?.display)
        assertEquals("= 0.000123457", Calculator.evaluate("0.000123456789*1")?.display)
    }

    // B67: unary minus binds looser than a power and works before brackets.
    @Test
    fun unaryMinusAsAnOperator() {
        assertEquals("= -4", Calculator.evaluate("-2^2")?.display)
        assertEquals("= 0.25", Calculator.evaluate("2^-2")?.display)
        assertEquals("= -5", Calculator.evaluate("-(3+2)")?.display)
        assertEquals("= -8", Calculator.evaluate("2*-(3+1)")?.display)
        assertNull(Calculator.evaluate("-5"))
    }

    // #75: '%' straight before a number is the remainder; anywhere else it
    // is a percent sign.
    @Test
    fun percentRule() {
        assertEquals("= 12", display("15% of 80"))
        assertEquals("= 12", display("15 % of 80"))
        assertEquals("= 30", display("200*15%"))
        assertEquals("= 92", display("80+15%"))
        assertEquals("= 68", display("80-15%"))
        assertEquals("= 400", display("60/15%"))
        assertEquals("= 0.5", display("50%"))
        assertEquals("= 30", display("200*(10+5)%"))
        assertEquals("= 105", display("100+10% of 50"))
        assertEquals("= -12", display("-15% of 80"))
        assertEquals("= -12", display("15% of -80"))
        assertEquals("= 7.5", display("1,5% of 500"))
    }

    @Test
    fun percentBeforeANumberIsStillTheRemainder() {
        assertEquals("= 7", display("15 % 8"))
        assertEquals("= 7", display("15%8"))
        assertEquals("= 1", display("10 % 3"))
        assertEquals("= 2", display("1+5%4"))
        assertEquals("= 0.5", display("2.5%.5+0.5"))
    }

    // A negative or bracketed right side is still an operand, as before #75.
    @Test
    fun percentBeforeANegativeOrABracketIsStillTheRemainder() {
        assertEquals("= 7", display("15 % -8"))
        assertEquals("= 7", display("15%-8"))
        assertEquals("= 2", display("17 % (5)"))
        assertEquals("= 2", display("17%(2+3)"))
        assertEquals("= 2", display("17 % -(5)"))
        // A minus with a space after it is taken away from the percent.
        assertEquals("= -7.85", display("15% - 8"))
        assertEquals("= 72", display("80+15% - 20"))
    }

    @Test
    fun percentJunkIsNoResult() {
        assertNull(display("%"))
        assertNull(display("% of 80"))
        assertNull(display("15 of 80"))
        assertNull(display("15% off 80"))
        assertNull(display("15% of"))
    }

    @Test
    fun volumeConversion() {
        assertEquals("2 l = 2000 ml", display("2 l to ml"))
        assertEquals("1 gal = 3.785412 l", display("1 gallon in liters"))
        assertEquals("1 cup = 236.588237 ml", display("1 cup to ml"))
        assertEquals("1 tbsp = 3 tsp", display("1 tbsp to tsp"))
        assertEquals("1 m³ = 1000 l", display("1 m3 to l"))
        assertEquals("1 imp gal = 4.54609 l", display("1 imp gal to l"))
        assertEquals("1 fl oz = 29.57353 ml", display("1 fl oz to ml"))
    }

    @Test
    fun areaConversion() {
        assertEquals("1 ha = 10000 m²", display("1 ha to m2"))
        assertEquals("1 acre = 43560 ft²", display("1 acre to sq ft"))
        assertEquals("1 km² = 100 ha", display("1 km² in hectares"))
        assertEquals("10 m² = 107.639104 ft²", display("10 square meters to square feet"))
        assertEquals("1 mi² = 640 acre", display("1 sq mi to acres"))
    }

    @Test
    fun speedConversion() {
        assertEquals("100 km/h = 62.137119 mph", display("100 km/h to mph"))
        assertEquals("10 m/s = 36 km/h", display("10 m/s to kph"))
        assertEquals("1 kn = 1.852 km/h", display("1 knot to km/h"))
    }

    @Test
    fun aUnitBeforeInStillReadsAsInches() {
        assertEquals("1 in = 2.54 cm", display("1 in in cm"))
        assertEquals("1 m = 100 cm", display("1 m in cm"))
        assertNull(display("1 l to m2"))
        assertNull(display("1 sq zz to m2"))
    }

    // A long press types the plain answer back in, and it reads again.
    @Test
    fun theValueIsThePlainAnswer() {
        assertEquals("92", Calculator.evaluate("80+15%")?.value)
        assertEquals("1500", Calculator.evaluate("1,5 km to m")?.value)
        assertEquals("-4", Calculator.evaluate("-2^2")?.value)
        assertEquals("= 184", display(Calculator.evaluate("80+15%")!!.value + "*2"))
        // Very large and very small answers come back in exponent form.
        val big = Calculator.evaluate("10^20")!!.value
        assertEquals("= ${Calculator.evaluate("10^20*2")!!.value}", display("$big*2"))
        val tiny = Calculator.evaluate("1/10^12")!!.value
        assertEquals("= 2", display("$tiny*2*10^12"))
    }
}
