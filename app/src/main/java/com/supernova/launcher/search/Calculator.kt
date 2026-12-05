package com.supernova.launcher.search

import kotlin.math.abs
import kotlin.math.pow

// On-device evaluator behind the search microresults: arithmetic expressions
// ("5*8+2", "15% of 80", "80+15%") and unit conversions ("12 km to mi",
// "100 f in c", "2 l to cups", "60 mph to km/h"). Anything that
// doesn't parse returns null so the search surface shows nothing rather than
// a junk row. Pure Kotlin, no Android types, fully unit-testable.
object Calculator {

    // What the card shows, and the plain number in it ("42" of "= 42",
    // "1500" of "1.5 km = 1500 m") that a long press types back into the
    // field to keep calculating with.
    data class Result(val display: String, val value: String)

    fun evaluate(raw: String): Result? {
        val text = normalizeNumbers(raw.trim().lowercase()) ?: return null
        if (text.isEmpty()) return null
        convertUnits(text)?.let { return it }
        return evaluateExpression(text)
    }

    // ------------------------------------------------------------- numbers

    private val numberRun = Regex("""\d[\d.,]*""")

    // Every number rewritten with a plain '.' decimal point and no grouping,
    // or null for one that can't be read. Commas used to be dropped as
    // thousands separators, so "1,5+1" - one and a half, as much of the
    // world writes it - came out as 16.
    private fun normalizeNumbers(text: String): String? {
        if (',' !in text) return text
        var invalid = false
        val normalized = numberRun.replace(text) { match ->
            normalizeRun(match.value) ?: run {
                invalid = true
                match.value
            }
        }
        return if (invalid) null else normalized
    }

    // A comma groups digits in "1,000" and "12,345,678", and in India's
    // "1,00,000" (pairs after the first thousand); with a point as well it
    // groups in "1,234.5". It is the decimal point in "1,5" or "3,14" - one
    // comma not followed by exactly three digits - and in "1.234,5", where
    // it comes after the points.
    private fun normalizeRun(run: String): String? {
        if (',' !in run) return run
        val lastComma = run.lastIndexOf(',')
        val lastPoint = run.lastIndexOf('.')
        if (lastPoint >= 0) {
            return if (lastPoint > lastComma) run.replace(",", "") else run.replace(".", "").replace(',', '.')
        }
        val groups = run.split(',')
        if (groups.size == 2 && groups[1].length != 3) {
            return if (groups[1].isEmpty()) null else "${groups[0]}.${groups[1]}"
        }
        val tail = groups.drop(1)
        if (tail.last().length != 3 || tail.any { it.length !in 2..3 }) return null
        return groups.joinToString("")
    }

    // ---------------------------------------------------------------- units

    private class Unit(val symbol: String, val toBase: Double, val category: Int)

    private const val LENGTH = 0
    private const val MASS = 1
    private const val DATA = 2
    private const val TIME = 3
    private const val TEMP = 4
    private const val VOLUME = 5
    private const val AREA = 6
    private const val SPEED = 7

    private val units: Map<String, Unit> = buildMap {
        fun put(unit: Unit, vararg names: String) = names.forEach { this[it] = unit }
        put(Unit("mm", 0.001, LENGTH), "mm", "millimeter", "millimeters")
        put(Unit("cm", 0.01, LENGTH), "cm", "centimeter", "centimeters")
        put(Unit("m", 1.0, LENGTH), "m", "meter", "meters", "metre", "metres")
        put(Unit("km", 1000.0, LENGTH), "km", "kilometer", "kilometers")
        put(Unit("in", 0.0254, LENGTH), "in", "inch", "inches")
        put(Unit("ft", 0.3048, LENGTH), "ft", "foot", "feet")
        put(Unit("yd", 0.9144, LENGTH), "yd", "yard", "yards")
        put(Unit("mi", 1609.344, LENGTH), "mi", "mile", "miles")
        put(Unit("mg", 1e-6, MASS), "mg")
        put(Unit("g", 0.001, MASS), "g", "gram", "grams")
        put(Unit("kg", 1.0, MASS), "kg", "kilogram", "kilograms")
        put(Unit("oz", 0.0283495231, MASS), "oz", "ounce", "ounces")
        put(Unit("lb", 0.45359237, MASS), "lb", "lbs", "pound", "pounds")
        put(Unit("t", 1000.0, MASS), "t", "ton", "tons", "tonne", "tonnes")
        put(Unit("B", 1.0, DATA), "b", "byte", "bytes")
        put(Unit("KB", 1024.0, DATA), "kb")
        put(Unit("MB", 1024.0 * 1024, DATA), "mb")
        put(Unit("GB", 1024.0 * 1024 * 1024, DATA), "gb")
        put(Unit("TB", 1024.0 * 1024 * 1024 * 1024, DATA), "tb")
        put(Unit("ms", 0.001, TIME), "ms")
        put(Unit("s", 1.0, TIME), "s", "sec", "secs", "second", "seconds")
        put(Unit("min", 60.0, TIME), "min", "mins", "minute", "minutes")
        put(Unit("h", 3600.0, TIME), "h", "hr", "hrs", "hour", "hours")
        put(Unit("d", 86400.0, TIME), "d", "day", "days")
        put(Unit("wk", 604800.0, TIME), "wk", "week", "weeks")
        put(Unit("°C", 1.0, TEMP), "c", "celsius", "°c")
        put(Unit("°F", 1.0, TEMP), "f", "fahrenheit", "°f")
        put(Unit("K", 1.0, TEMP), "k", "kelvin")
        // Volume in litres; cups, pints, quarts, gallons, fluid ounces and
        // spoons are the US measures, the imperial gallon is its own unit.
        put(Unit("ml", 0.001, VOLUME), "ml", "milliliter", "milliliters", "millilitre", "millilitres", "cc", "cm3", "cm³")
        put(Unit("cl", 0.01, VOLUME), "cl", "centiliter", "centiliters", "centilitre", "centilitres")
        put(Unit("dl", 0.1, VOLUME), "dl", "deciliter", "deciliters", "decilitre", "decilitres")
        put(Unit("l", 1.0, VOLUME), "l", "liter", "liters", "litre", "litres")
        put(Unit("m³", 1000.0, VOLUME), "m3", "m³", "cubic meter", "cubic meters", "cubic metre", "cubic metres")
        put(Unit("tsp", 0.00492892159375, VOLUME), "tsp", "teaspoon", "teaspoons")
        put(Unit("tbsp", 0.01478676478125, VOLUME), "tbsp", "tablespoon", "tablespoons")
        put(Unit("fl oz", 0.0295735295625, VOLUME), "floz", "fl oz", "fluid ounce", "fluid ounces")
        put(Unit("cup", 0.2365882365, VOLUME), "cup", "cups")
        put(Unit("pt", 0.473176473, VOLUME), "pt", "pint", "pints")
        put(Unit("qt", 0.946352946, VOLUME), "qt", "quart", "quarts")
        put(Unit("gal", 3.785411784, VOLUME), "gal", "gallon", "gallons")
        put(Unit("imp gal", 4.54609, VOLUME), "imp gal", "uk gal", "imperial gallon", "imperial gallons")
        // Area in square metres.
        put(Unit("mm²", 1e-6, AREA), "mm2", "mm²", "sq mm")
        put(Unit("cm²", 1e-4, AREA), "cm2", "cm²", "sq cm")
        put(Unit("m²", 1.0, AREA), "m2", "m²", "sq m", "sqm", "square meter", "square meters", "square metre", "square metres")
        put(Unit("km²", 1e6, AREA), "km2", "km²", "sq km", "square kilometer", "square kilometers", "square kilometre", "square kilometres")
        put(Unit("in²", 0.00064516, AREA), "in2", "in²", "sq in", "square inch", "square inches")
        put(Unit("ft²", 0.09290304, AREA), "ft2", "ft²", "sq ft", "sqft", "square foot", "square feet")
        put(Unit("yd²", 0.83612736, AREA), "yd2", "yd²", "sq yd", "square yard", "square yards")
        put(Unit("mi²", 2589988.110336, AREA), "mi2", "mi²", "sq mi", "square mile", "square miles")
        put(Unit("ha", 10000.0, AREA), "ha", "hectare", "hectares")
        put(Unit("acre", 4046.8564224, AREA), "acre", "acres")
        // Speed in metres a second.
        put(Unit("m/s", 1.0, SPEED), "m/s", "mps")
        put(Unit("km/h", 1 / 3.6, SPEED), "km/h", "kmh", "kph")
        put(Unit("mph", 0.44704, SPEED), "mph", "mi/h")
        put(Unit("ft/s", 0.3048, SPEED), "ft/s", "fps")
        put(Unit("kn", 1852.0 / 3600, SPEED), "kn", "knot", "knots")
    }

    // "<number?> <unit> to|in|as <unit>". A unit is a word that may carry
    // a power or a slash ("m2", "km²", "km/h"), and may be two words
    // ("sq ft", "fl oz", "imp gal").
    private const val UNIT = """[a-z°][a-z°²³/\d]*(?:\s+[a-z][a-z²³]*)?"""
    private val conversionPattern =
        Regex("""^(-?\d+(?:\.\d+)?)?\s*($UNIT)\s+(?:to|in|as)\s+($UNIT)$""")
    private val spaces = Regex("""\s+""")

    private fun convertUnits(text: String): Result? {
        val match = conversionPattern.matchEntire(text) ?: return null
        val amount = match.groupValues[1].toDoubleOrNull() ?: 1.0
        val from = units[match.groupValues[2].replace(spaces, " ")] ?: return null
        val to = units[match.groupValues[3].replace(spaces, " ")] ?: return null
        if (from.category != to.category) return null
        val converted = if (from.category == TEMP) {
            convertTemperature(amount, from.symbol, to.symbol)
        } else {
            amount * from.toBase / to.toBase
        }
        if (!converted.isFinite()) return null
        val value = formatNumber(converted)
        return Result("${formatNumber(amount)} ${from.symbol} = $value ${to.symbol}", value)
    }

    private fun convertTemperature(value: Double, from: String, to: String): Double {
        val kelvin = when (from) {
            "°C" -> value + 273.15
            "°F" -> (value - 32) * 5 / 9 + 273.15
            else -> value
        }
        return when (to) {
            "°C" -> kelvin - 273.15
            "°F" -> (kelvin - 273.15) * 9 / 5 + 32
            else -> kelvin
        }
    }

    // ----------------------------------------------------------- expression

    private sealed class Token {
        class Num(val value: Double) : Token()
        class Op(val symbol: Char) : Token()
        // A postfix percent sign: "15%" is 0.15, and "80+15%" adds 15% of 80.
        object Percent : Token()
        object Open : Token()
        object Close : Token()
    }

    private fun evaluateExpression(text: String): Result? {
        val tokens = tokenize(text) ?: return null
        // A bare number is a query, not a calculation: "-5" too.
        if (tokens.none { (it is Token.Op && it.symbol != NEGATE) || it is Token.Percent }) return null
        val value = evalRpn(toRpn(tokens) ?: return null) ?: return null
        if (!value.isFinite()) return null
        val shown = formatNumber(value)
        return Result("= $shown", shown)
    }

    private fun tokenize(text: String): List<Token>? {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == ' ' -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < text.length && (text[i].isDigit() || text[i] == '.')) i++
                    // An exponent, as a very large or small answer is shown
                    // ("1.0e-10") and so comes back after a long press.
                    if (i < text.length && text[i] == 'e') {
                        var end = i + 1
                        if (end < text.length && (text[end] == '-' || text[end] == '+')) end++
                        if (end < text.length && text[end].isDigit()) {
                            while (end < text.length && text[end].isDigit()) end++
                            i = end
                        }
                    }
                    val value = text.substring(start, i).toDoubleOrNull() ?: return null
                    tokens.add(Token.Num(value))
                }
                c == '(' -> { tokens.add(Token.Open); i++ }
                c == ')' -> { tokens.add(Token.Close); i++ }
                // One rule for '%': straight before an operand it is the
                // remainder: a number ("15 % 8", "15%8"), a bracket
                // ("17 % (5)") or a minus glued to either ("15 % -8"). Anywhere
                // else ("15%", "200*15%", "15% of 80", "15% - 8") it is a
                // percent sign.
                c == '%' -> {
                    i++
                    var next = i
                    while (next < text.length && text[next] == ' ') next++
                    fun startsOperand(at: Int) =
                        at < text.length && (text[at].isDigit() || text[at] == '.' || text[at] == '(')
                    val beforeNumber = startsOperand(next) ||
                        (next < text.length && text[next] == '-' && startsOperand(next + 1))
                    tokens.add(if (beforeNumber) Token.Op('%') else Token.Percent)
                }
                // "15% of 80": "of" after a percent multiplies.
                c == 'o' && text.startsWith("of", i) && tokens.lastOrNull() is Token.Percent -> {
                    tokens.add(Token.Op('*'))
                    i += 2
                }
                c in "+*/^" || c == '×' || c == '÷' -> {
                    tokens.add(Token.Op(when (c) { '×' -> '*'; '÷' -> '/'; else -> c }))
                    i++
                }
                c == '-' -> {
                    // A unary minus is an operator of its own, weaker than a
                    // power: "-2^2" is -4, and it can stand before a bracket
                    // ("-(3+2)"). Folded into the number, it made "-2^2" 4
                    // and dropped the row for "-(3+2)" (B67).
                    val prev = tokens.lastOrNull()
                    val unary = prev == null || prev is Token.Op || prev is Token.Open
                    tokens.add(Token.Op(if (unary) NEGATE else '-'))
                    i++
                }
                else -> return null
            }
        }
        return tokens.takeIf { it.isNotEmpty() }
    }

    private fun precedence(op: Char): Int = when (op) {
        '^' -> 4
        NEGATE -> 3
        '*', '/', '%' -> 2
        else -> 1
    }

    // The unary minus, as an operator symbol of its own.
    private const val NEGATE = 'n'

    private fun toRpn(tokens: List<Token>): List<Token>? {
        val output = mutableListOf<Token>()
        val stack = ArrayDeque<Token>()
        for (token in tokens) {
            when (token) {
                // A postfix percent binds tightest, to what comes just before.
                is Token.Num, is Token.Percent -> output.add(token)
                // A prefix operator waits for its operand: it pops nothing.
                is Token.Op -> if (token.symbol == NEGATE) stack.addLast(token) else {
                    while (stack.isNotEmpty()) {
                        val top = stack.last() as? Token.Op ?: break
                        val leftAssoc = token.symbol != '^'
                        val outranked = precedence(top.symbol) > precedence(token.symbol) ||
                            (leftAssoc && precedence(top.symbol) == precedence(token.symbol))
                        if (!outranked) break
                        output.add(stack.removeLast())
                    }
                    stack.addLast(token)
                }
                is Token.Open -> stack.addLast(token)
                is Token.Close -> {
                    while (stack.isNotEmpty() && stack.last() !is Token.Open) {
                        output.add(stack.removeLast())
                    }
                    if (stack.isEmpty()) return null
                    stack.removeLast()
                }
            }
        }
        while (stack.isNotEmpty()) {
            val top = stack.removeLast()
            if (top is Token.Open) return null
            output.add(top)
        }
        return output
    }

    // A value on the evaluation stack, marked when it came straight from a
    // percent sign so that adding or taking it away works on the left side.
    private class Value(val number: Double, val percent: Boolean = false)

    private fun evalRpn(rpn: List<Token>): Double? {
        val stack = ArrayDeque<Value>()
        for (token in rpn) {
            when (token) {
                is Token.Num -> stack.addLast(Value(token.value))
                is Token.Percent -> {
                    if (stack.isEmpty()) return null
                    stack.addLast(Value(stack.removeLast().number / 100, percent = true))
                }
                is Token.Op -> if (token.symbol == NEGATE) {
                    if (stack.isEmpty()) return null
                    val operand = stack.removeLast()
                    stack.addLast(Value(-operand.number, operand.percent))
                } else {
                    if (stack.size < 2) return null
                    val right = stack.removeLast()
                    val a = stack.removeLast().number
                    val b = right.number
                    stack.addLast(
                        Value(
                            when (token.symbol) {
                                // "80+15%" is 80 and 15% of it: 92, as on a
                                // pocket calculator; "80-15%" is 68.
                                '+' -> if (right.percent) a + a * b else a + b
                                '-' -> if (right.percent) a - a * b else a - b
                                '*' -> a * b
                                '/' -> a / b
                                '%' -> a % b
                                '^' -> a.pow(b)
                                else -> return null
                            }
                        )
                    )
                }
                else -> return null
            }
        }
        return stack.singleOrNull()?.number
    }

    private fun formatNumber(value: Double): String {
        if (value == 0.0) return "0"
        if (abs(value) >= 1e15 || abs(value) < 1e-9) return value.toString()
        // Small values by significant digits: six decimals printed 0.0000004
        // as "0" and kept one digit of 0.000123456 (B64).
        if (abs(value) < 1e-3) {
            return java.math.BigDecimal(value).round(java.math.MathContext(6)).stripTrailingZeros().toPlainString()
        }
        val whole = value.toLong()
        if (whole.toDouble() == value) return whole.toString()
        // Up to 6 decimals, trailing zeros trimmed.
        return String.format(java.util.Locale.ROOT, "%.6f", value).trimEnd('0').trimEnd('.')
    }
}
