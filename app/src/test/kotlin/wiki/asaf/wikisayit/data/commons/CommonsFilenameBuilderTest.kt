package wiki.asaf.wikisayit.data.commons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonsFilenameBuilderTest {
    @Test
    fun `builds lexeme filename per spec example`() {
        val filename = buildCommonsFilename(isoCode = "he", entityId = "L63595", label = "אבא", username = "Ijon")
        assertEquals("SI_L63595_(heb)_Ijon_אבא.ogg", filename)
    }

    @Test
    fun `builds item filename per spec example`() {
        val filename =
            buildCommonsFilename(isoCode = "he", entityId = "Q432522", label = "יונתן רטוש", username = "Ijon")
        assertEquals("SI_Q432522_(heb)_Ijon_יונתן רטוש.ogg", filename)
    }

    @Test
    fun `strips characters MediaWiki title syntax forbids`() {
        val filename = buildCommonsFilename(isoCode = "en", entityId = "Q1", label = "a[b]{c}#d<e>f|g", username = "u")
        assertEquals("SI_Q1_(eng)_u_a b c d e f g.ogg", filename)
    }

    @Test
    fun `collapses and trims whitespace in the label`() {
        val filename =
            buildCommonsFilename(isoCode = "en", entityId = "Q1", label = "  many   spaces  ", username = "u")
        assertEquals("SI_Q1_(eng)_u_many spaces.ogg", filename)
    }

    @Test
    fun `truncates an overlong label instead of exceeding the title length cap`() {
        val filename =
            buildCommonsFilename(isoCode = "en", entityId = "Q1", label = "x".repeat(500), username = "someone")
        assertTrue(filename.toByteArray(Charsets.UTF_8).size <= 240)
        assertTrue(filename.startsWith("SI_Q1_(eng)_someone_x"))
        assertTrue(filename.endsWith("x.ogg"))
    }

    @Test
    fun `never leaves an empty entity id as the literal string null`() {
        val filename = buildCommonsFilename(isoCode = "en", entityId = "", label = "word", username = "u")
        assertFalse(filename.contains("null"))
        assertEquals("SI__(eng)_u_word.ogg", filename)
    }

    @Test
    fun `uses the speaker name instead of the username when provided`() {
        val filename =
            buildCommonsFilename(
                isoCode = "uk",
                entityId = "L708539",
                label = "мова",
                username = "Ijon",
                speakerName = "Halyna",
            )
        assertEquals("SI_L708539_(ukr)_Halyna_мова.ogg", filename)
    }

    @Test
    fun `falls back to the username when speaker name is blank`() {
        val filename =
            buildCommonsFilename(isoCode = "en", entityId = "Q1", label = "word", username = "u", speakerName = "  ")
        assertEquals("SI_Q1_(eng)_u_word.ogg", filename)
    }

    @Test
    fun `sanitizes illegal title characters in speaker name`() {
        val filename =
            buildCommonsFilename(isoCode = "en", entityId = "Q1", label = "word", username = "u", speakerName = "a[b]c")
        assertEquals("SI_Q1_(eng)_a b c_word.ogg", filename)
    }

    @Test
    fun `maps two-letter codes to ISO 639-3`() {
        assertEquals("heb", toIso6393("he"))
        assertEquals("ukr", toIso6393("uk"))
        assertEquals("eng", toIso6393("EN"))
    }

    @Test
    fun `keeps three-letter codes as they are`() {
        assertEquals("dag", toIso6393("dag"))
        assertEquals("yue", toIso6393("yue"))
    }

    @Test
    fun `maps the base language and keeps a variant subtag`() {
        assertEquals("zho-hant", toIso6393("zh-hant"))
        assertEquals("bel-tarask", toIso6393("be-tarask"))
    }

    @Test
    fun `passes through codes Locale does not know`() {
        assertEquals("simple", toIso6393("simple"))
        assertEquals("qq", toIso6393("qq"))
    }
}
