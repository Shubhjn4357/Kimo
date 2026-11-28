package com.kimo

import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.model.SubtitleCue
import com.kimo.core.translation.FirebaseGeminiSubtitleTranslator
import com.kimo.core.translation.LocalOfflineSubtitleTranslator
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class M7OfflineTranslationUnitTest {

    @Test
    fun devanagariToHinglishTransliterationRemovesDevanagariAndPreservesLatinFlow() {
        val devanagari = "नमस्ते दोस्तों। आज हम नया वीडियो बनाएंगे!"
        val hinglish = LocalOfflineSubtitleTranslator.transliterateDevanagariToHinglish(devanagari)

        assertFalse("Transliterated Hinglish must contain no Devanagari codepoints", LocalOfflineSubtitleTranslator.containsDevanagari(hinglish))
        assertTrue("Expected namaste in output: $hinglish", hinglish.contains("namaste", ignoreCase = true))
        assertTrue("Expected doston in output: $hinglish", hinglish.contains("doston", ignoreCase = true))
        assertTrue("Expected punctuation preserved: $hinglish", hinglish.endsWith("!"))
    }

    @Test
    fun offlineLexiconTranslatesEnToHiHiLatnToEnEnToEsAndEnToFr() {
        val hi = LocalOfflineSubtitleTranslator.translateSingleLineOffline(
            text = "Hello friends! Welcome to our new studio.",
            sourceLang = "en",
            targetLanguage = TranslationLanguage.HINDI
        )
        assertTrue("Expected Hindi Devanagari output: $hi", LocalOfflineSubtitleTranslator.containsDevanagari(hi))
        assertTrue("Expected Hindi greeting: $hi", hi.contains("नमस्ते दोस्तों"))
        assertTrue("Expected punctuation preserved: $hi", hi.contains("!") && hi.endsWith("."))

        val en = LocalOfflineSubtitleTranslator.translateSingleLineOffline(
            text = "Namaste doston! Aaj hum naya video banayenge.",
            sourceLang = "hi-Latn",
            targetLanguage = TranslationLanguage.ENGLISH
        )
        assertTrue("Expected English greeting: $en", en.contains("Hello friends", ignoreCase = true))
        assertTrue("Expected Today we: $en", en.contains("Today we", ignoreCase = true))

        val es = LocalOfflineSubtitleTranslator.translateSingleLineOffline(
            text = "Hello friends, create your story!",
            sourceLang = "en",
            targetLanguage = TranslationLanguage.SPANISH
        )
        assertTrue("Expected Spanish phrase: $es", es.contains("hola amigos", ignoreCase = true))
        assertTrue("Expected Spanish story: $es", es.contains("crea tu historia", ignoreCase = true))

        val fr = LocalOfflineSubtitleTranslator.translateSingleLineOffline(
            text = "Thank you, hello friends!",
            sourceLang = "en",
            targetLanguage = TranslationLanguage.FRENCH
        )
        assertTrue("Expected French merci: $fr", fr.contains("merci", ignoreCase = true))
        assertTrue("Expected French greeting: $fr", fr.contains("bonjour les amis", ignoreCase = true))
    }

    @Test
    fun subtitleFormatterExportsOriginalTranslatedAndBilingualSrtAndVtt() {
        val cues = listOf(
            SubtitleCue(
                id = "cue_1",
                startUs = 0L,
                endUs = 2_000_000L,
                originalText = "Hello friends",
                translatedText = "नमस्ते दोस्तों",
                sourceLanguage = "en",
                targetLanguage = "hi"
            )
        )

        val originalSrt = SubtitleFormatter.toSrt(cues, displayMode = SubtitleDisplayMode.ORIGINAL)
        assertTrue(originalSrt.contains("Hello friends"))
        assertFalse(originalSrt.contains("नमस्ते दोस्तों"))

        val translatedSrt = SubtitleFormatter.toSrt(cues, displayMode = SubtitleDisplayMode.TRANSLATED)
        assertTrue(translatedSrt.contains("नमस्ते दोस्तों"))
        assertFalse(translatedSrt.contains("Hello friends"))

        val bilingualSrt = SubtitleFormatter.toSrt(cues, displayMode = SubtitleDisplayMode.BILINGUAL)
        assertTrue(bilingualSrt.contains("Hello friends\nनमस्ते दोस्तों"))

        val bilingualVtt = SubtitleFormatter.toVtt(cues, displayMode = SubtitleDisplayMode.BILINGUAL)
        assertTrue(bilingualVtt.startsWith("WEBVTT"))
        assertTrue(bilingualVtt.contains("Hello friends\nनमस्ते दोस्तों"))
    }

    @Test
    fun geminiStructuredTranslationJsonMapsExactCueIdsAndPreservesTimings() {
        val originalCues = listOf(
            SubtitleCue(
                id = "cue_a",
                startUs = 500_000L,
                endUs = 2_500_000L,
                originalText = "Welcome to Kimo Studio",
                sourceLanguage = "en"
            ),
            SubtitleCue(
                id = "cue_b",
                startUs = 2_600_000L,
                endUs = 4_800_000L,
                originalText = "Create your story offline",
                sourceLanguage = "en"
            )
        )

        val json = """
            {
              "items": [
                { "id": "cue_a", "translatedText": "किमो स्टूडियो में आपका स्वागत है" },
                { "id": "cue_b", "translatedText": "ऑफ़लाइन अपनी कहानी बनाएं" }
              ]
            }
        """.trimIndent()

        val mapped = FirebaseGeminiSubtitleTranslator.parseStructuredTranslationsJson(
            jsonText = json,
            originalCues = originalCues,
            targetLanguage = TranslationLanguage.HINDI
        )

        assertEquals(2, mapped.size)
        assertEquals("cue_a", mapped[0].id)
        assertEquals(500_000L, mapped[0].startUs)
        assertEquals(2_500_000L, mapped[0].endUs)
        assertEquals("Welcome to Kimo Studio", mapped[0].originalText)
        assertEquals("किमो स्टूडियो में आपका स्वागत है", mapped[0].translatedText)
        assertEquals("hi", mapped[0].targetLanguage)

        assertEquals("cue_b", mapped[1].id)
        assertEquals("ऑफ़लाइन अपनी कहानी बनाएं", mapped[1].translatedText)
    }
}
