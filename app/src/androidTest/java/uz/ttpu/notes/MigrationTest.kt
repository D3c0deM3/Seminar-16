package uz.ttpu.notes

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.MIGRATION_1_2
import uz.ttpu.notes.data.MIGRATION_3_4
import uz.ttpu.notes.data.Priority
import kotlin.test.assertFailsWith

/** Q24, Q25. Needs app/schemas/.../1.json … 4.json (they are copied into the test APK's assets). */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        listOf(AppDatabase.RenameBodyToContent()),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun createV1WithTwoNotes() {
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL("INSERT INTO notebook (id, name) VALUES (1, 'Inbox')")
            db.execSQL("INSERT INTO note (id, title, body, created_at, pinned, notebookId, color) VALUES (1, 'First', 'body 1', 1000, 0, 1, 3)")
            db.execSQL("INSERT INTO note (id, title, body, created_at, pinned, notebookId, color) VALUES (2, 'Second', 'body 2', 2000, 1, 1, 5)")
            db.execSQL("INSERT INTO tag (id, name) VALUES (1, 'kept')")
            db.execSQL("INSERT INTO note_tag (noteId, tagId) VALUES (2, 1)")
        }
    }

    // ---- Q24: 1 -> 2, manual ----
    @Test fun migrate1To2_keepsRows_addsDefaultPriority() {
        createV1WithTwoNotes()
        val db = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)   // also validates against 2.json
        db.query("SELECT id, title, priority FROM note ORDER BY id").use { c ->
            assertEquals(2, c.count)
            while (c.moveToNext()) assertEquals("NORMAL", c.getString(2))
        }
    }

    // ---- Q25: 2 -> 3, @AutoMigration + @RenameColumn ----
    @Test fun migrate2To3_renamesBodyToContent() {
        helper.createDatabase(dbName, 2).use { db ->
            db.execSQL("INSERT INTO notebook (id, name) VALUES (1, 'Inbox')")
            db.execSQL("INSERT INTO note (id, title, body, created_at, pinned, notebookId, color, priority) VALUES (1, 'T', 'old body', 1000, 0, 1, 0, 'HIGH')")
        }
        val db = helper.runMigrationsAndValidate(dbName, 3, true)   // auto-migrations run by themselves
        db.query("SELECT content, priority FROM note WHERE id = 1").use { c ->
            c.moveToFirst()
            assertEquals("old body", c.getString(0))
            assertEquals("HIGH", c.getString(1))
        }
    }

    // ---- Q25: 3 -> 4, manual table rebuild (drop `color`) ----
    @Test fun migrate3To4_dropsColor_keepsDataAndLinks() {
        helper.createDatabase(dbName, 3).use { db ->
            db.execSQL("INSERT INTO notebook (id, name) VALUES (1, 'Inbox')")
            db.execSQL("INSERT INTO note (id, title, content, created_at, pinned, notebookId, color, priority) VALUES (1, 'T', 'c', 1000, 1, 1, 9, 'LOW')")
            db.execSQL("INSERT INTO tag (id, name) VALUES (1, 'x')")
            db.execSQL("INSERT INTO note_tag (noteId, tagId) VALUES (1, 1)")
        }
        val db = helper.runMigrationsAndValidate(dbName, 4, true, MIGRATION_3_4)
        db.query("PRAGMA table_info(note)").use { c ->
            val columns = buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
            assertFalse("color" in columns)
        }
        db.query("SELECT title, content, pinned, priority FROM note").use { c ->
            c.moveToFirst()
            assertEquals(listOf("T", "c", "1", "LOW"), (0..3).map { c.getString(it) })
        }
        db.query("SELECT COUNT(*) FROM note_tag").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
    }

    // ---- The whole chain through the REAL Room database (validates against the entities) ----
    @Test fun migrate1To4_withRoom() = runTest {
        createV1WithTwoNotes()
        val room = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .build()
        helper.closeWhenFinished(room)
        val notes = room.noteDao().getAll().sortedBy { it.id }
        assertEquals(listOf("body 1", "body 2"), notes.map { it.content })
        assertEquals(listOf(Priority.NORMAL, Priority.NORMAL), notes.map { it.priority })
        assertEquals(listOf("kept"), room.tagDao().tagsOf(2)!!.tags.map { it.name })
    }

    // ---- Q25: shipping WITHOUT a migration ----
    @Test fun missingMigration_crashes() = runTest {
        createV1WithTwoNotes()
        val room = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName).build()
        helper.closeWhenFinished(room)
        val e = assertFailsWith<IllegalStateException> { room.noteDao().getAll() }
        println("Q25 no migration: ${e.message}")     // "A migration from 1 to 4 was required but not found…"
    }

    // ---- Q25: fallbackToDestructiveMigration -> no crash, but the user's notes are GONE ----
    @Test fun destructiveFallback_wipesData() = runTest {
        createV1WithTwoNotes()
        val room = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
        helper.closeWhenFinished(room)
        assertEquals(0, room.noteDao().count())
    }
}
