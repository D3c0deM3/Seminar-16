package uz.ttpu.notes.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface NoteDao {
    // ---- Q4: writes and what they return ----
    /** New row id. Duplicate primary key (default ABORT) -> SQLiteConstraintException. */
    @Insert suspend fun insert(note: Note): Long
    @Insert suspend fun insertAll(notes: List<Note>): List<Long>
    /** Rows changed: 0 if no row has that id (no exception). */
    @Update suspend fun update(note: Note): Int
    /** Rows deleted: 0 if no row has that id. */
    @Delete suspend fun delete(note: Note): Int
    @Query("DELETE FROM note WHERE id = :id") suspend fun deleteById(id: Long): Int
    /** Q19/Q26: UPDATE if the id exists, INSERT otherwise (never deletes first). */
    @Upsert suspend fun upsert(note: Note): Long

    // ---- Q6/Q7: reads ----
    @Query("SELECT * FROM note ORDER BY created_at DESC") fun observeAll(): Flow<List<Note>>
    @Query("SELECT * FROM note ORDER BY created_at DESC") suspend fun getAll(): List<Note>
    /** Q8: NOT suspend and NOT Flow -> runs on the caller's thread; main thread -> IllegalStateException. */
    @Query("SELECT * FROM note ORDER BY created_at DESC") fun getAllBlocking(): List<Note>
    @Query("SELECT * FROM note WHERE id = :id") suspend fun getById(id: Long): Note?
    @Query("SELECT * FROM note WHERE title LIKE '%' || :q || '%' ORDER BY created_at DESC")
    fun search(q: String): Flow<List<Note>>
    @Query("SELECT COUNT(*) FROM note") suspend fun count(): Int
    @Query("SELECT * FROM note WHERE created_at > :after ORDER BY created_at DESC")
    suspend fun createdAfter(after: Instant): List<Note>
}

@Dao
interface NotebookDao {
    @Insert suspend fun insert(notebook: Notebook): Long
    /** Q19: REPLACE = DELETE the old row + INSERT -> CASCADE deletes its notes! */
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertReplace(notebook: Notebook): Long
    @Upsert suspend fun upsert(notebook: Notebook): Long
    @Delete suspend fun delete(notebook: Notebook): Int
    @Query("SELECT * FROM notebook ORDER BY id") fun observeAll(): Flow<List<Notebook>>

    /** Q16: two queries (notebooks, then their notes) -> @Transaction makes them one consistent read. */
    @Transaction
    @Query("SELECT * FROM notebook ORDER BY id")
    fun observeWithNotes(): Flow<List<NotebookWithNotes>>

    @Query("SELECT COUNT(*) FROM note WHERE notebookId = :notebookId") suspend fun countNotes(notebookId: Long): Int
}

@Dao
interface TagDao {
    @Insert suspend fun insert(tag: Tag): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addTagToNote(ref: NoteTagCrossRef)
    @Delete suspend fun removeTagFromNote(ref: NoteTagCrossRef)

    @Transaction @Query("SELECT * FROM note ORDER BY id") fun observeNotesWithTags(): Flow<List<NoteWithTags>>
    @Transaction @Query("SELECT * FROM tag ORDER BY name") fun observeTagsWithNotes(): Flow<List<TagWithNotes>>
    @Transaction @Query("SELECT * FROM note WHERE id = :noteId") suspend fun tagsOf(noteId: Long): NoteWithTags?
    @Transaction @Query("SELECT * FROM tag WHERE id = :tagId") suspend fun notesOf(tagId: Long): TagWithNotes?
}

@Dao
interface ContactDao {
    @Insert suspend fun insert(contact: Contact): Long
    @Query("SELECT * FROM contact") suspend fun getAll(): List<Contact>
}

@Dao
interface UserDao {
    @Query("SELECT * FROM github_user ORDER BY id") fun observeAll(): Flow<List<UserEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(users: List<UserEntity>)
    @Query("DELETE FROM github_user") suspend fun deleteAll()
}
