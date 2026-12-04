package uz.ttpu.notes

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertFailsWith

// Q18: the app uses CASCADE, so RESTRICT is tested on a tiny test-only database.
@Entity(tableName = "folder")
data class Folder(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(
    tableName = "doc",
    foreignKeys = [ForeignKey(Folder::class, ["id"], ["folderId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("folderId")],
)
data class Doc(@PrimaryKey(autoGenerate = true) val id: Long = 0, val folderId: Long)

@Dao
interface RestrictDao {
    @Insert suspend fun insert(folder: Folder): Long
    @Insert suspend fun insert(doc: Doc): Long
    @Delete suspend fun delete(folder: Folder): Int
}

@Database(entities = [Folder::class, Doc::class], version = 1, exportSchema = false)
abstract class RestrictDb : RoomDatabase() {
    abstract fun dao(): RestrictDao
}

@RunWith(AndroidJUnit4::class)
class RestrictTest {
    private lateinit var db: RestrictDb

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), RestrictDb::class.java).build()
    }

    @After fun tearDown() = db.close()

    @Test fun deletingParentWithChildren_fails() = runTest {
        val folderId = db.dao().insert(Folder(name = "Work"))
        db.dao().insert(Doc(folderId = folderId))
        val e = assertFailsWith<SQLiteConstraintException> { db.dao().delete(Folder(folderId, "Work")) }
        println("Q18 RESTRICT: ${e::class.java.name}: ${e.message}")
    }

    @Test fun deletingParentWithoutChildren_works() = runTest {
        val folderId = db.dao().insert(Folder(name = "Empty"))
        db.dao().delete(Folder(folderId, "Empty"))
    }
}
