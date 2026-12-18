package com.blendra.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StringsTest {
    private fun fields(s: Strings) = Strings::class.java.declaredFields
        .filter { it.type == String::class.java }
        .onEach { it.isAccessible = true }
        .associate { it.name to it.get(s) as String }

    @Test fun englishIsTheDefault() {
        assertEquals(Language.EN, Language.fromCode(null))
        assertEquals(Language.EN, Language.fromCode("fr"))
        assertEquals(Language.ID, Language.fromCode("id"))
        assertEquals(EnglishStrings, stringsFor(Language.EN))
        assertEquals(IndonesianStrings, stringsFor(Language.ID))
    }

    @Test fun everyTextExistsInBothLanguages() {
        val en = fields(EnglishStrings); val id = fields(IndonesianStrings)
        assertTrue(en.size > 60)
        assertEquals(en.keys, id.keys)
        for ((k, v) in en) assertTrue("English '$k' is blank", v.isNotBlank())
        for ((k, v) in id) assertTrue("Indonesian '$k' is blank", v.isNotBlank())
    }

    @Test fun indonesianIsActuallyTranslated() {
        val en = fields(EnglishStrings); val id = fields(IndonesianStrings)
        val same = en.filter { (k, v) -> id[k] == v }.keys
        // Names that are the same in both languages (File, Edit, Grid, OK, Material, MCP).
        assertTrue("too many untranslated: $same", same.size <= 8)
        assertEquals("MCP", EnglishStrings.mcp)
        assertEquals("MCP", IndonesianStrings.mcp)
    }

    @Test fun formattedTextsFollowTheLanguage() {
        assertEquals("Delete Cube?", EnglishStrings.deleteTitle("Cube"))
        assertEquals("Hapus Cube?", IndonesianStrings.deleteTitle("Cube"))
        assertNotEquals(EnglishStrings.openedProject(3), IndonesianStrings.openedProject(3))
        assertTrue(EnglishStrings.mcpDeletePrompt("A").contains("\"A\""))
        assertTrue(IndonesianStrings.mcpDeletePrompt("A").contains("\"A\""))
    }
}
