package uz.ttpu.notes

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.Note
import uz.ttpu.notes.data.NoteDao
import java.time.Instant
import kotlin.test.assertFailsWith

/** Q4 (return values), Q6 (queries), Q8 (main thread), Q26 (six DAO tests, fresh DB each). */
@RunWith(AndroidJUnit4::class)
class NoteDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: NoteDao
    private val t0 = Instant.parse("2026-12-01T00:00:00Z")
    private fun note(title: String, minutes: Long = 0, id: Long = 0) =
        Note(id = id, title = title, createdAt = t0.plusSeconds(minutes * 60))

    @Before fun setUp() { db = newInMemoryDb(); dao = db.noteDao() }
    @After fun tearDown() = db.close()

    // ---------------- Q4 ----------------
    @Test fun q4_returnValues() = runTest {
        val id = dao.insert(note("one"))
        val ids = dao.insertAll(listOf(note("two"), note("three")))
        val updated = dao.update(note("ONE", id = id))
        val updatedMissing = dao.update(note("ghost", id = 999))
        val deleted = dao.delete(note("ONE", id = id))
        val deletedMissing = dao.deleteById(999)
        println("Q4 insert=$id insertAll=$ids update=$updated updateMissing=$updatedMissing delete=$deleted deleteMissing=$deletedMissing")
        assertEquals(1L, id)
        assertEquals(listOf(2L, 3L), ids)
        assertEquals(1, updated)
        assertEquals(0, updatedMissing)          // a missing row is NOT an error: 0 rows changed
        assertEquals(1, deleted)
        assertEquals(0, deletedMissing)
    }

    @Test fun q4_duplicatePrimaryKey_throws() = runTest {
        dao.insert(note("a", id = 7))
        val e = assertFailsWith<SQLiteConstraintException> { dao.insert(note("b", id = 7)) }
        println("Q4 duplicate PK: ${e::class.java.name}: ${e.message}")
    }

    // ---------------- Q26: six DAO tests ----------------
    @Test fun insertAndRead() = runTest {
        val id = dao.insert(note("Salom"))
        assertEquals("Salom", dao.getById(id)?.title)
        assertEquals(1, dao.count())
    }

    @Test fun update() = runTest {
        val id = dao.insert(note("draft"))
        dao.update(dao.getById(id)!!.copy(title = "final", pinned = true))
        val n = dao.getById(id)!!
        assertEquals("final", n.title); assertEquals(true, n.pinned)
    }

    @Test fun delete() = runTest {
        val id = dao.insert(note("temp"))
        assertEquals(1, dao.deleteById(id))
        assertNull(dao.getById(id))
    }

    @Test fun ordering_newestFirst() = runTest {
        dao.insertAll(listOf(note("old", 1), note("newest", 3), note("middle", 2)))
        assertEquals(listOf("newest", "middle", "old"), dao.observeAll().first().map { it.title })
        assertEquals(listOf("newest"), dao.createdAfter(t0.plusSeconds(150)).map { it.title })
    }

    @Test fun search_likeAndCyrillic() = runTest {
        dao.insertAll(listOf(note("Salom dunyo"), note("Привет"), note("Hello")))
        assertEquals(listOf("Salom dunyo"), dao.search("salom").first().map { it.title })   // Latin: case-insensitive
        assertEquals(listOf("Привет"), dao.search("Привет").first().map { it.title })
        val lower = dao.search("привет").first().map { it.title }
        println("Q6 LIKE '%привет%' -> $lower")       // SQLite LIKE folds ASCII only -> []
        assertEquals(emptyList<String>(), lower)
    }

    @Test fun upsert_insertsThenUpdates() = runTest {
        val id = dao.upsert(note("first"))
        dao.upsert(note("second", id = id))
        assertEquals(1, dao.count())
        assertEquals("second", dao.getById(id)!!.title)
    }

    // ---------------- Q8 ----------------
    @Test fun q8_blockingCallOnMainThread_throws() {
        val strict = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        var error: Throwable? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            error = runCatching { strict.noteDao().getAllBlocking() }.exceptionOrNull()
        }
        println("Q8: ${error?.javaClass?.name}: ${error?.message}")
        assertEquals(IllegalStateException::class.java, error?.javaClass)
        strict.close()
    }
}
