package uz.ttpu.notes.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Q24: v1 -> v2, add a column with a default. Existing rows get 'NORMAL'. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `note` ADD COLUMN `priority` TEXT NOT NULL DEFAULT 'NORMAL'")
    }
}

// v2 -> v3 (rename body -> content) is an @AutoMigration, see AppDatabase.RenameBodyToContent.

/**
 * Q25: v3 -> v4, remove the `color` column. Done the safe way that works on every SQLite version:
 * create the new table, copy, drop the old one, rename. Room runs migrations BEFORE it turns
 * foreign keys on, so dropping `note` doesn't cascade into `note_tag`; the check at the end
 * makes sure no reference was broken.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `_new_note` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`content` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, " +
                "`pinned` INTEGER NOT NULL, " +
                "`notebookId` INTEGER NOT NULL, " +
                "`priority` TEXT NOT NULL DEFAULT 'NORMAL', " +
                "FOREIGN KEY(`notebookId`) REFERENCES `notebook`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "INSERT INTO `_new_note` (`id`, `title`, `content`, `created_at`, `pinned`, `notebookId`, `priority`) " +
                "SELECT `id`, `title`, `content`, `created_at`, `pinned`, `notebookId`, `priority` FROM `note`"
        )
        db.execSQL("DROP TABLE `note`")
        db.execSQL("ALTER TABLE `_new_note` RENAME TO `note`")
        // Indices were dropped with the old table: recreate them with Room's names.
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_created_at` ON `note` (`created_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_notebookId` ON `note` (`notebookId`)")
        db.query("PRAGMA foreign_key_check(`note`)").use { cursor ->
            check(!cursor.moveToFirst()) { "MIGRATION_3_4 broke a foreign key" }
        }
    }
}
