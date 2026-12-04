package uz.ttpu.notes

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.Note
import java.time.Instant
import kotlin.system.measureTimeMillis

/** Q21: does the planner use index_note_created_at? 50,000 rows, with and without the index. */
@RunWith(AndroidJUnit4::class)
class IndexPlanTest {
    private lateinit var db: AppDatabase
    private val start = Instant.parse("2020-01-01T00:00:00Z")
    private val cutoff = start.plusSeconds(49_000 * 60L).toEpochMilli()

    @Before fun setUp() = runTest {
        db = newInMemoryDb()
        db.withTransaction {
            (0 until 50_000).chunked(1_000).forEach { chunk ->
                db.noteDao().insertAll(chunk.map { Note(title = "Seed $it", createdAt = start.plusSeconds(it * 60L)) })
            }
        }
    }

    @After fun tearDown() = db.close()

    private val sql get() = db.openHelper.writableDatabase

    private fun plan(): String =
        sql.query("EXPLAIN QUERY PLAN SELECT * FROM note WHERE created_at > ?", arrayOf<Any>(cutoff)).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("detail"))) }.joinToString(" | ")
        }

    private fun timeQuery(): Long = measureTimeMillis {
        repeat(20) {
            sql.query("SELECT * FROM note WHERE created_at > ?", arrayOf<Any>(cutoff)).use { c -> while (c.moveToNext()) Unit }
        }
    } / 20

    @Test fun withAndWithoutIndex() {
        val withPlan = plan(); val withMs = timeQuery()
        sql.execSQL("DROP INDEX index_note_created_at")
        val withoutPlan = plan(); val withoutMs = timeQuery()
        sql.execSQL("CREATE INDEX IF NOT EXISTS `index_note_created_at` ON `note` (`created_at`)")

        println("Q21 WITH index:    $withPlan   ($withMs ms/query)")
        println("Q21 WITHOUT index: $withoutPlan   ($withoutMs ms/query)")
        assertTrue(withPlan, withPlan.contains("USING INDEX index_note_created_at"))
        assertTrue(withoutPlan, withoutPlan.startsWith("SCAN"))
    }
}
