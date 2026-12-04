package uz.ttpu.notes.data

import android.content.Context
import android.util.Log
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RenameColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import uz.ttpu.notes.BuildConfig
import java.util.concurrent.Executors

@Database(
    entities = [Notebook::class, Note::class, Tag::class, NoteTagCrossRef::class, Contact::class, UserEntity::class],
    version = 4,
    exportSchema = true,          // Q23: app/schemas/uz.ttpu.notes.data.AppDatabase/<version>.json
    autoMigrations = [AutoMigration(from = 2, to = 3, spec = AppDatabase.RenameBodyToContent::class)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun notebookDao(): NotebookDao
    abstract fun tagDao(): TagDao
    abstract fun contactDao(): ContactDao
    abstract fun userDao(): UserDao

    /** Q25: a rename is ambiguous (rename? or drop + add?), so the auto-migration needs this hint. */
    @RenameColumn(tableName = "note", fromColumnName = "body", toColumnName = "content")
    class RenameBodyToContent : AutoMigrationSpec

    companion object {
        const val NAME = "notes.db"

        /** Q8 experiment only. Set to true, press the debug button, set it back. NEVER in production. */
        private const val ALLOW_MAIN_THREAD_QUERIES = false

        /** Q25 experiment only: wipe the data instead of crashing when a migration is missing. Debug only. */
        private const val DESTRUCTIVE_FALLBACK_IN_DEBUG = false

        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_3_4)

        @Volatile private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(SeedInbox)
                .apply {
                    if (BuildConfig.DEBUG) {
                        // Q14: log every statement with its arguments (debug builds only).
                        setQueryCallback(
                            { sql, args -> Log.d("RoomSQL", "$sql  args=$args") },
                            Executors.newSingleThreadExecutor(),
                        )
                        if (DESTRUCTIVE_FALLBACK_IN_DEBUG) fallbackToDestructiveMigration(dropAllTables = true)
                    }
                    if (ALLOW_MAIN_THREAD_QUERIES) allowMainThreadQueries()
                }
                .build()
    }
}

/** Every note needs a notebook (FK), so a fresh database starts with "Inbox" (id 1). */
object SeedInbox : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT INTO notebook (id, name) VALUES (${Notebook.INBOX_ID}, 'Inbox')")
    }
}
