package dev.eireader.uikit

import java.text.DecimalFormatSymbols
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EiNumbersTest {

    private val ar = Locale.forLanguageTag("ar")

    /**
     * The digits and separators follow the interface language for German and
     * Russian; Arabic is checked against [String.format] itself, because the
     * digit glyphs depend on the platform's ICU data (Latin on the host JVM,
     * Arabic-Indic on Android) while the invariant that matters is that a
     * counter here and a `%d`/`%.1f` from `strings.xml` always agree.
     */
    @Test
    fun `digits and separators follow the locale`() {
        assertEquals("12.5", eiDecimal(12.5, 1, Locale.US))
        assertEquals("12,5", eiDecimal(12.5, 1, Locale.GERMAN))
        assertEquals("12,5", eiDecimal(12.5, 1, Locale.forLanguageTag("ru")))
        assertEquals(String.format(ar, "%.1f", 12.5), eiDecimal(12.5, 1, ar))
        assertEquals(String.format(ar, "%.0f", 12.0), eiDecimal(12, 0, ar))
    }

    /** Ratings and counters drop trailing zeros instead of padding them. */
    @Test
    fun `trailing zeros are trimmed but significant digits stay`() {
        assertEquals("5", eiDecimal(5f, 1, Locale.US))
        assertEquals("4.5", eiDecimal(4.5f, 1, Locale.US))
        assertEquals("0.35", eiDecimal(0.35, 2, Locale.US))
        assertEquals("1.5", eiDecimal(1.5, 2, Locale.US))
        // Trimming must remove the separator too, whatever glyph it is.
        assertEquals(String.format(ar, "%.0f", 12.0), eiDecimal(12.0, 2, ar))
    }

    /** Download-delay style values: 0, 250, 2000 and 10000 ms in seconds. */
    @Test
    fun `delay values trim trailing zeros in default and arabic locales`() {
        for (locale in listOf(Locale.US, ar)) {
            val symbols = DecimalFormatSymbols.getInstance(locale)
            for (ms in listOf(0, 250, 2000, 10000)) {
                val seconds = ms / 1000.0
                val result = eiDecimal(seconds, 2, locale)
                if (symbols.decimalSeparator in result) {
                    assertTrue("ends with ASCII zero: $result", !result.endsWith("0"))
                    assertTrue(
                        "ends with locale zero: $result",
                        !result.endsWith(symbols.zeroDigit.toString()),
                    )
                }
                val expected = if (ms == 250) {
                    String.format(locale, "%.2f", seconds)
                } else {
                    String.format(locale, "%.0f", seconds)
                }
                assertEquals("$ms ms in $locale", expected, result)
            }
        }
    }

    /** No thousands separators: these strings sit in compact chips and rows. */
    @Test
    fun `grouping stays off`() {
        assertEquals("1432", eiDecimal(1432, 0, Locale.US))
        // No separators at all: the formatted value is exactly the plain integer.
        assertEquals(String.format(ar, "%.0f", 1432.0), eiDecimal(1432, 0, ar))
        assertTrue(eiDecimal(1432, 0, ar).none { it == ',' || it == '٬' })
    }
}
