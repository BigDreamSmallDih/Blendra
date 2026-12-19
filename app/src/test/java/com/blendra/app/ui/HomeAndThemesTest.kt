package com.blendra.app.ui

import androidx.compose.ui.graphics.Color
import com.blendra.app.storage.ProjectFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAndThemesTest {

    private fun lum(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

    @Test fun themeIdsAreUniqueAndTheDefaultComesFirst() {
        val ids = Themes.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(Themes.DEFAULT_ID, Themes.all.first().id)
        assertEquals(Themes.all.first(), Themes.byId("no-such-theme"))
        assertEquals(Themes.all.first(), Themes.byId(null))
        assertTrue(Themes.all.size >= 8)
        assertTrue(Themes.all.any { it.name.contains("Catppuccin Mocha") })
    }

    @Test fun everyThemeHasReadableText() {
        for (p in Themes.all) {
            assertTrue("${p.id} text on panel", kotlin.math.abs(lum(p.text) - lum(p.panel)) > 0.4f)
            assertTrue("${p.id} text on header", kotlin.math.abs(lum(p.text) - lum(p.header)) > 0.35f)
            assertEquals("${p.id} dark flag", lum(p.panel) < 0.5f, p.dark)
        }
    }

    @Test fun homeTextIsCompleteInBothLanguages() {
        for (h in listOf(EnglishHome, IndonesianHome)) {
            HomeText::class.java.declaredFields.filter { it.type == String::class.java }.forEach {
                it.isAccessible = true
                assertTrue("${it.name} is blank", (it.get(h) as String).isNotBlank())
            }
        }
        assertNotEquals(EnglishHome.tagline, IndonesianHome.tagline)
        assertEquals("1 object", EnglishHome.objectCount(1))
        assertEquals("3 objek", IndonesianHome.objectCount(3))
    }

    @Test fun tutorialsMatchAcrossLanguages() {
        val en = tutorialSteps(EnglishStrings)
        val id = tutorialSteps(IndonesianStrings)
        assertEquals(en.size, id.size)
        assertTrue(en.size >= 6)
        (en + id).forEach { assertTrue(it.title.isNotBlank() && it.body.length > 20) }
    }

    @Test fun templatesBuildValidProjects() {
        for (t in Template.values()) {
            val specs = Templates.specs(t)
            assertEquals(specs.size, specs.map { it.id }.toSet().size)
            val back = ProjectFile.decode(Templates.json(t))
            assertEquals(specs.size, back.size)
        }
        assertTrue(Templates.specs(Template.EMPTY).isEmpty())
        assertEquals(7, Templates.specs(Template.PLAYGROUND).size)
    }

    @Test fun tourStepsAreComplete() {
        val en = tourSteps(EnglishStrings)
        val id = tourSteps(IndonesianStrings)
        assertEquals(en.map { it.target }, id.map { it.target })
        assertEquals(TourKeys.toSet(), en.map { it.target }.toSet())
        assertEquals(en.size, en.map { it.target }.toSet().size)
        for (step in en + id) assertTrue(step.title.isNotBlank() && step.body.length > 20)
        assertNotEquals(tourLabel(EnglishStrings), tourLabel(IndonesianStrings))
    }
}
