package uz.ttpu.notes.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.Instant

// ---------------------------------------------------------------------------------------------
// Q16: one notebook has many notes.
// ---------------------------------------------------------------------------------------------
@Entity(tableName = "notebook")
data class Notebook(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
) {
    companion object {
        /** Created by AppDatabase's onCreate callback, so a new note always has a parent. */
        const val INBOX_ID = 1L
    }
}

/** Q9: stored BY NAME ("HIGH"), never by ordinal. */
enum class Priority { LOW, NORMAL, HIGH }

/**
 * Q3 + Q16 + schema history (see NOTES.md, Q23–Q25):
 *  v1: id, title, body, created_at, pinned, notebookId, color
 *  v2: + priority TEXT NOT NULL DEFAULT 'NORMAL'        (MIGRATION_1_2, manual)
 *  v3: body -> content                                  (AutoMigration 2->3 + @RenameColumn)
 *  v4: color removed                                    (MIGRATION_3_4, manual table rebuild)
 */
@Entity(
    tableName = "note",
    foreignKeys = [
        ForeignKey(
            entity = Notebook::class,
            parentColumns = ["id"],
            childColumns = ["notebookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("created_at"), Index("notebookId")],
)
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    val pinned: Boolean = false,
    val notebookId: Long = Notebook.INBOX_ID,
    // The default must be declared here too, otherwise the schema after MIGRATION_1_2
    // (which has DEFAULT 'NORMAL') would not match the entity and validation would fail.
    @ColumnInfo(defaultValue = "'NORMAL'") val priority: Priority = Priority.NORMAL,
) {
    /** Q3: UI-only state. @Ignore -> no column. Declared in the body so Room uses the primary constructor. */
    @Ignore
    var isSelected: Boolean = false
}

// ---------------------------------------------------------------------------------------------
// Q20: many-to-many notes <-> tags.
// ---------------------------------------------------------------------------------------------
@Entity(tableName = "tag")
data class Tag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "note_tag",
    primaryKeys = ["noteId", "tagId"],
    foreignKeys = [
        ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Tag::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("noteId"), Index("tagId")],
)
data class NoteTagCrossRef(val noteId: Long, val tagId: Long)

// ---------------------------------------------------------------------------------------------
// Q10: @Embedded. Two Address objects need a prefix, otherwise both map to `street`/`city`.
// ---------------------------------------------------------------------------------------------
data class Address(val street: String, val city: String)

@Entity(tableName = "contact")
data class Contact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phones: List<String> = emptyList(),               // Q9: List<String> <-> JSON
    @Embedded val home: Address,                          // columns: street, city
    @Embedded(prefix = "work_") val work: Address,        // columns: work_street, work_city
)

// ---------------------------------------------------------------------------------------------
// Q29: offline cache for GitHub users.
// ---------------------------------------------------------------------------------------------
@Entity(tableName = "github_user")
data class UserEntity(
    @PrimaryKey val id: Long,
    val login: String,
    val avatarUrl: String?,
)

// ---------------------------------------------------------------------------------------------
// Relations: Room does not load these automatically, you ask for them in a @Transaction query.
// ---------------------------------------------------------------------------------------------
data class NotebookWithNotes(
    @Embedded val notebook: Notebook,
    @Relation(parentColumn = "id", entityColumn = "notebookId") val notes: List<Note>,
)

data class NoteWithTags(
    @Embedded val note: Note,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(NoteTagCrossRef::class, parentColumn = "noteId", entityColumn = "tagId"),
    )
    val tags: List<Tag>,
)

data class TagWithNotes(
    @Embedded val tag: Tag,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(NoteTagCrossRef::class, parentColumn = "tagId", entityColumn = "noteId"),
    )
    val notes: List<Note>,
)
