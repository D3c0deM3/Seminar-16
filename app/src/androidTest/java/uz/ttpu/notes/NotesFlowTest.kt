package uz.ttpu.notes

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.notes.data.Address
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.Contact
import uz.ttpu.notes.data.Note
import java.time.Instant

/** Q27: Room Flows re-emit after writes to the tables the query reads, and only those. */
@RunWith(AndroidJUnit4::class)
class NotesFlowTest {
    private lateinit var db: AppDatabase

    @Before fun setUp() { db = newInMemoryDb() }
    @After fun tearDown() = db.close()

    @Test fun emitsEmpty_thenInsertedNote() = runTest {
        db.noteDao().observeAll().test {
            assertEquals(emptyList<Note>(), awaitItem())
            db.noteDao().insert(Note(title = "first", createdAt = Instant.now()))
            assertEquals(listOf("first"), awaitItem().map { it.title })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun updateEmitsNewList() = runTest {
        val id = db.noteDao().insert(Note(title = "draft", createdAt = Instant.now()))
        db.noteDao().observeAll().test {
            assertEquals("draft", awaitItem().single().title)
            db.noteDao().update(db.noteDao().getById(id)!!.copy(title = "final"))
            assertEquals("final", awaitItem().single().title)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun writeToOtherTable_doesNotEmit() = runTest {
        db.noteDao().observeAll().test {
            awaitItem()                                           // the initial (empty) list
            db.contactDao().insert(Contact(name = "Ali", home = Address("Amir Temur 1", "Tashkent"), work = Address("Uni", "Tashkent")))
            withContext(Dispatchers.Default) { delay(500) }       // real time: give Room a chance to (wrongly) emit
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }
}
