package dev.mirutime.app.features.translation.data

/**
 * Guesses the source language of a text sample from the scripts it uses.
 *
 * Script detection is enough for the books this app translates: the inherited
 * global source is Latin, so the cases that need an explicit source are the
 * non-Latin ones. Latin-script languages stay undetected - a letter histogram
 * cannot separate English from Indonesian, and guessing "en" would silently
 * break an Indonesian book translated to another language. Null means "ask the
 * user", never "unknown language".
 */
fun detectSourceLanguage(sample: String): String? {
    var han = 0
    var kana = 0
    var hangul = 0
    var cyrillic = 0
    var arabic = 0
    var thai = 0
    var devanagari = 0
    var hebrew = 0
    var greek = 0
    var latin = 0
    for (ch in sample) {
        when (ch.code) {
            in 0x4E00..0x9FFF, in 0x3400..0x4DBF, in 0xF900..0xFAFF -> han++
            in 0x3040..0x30FF, in 0x31F0..0x31FF -> kana++
            in 0xAC00..0xD7AF, in 0x1100..0x11FF, in 0x3130..0x318F -> hangul++
            in 0x0400..0x04FF -> cyrillic++
            in 0x0600..0x06FF, in 0x0750..0x077F -> arabic++
            in 0x0E00..0x0E7F -> thai++
            in 0x0900..0x097F -> devanagari++
            in 0x0590..0x05FF -> hebrew++
            in 0x0370..0x03FF -> greek++
            in 0x0041..0x005A, in 0x0061..0x007A, in 0x00C0..0x024F -> latin++
        }
    }
    // Japanese prose always carries kana; Han-only text is Chinese. Three
    // kana are the floor for a sample that is not a stray quote.
    if (kana >= 3) return "ja"
    val letters = han + hangul + cyrillic + arabic + thai + devanagari + hebrew + greek + latin
    val dominant = maxOf(han, hangul, cyrillic, arabic, thai, devanagari, hebrew, greek)
    // A page of Latin text with one Chinese name is not a Chinese book.
    if (dominant < 20 || dominant * 10 < letters * 3) return null
    return when (dominant) {
        han -> "zh"
        hangul -> "ko"
        cyrillic -> "ru"
        arabic -> "ar"
        thai -> "th"
        devanagari -> "hi"
        hebrew -> "he"
        else -> "el"
    }
}
