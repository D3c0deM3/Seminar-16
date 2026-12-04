package uz.ttpu.notes

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.Note
import uz.ttpu.notes.data.NoteTagCrossRef
import uz.ttpu.notes.data.Notebook
import uz.ttpu.notes.data.Tag
import java.time.Instant
import kotlin.test.assertFailsWith

/** Q16, Q18 (cascade + missing parent), Q19 (REPLACE vs @Upsert), Q20 (many-to-many). */
@RunWith(AndroidJUnit4::class)
class RelationsTest {
    private lateinit var db: AppDatabase
    private fun note(title: String, notebookId: Long) = Note(title = title, createdAt = Instant.now(), notebookId = notebookId)

    @Before fun setUp() { db = newInMemoryDb() }
    @After fun tearDown() = db.close()

    private suspend fun notebookWithThreeNotes(): Long {
        val id = db.notebookDao().insert(Notebook(name = "Uni"))
        repeat(3) { db.noteDao().insert(note("n$it", id)) }
        return id
    }

    @Test fun q16_notebookWithNotes() = runTest {
        val id = notebookWithThreeNotes()
        val loaded = db.notebookDao().observeWithNotes().first().single { it.notebook.id == id }
        assertEquals(3, loaded.notes.size)
    }

    @Test fun q18_cascade_deletingNotebookDeletesItsNotes() = runTest {
        val id = notebookWithThreeNotes()
        db.notebookDao().delete(Notebook(id = id, name = "Uni"))
        assertEquals(0, db.notebookDao().countNotes(id))
    }

    @Test fun q18_noteWithMissingNotebook_throws() = runTest {
        val e = assertFailsWith<SQLiteConstraintException> { db.noteDao().insert(note("orphan", notebookId = 999)) }
        println("Q18 missing parent: ${e::class.java.name}: ${e.message}")   // FOREIGN KEY constraint failed
    }

    @Test fun q19_replaceLosesChildren_upsertDoesNot() = runTest {
        val id = notebookWithThreeNotes()
        db.notebookDao().insertReplace(Notebook(id = id, name = "Uni v2"))
        val afterReplace = db.notebookDao().countNotes(id)

        repeat(3) { db.noteDao().insert(note("again$it", id)) }
        db.notebookDao().upsert(Notebook(id = id, name = "Uni v3"))
        val afterUpsert = db.notebookDao().countNotes(id)

        println("Q19 REPLACE -> $afterReplace notes, @Upsert -> $afterUpsert notes")
        assertEquals(0, afterReplace)     // REPLACE = DELETE + INSERT -> CASCADE removed the notes
        assertEquals(3, afterUpsert)      // UPSERT = UPDATE in place -> nothing deleted
    }

    @Test fun q20_manyToMany_bothDirections() = runTest {
        val n1 = db.noteDao().insert(note("Shopping", Notebook.INBOX_ID))
        val n2 = db.noteDao().insert(note("Lecture 21", Notebook.INBOX_ID))
        val home = db.tagDao().insert(Tag(name = "home"))
        val urgent = db.tagDao().insert(Tag(name = "urgent"))
        val study = db.tagDao().insert(Tag(name = "study"))
        listOf(n1 to home, n1 to urgent, n2 to urgent, n2 to study)
            .forEach { (n, t) -> db.tagDao().addTagToNote(NoteTagCrossRef(n, t)) }
        db.tagDao().addTagToNote(NoteTagCrossRef(n1, home))      // duplicate link -> IGNORE, no error

        assertEquals(setOf("home", "urgent"), db.tagDao().tagsOf(n1)!!.tags.map { it.name }.toSet())
        assertEquals(setOf("Shopping", "Lecture 21"), db.tagDao().notesOf(urgent)!!.notes.map { it.title }.toSet())
        assertEquals(listOf("Lecture 21"), db.tagDao().notesOf(study)!!.notes.map { it.title })

        db.noteDao().deleteById(n1)                               // CASCADE removes its links too
        assertEquals(listOf("Lecture 21"), db.tagDao().notesOf(urgent)!!.notes.map { it.title })
    }
}
