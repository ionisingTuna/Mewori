package com.mewori.app.feature.search

import com.mewori.app.data.local.db.dao.ExtraPageSearchRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SearchHashtagTest {

    @Test
    fun matchesHashtag_handlesTurkishDottedCapitalIUnderEnglishAndGermanLocales() {
        val locales = listOf(Locale.ENGLISH, Locale.GERMAN, Locale.forLanguageTag("tr-TR"))
        for (locale in locales) {
            val activeTagLower = "#İstanbul".lowercase(locale)
            assertTrue(
                "Expected #İstanbul to match under locale $locale",
                SearchViewModel.matchesHashtag("Trip to #İstanbul tomorrow", activeTagLower, locale),
            )
            assertFalse(
                "Prefix #İst must not falsely match #İstanbul under locale $locale",
                SearchViewModel.matchesHashtag("Short #İst note", activeTagLower, locale),
            )
        }
    }

    @Test
    fun matchesHashtag_handlesCombiningMarksAndCaseInsensitivity() {
        val locale = Locale.ENGLISH
        val decomposed = "#I\u0307zmir_2026"
        val activeTagLower = decomposed.lowercase(locale)
        assertTrue(SearchViewModel.matchesHashtag("Notes $decomposed done", activeTagLower, locale))
        assertTrue(SearchViewModel.matchesHashtag("Notes #coffee", "#Coffee".lowercase(locale), locale))
    }

    @Test
    fun mapExtraPageSearchRow_producesIdenticalTitleSnippetAndKeyWithoutStrokes() {
        val row = ExtraPageSearchRow(
            id = 42L,
            epochDay = 20_500L,
            noteText = "\n  First heading line  \nSecond detail line #plan",
        )
        val item = SearchViewModel.mapExtraPageSearchRow(row)
        assertEquals("extra_42", item.key)
        assertEquals(20_500L, item.epochDay)
        assertEquals(SearchResultType.NOTE, item.type)
        assertEquals("  First heading line  ", item.title)
        assertEquals("First heading line  \nSecond detail line #plan", item.snippet)
        assertFalse(item.openInDiary)
    }
}
