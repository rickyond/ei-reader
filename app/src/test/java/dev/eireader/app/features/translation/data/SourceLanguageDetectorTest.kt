package dev.eireader.app.features.translation.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Script-based source guess. The value of the feature is the non-Latin case
 * (an inherited Latin global would translate a Chinese or Russian book with
 * the wrong source); Latin text must stay undetected instead of guessing.
 */
class SourceLanguageDetectorTest {
    @Test
    fun `non-Latin scripts are named`() {
        assertEquals(
            "ja",
            detectSourceLanguage(
                "彼は走った。これは剣だ。彼女は微笑んで、静かに言った。",
            ),
        )
        assertEquals(
            "zh",
            detectSourceLanguage("他跑得很快，剑还在手里。她说了一句话，然后转身离开了房间。"),
        )
        assertEquals(
            "ko",
            detectSourceLanguage("그는 빨리 달렸다. 그녀는 조용히 말했고, 방을 떠났다."),
        )
        assertEquals("ru", detectSourceLanguage("Он быстро бежал по улице, а она молчала."))
        assertEquals("ar", detectSourceLanguage("كان يجري بسرعة في الشارع دون أن ينظر خلفه."))
        assertEquals("th", detectSourceLanguage("เขาวิ่งเร็วมากและไม่หันกลับมามอง"))
        assertEquals("hi", detectSourceLanguage("वह तेजी से दौड़ा और पीछे मुड़कर नहीं देखा।"))
        assertEquals("he", detectSourceLanguage("הוא רץ מהר ברחוב ולא הסתכל אחורה."))
        assertEquals("el", detectSourceLanguage("Έτρεχε γρήγορα στον δρόμο χωρίς να κοιτάξει πίσω."))
    }

    @Test
    fun `japanese wins even when kanji outnumber kana`() {
        val kanjiHeavy = "第一章　皇帝陛下の御前会議において、宰相は静かに口を開いた。" +
            "臣下たちは息を呑んだ。"
        assertEquals("ja", detectSourceLanguage(kanjiHeavy))
    }

    @Test
    fun `latin text stays undetected`() {
        assertNull(detectSourceLanguage("He ran quickly down the street without looking back."))
        assertNull(detectSourceLanguage("Dia berlari cepat di jalan tanpa menoleh ke belakang."))
        assertNull(detectSourceLanguage(""))
        assertNull(detectSourceLanguage("1234 … !!"))
    }

    @Test
    fun `a stray foreign name does not flip a latin book`() {
        val mixed = "He picked up the 剑 and ran through the crowded market, dodging carts."
        assertNull(detectSourceLanguage(mixed))
    }
}
