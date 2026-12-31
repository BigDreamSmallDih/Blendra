package com.blendra.app.storage

import com.blendra.app.edit.ObjectSpec
import com.blendra.app.scene.ObjectKind
import com.blendra.app.transform.Transform
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProjectLibraryTest {
    private lateinit var root: File
    private lateinit var dir: File
    private var clock = 1_000L
    private var nextId = 0
    private lateinit var library: ProjectLibrary

    @Before fun setUp() {
        root = Files.createTempDirectory("blendra-library-test").toFile()
        dir = File(root, "projects")
        clock = 1_000L
        nextId = 0
        library = ProjectLibrary(dir, now = { clock }, newId = { "p${nextId++}" })
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    private fun project(objects: Int): String = ProjectFile.encode(
        (1..objects).map { ObjectSpec(it, "Cube$it", ObjectKind.CUBE, Transform(), true) },
    )

    @Test fun createListsNewestFirstWithNameCountAndDate() {
        val a = library.create("Alpha", project(1))!!
        clock += 10
        val b = library.create("Beta", project(3))!!
        clock += 10
        val c = library.create("Gamma", project(0))!!

        val entries = library.list()
        assertEquals(listOf(c.id, b.id, a.id), entries.map { it.id })
        assertEquals(listOf("Gamma", "Beta", "Alpha"), entries.map { it.name })
        assertEquals(listOf(0, 3, 1), entries.map { it.objects })
        assertEquals(listOf(1_020L, 1_010L, 1_000L), entries.map { it.modified })
        // The stored file is a plain project file, readable back exactly.
        assertEquals(project(3), library.read(b.id))
        assertEquals(3, ProjectFile.decode(File(dir, "${b.id}.blendra.json").readText()).size)
    }

    @Test fun updateBumpsToTopAndKeepsIdAndName() {
        val a = library.create("Alpha", project(1))!!
        clock += 10
        val b = library.create("Beta", project(1))!!
        clock += 10
        val updated = library.update(a.id, project(5))!!

        assertEquals(a.id, updated.id)
        assertEquals("Alpha", updated.name)
        assertEquals(5, updated.objects)
        assertEquals(listOf(a.id, b.id), library.list().map { it.id })
        assertEquals(project(5), library.read(a.id))
    }

    @Test fun saveCreatesThenUpdatesTheSameEntry() {
        val created = library.save(null, "Alpha", project(1))!!
        clock += 10
        val updated = library.save(created.id, "Alpha", project(2))!!
        assertEquals(created.id, updated.id)
        assertEquals(1, library.list().size)
        assertEquals(2, library.list()[0].objects)

        // An id whose entry is gone (deleted/pruned) forks a fresh entry instead of failing.
        library.delete(created.id)
        val recreated = library.save(created.id, "Alpha", project(1))!!
        assertTrue(recreated.id != created.id)
        assertEquals(1, library.list().size)
    }

    @Test fun duplicateNamesGetNumericSuffixes() {
        assertEquals("Untitled project", library.create("Untitled project", project(0))!!.name)
        assertEquals("Untitled project 2", library.create("Untitled project", project(0))!!.name)
        assertEquals("Untitled project 3", library.create("Untitled project", project(0))!!.name)
        // Blank names fall back instead of storing an empty title.
        assertEquals(ProjectLibrary.DEFAULT_NAME, library.create("  ", project(0))!!.name)
    }

    @Test fun deleteRemovesOnlyThatEntry() {
        val a = library.create("Alpha", project(1))!!
        val b = library.create("Beta", project(1))!!

        assertTrue(library.delete(a.id))
        assertFalse(library.delete(a.id))
        assertEquals(listOf(b.id), library.list().map { it.id })
        assertNull(library.read(a.id))
        assertEquals(project(1), library.read(b.id))
        assertFalse(File(dir, "${a.id}.blendra.json").exists())
        assertFalse(File(dir, "${a.id}.meta.json").exists())
    }

    @Test fun deleteRejectsTraversalAndForeignIds() {
        val outside = File(root, "autosave.blendra.json").apply { writeText(project(1)) }
        val a = library.create("Alpha", project(1))!!

        for (bad in listOf("../autosave", "..\\autosave", "a/b", "", ".", "..", "p0.blendra.json", "a b")) {
            assertFalse("accepted id: $bad", library.delete(bad))
            assertNull("read id: $bad", library.read(bad))
            assertNull("updated id: $bad", library.update(bad, project(1)))
        }
        assertTrue(outside.isFile)
        assertEquals(listOf(a.id), library.list().map { it.id })
    }

    @Test fun pruneKeepsAtMostThirtyNewest() {
        val ids = (1..35).map {
            clock += 10
            library.create("Project $it", project(1))!!.id
        }
        val entries = library.list()
        assertEquals(ProjectLibrary.MAX_ENTRIES, entries.size)
        assertEquals(ids.takeLast(30).reversed(), entries.map { it.id })
        // The pruned files are really gone, sidecars included.
        for (id in ids.take(5)) {
            assertFalse(File(dir, "$id.blendra.json").exists())
            assertFalse(File(dir, "$id.meta.json").exists())
        }
    }

    @Test fun pruneNeverDeletesTheJustCreatedEntry() {
        repeat(ProjectLibrary.MAX_ENTRIES) {
            clock += 10
            library.create("Project $it", project(1))
        }
        // Clock jumps backwards: the new entry is the "oldest" but must survive its own prune.
        clock = 1L
        val fresh = library.create("Fresh", project(1))!!
        val entries = library.list()
        assertEquals(ProjectLibrary.MAX_ENTRIES, entries.size)
        assertTrue(entries.any { it.id == fresh.id })
    }

    @Test fun invalidOrOversizedProjectsAreNotStored() {
        assertNull(library.create("Broken", "not json"))
        assertNull(library.create("Broken", """{"format":"other","version":1,"objects":[]}"""))
        assertNull(library.create("Huge", " ".repeat(ProjectFile.MAX_BYTES + 1)))
        assertTrue(library.list().isEmpty())

        // A bad update leaves the stored entry untouched.
        val a = library.create("Alpha", project(2))!!
        assertNull(library.update(a.id, "not json"))
        assertEquals(project(2), library.read(a.id))
        assertEquals(2, library.list()[0].objects)
    }

    @Test fun corruptEntriesAreSkippedAndMissingSidecarFallsBack() {
        val a = library.create("Alpha", project(2))!!
        val b = library.create("Beta", project(1))!!
        // Corrupt project with a valid sidecar stays listed (so Home can offer delete), and
        // delete cleans it up. Without a sidecar it is skipped instead of crashing the list.
        File(dir, "${b.id}.blendra.json").writeText("garbage")
        assertEquals(setOf(a.id, b.id), library.list().map { it.id }.toSet())
        File(dir, "${b.id}.meta.json").delete()
        assertEquals(listOf(a.id), library.list().map { it.id })
        assertTrue(library.delete(b.id))

        // Missing sidecar: still listed, count decoded from the project, date from the file.
        File(dir, "${a.id}.meta.json").delete()
        val fallback = library.list().single()
        assertEquals(a.id, fallback.id)
        assertEquals(2, fallback.objects)
        assertEquals(File(dir, "${a.id}.blendra.json").lastModified(), fallback.modified)

        // Corrupt sidecar falls back the same way.
        File(dir, "${a.id}.meta.json").writeText("{oops")
        assertEquals(2, library.list().single().objects)
    }

    @Test fun foreignFilesInTheDirectoryAreIgnored() {
        val a = library.create("Alpha", project(1))!!
        File(dir, "notes.txt").writeText("hello")
        File(dir, "stray.blendra.json.tmp").writeText(project(1))
        File(dir, "bad name.blendra.json").writeText(project(1))
        assertEquals(listOf(a.id), library.list().map { it.id })
    }

    @Test fun emptyLibraryListsNothing() {
        assertTrue(library.list().isEmpty())
        assertNull(library.read("p0"))
        assertFalse(library.delete("p0"))
    }
}

class CurrentProjectRefTest {
    private lateinit var root: File
    private lateinit var ref: CurrentProjectRef

    @Before fun setUp() {
        root = Files.createTempDirectory("blendra-ref-test").toFile()
        ref = CurrentProjectRef(File(root, "current-project.txt"))
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    @Test fun roundTripsAndClears() {
        assertNull(ref.read())
        ref.write("p12", "My Castle")
        assertEquals("p12" to "My Castle", ref.read())
        ref.write("p13", "Other")
        assertEquals("p13" to "Other", ref.read())
        ref.clear()
        assertNull(ref.read())
    }

    @Test fun rejectsInvalidIdsAndCorruptContent() {
        ref.write("../autosave", "Nope")
        assertNull(ref.read())
        File(root, "current-project.txt").writeText("../autosave\nNope\n")
        assertNull(ref.read())
        File(root, "current-project.txt").writeText("")
        assertNull(ref.read())
    }
}
