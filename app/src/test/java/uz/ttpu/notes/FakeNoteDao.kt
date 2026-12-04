package uz.ttpu.notes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import uz.ttpu.notes.data.Note
import uz.ttpu.notes.data.NoteDao
import java.time.Instant

/** Q12/Q28: an in-memory NoteDao. Behaves like Room for what the ViewModel uses. */
class FakeNoteDao : NoteDao {
    val notes = MutableStateFlow<List<Note>>(emptyList())
    private var nextId = 1L

    private fun newest(list: List<Note>) = list.sortedByDescending { it.createdAt }

    override suspend fun insert(note: Note): Long {
        val id = if (note.id == 0L) nextId++ else note.id
        check(notes.value.none { it.id == id }) { "UNIQUE constraint failed: note.id" }
        notes.update { it + note.copy(id = id) }
        return id
    }

    override suspend fun insertAll(notes: List<Note>): List<Long> = notes.map { insert(it) }

    override suspend fun update(note: Note): Int {
        if (notes.value.none { it.id == note.id }) return 0
        notes.update { list -> list.map { if (it.id == note.id) note else it } }
        return 1
    }

    override suspend fun delete(note: Note): Int = deleteById(note.id)

    override suspend fun deleteById(id: Long): Int {
        val before = notes.value.size
        notes.update { list -> list.filterNot { it.id == id } }
        return before - notes.value.size
    }

    override suspend fun upsert(note: Note): Long =
        if (update(note) == 1) note.id else insert(note)

    override fun observeAll(): Flow<List<Note>> = notes.map(::newest)
    override suspend fun getAll(): List<Note> = newest(notes.value)
    override fun getAllBlocking(): List<Note> = newest(notes.value)
    override suspend fun getById(id: Long): Note? = notes.value.find { it.id == id }
    override fun search(q: String): Flow<List<Note>> =
        notes.map { list -> newest(list.filter { it.title.contains(q, ignoreCase = true) }) }
    override suspend fun count(): Int = notes.value.size
    override suspend fun createdAfter(after: Instant): List<Note> = newest(notes.value.filter { it.createdAt > after })
}
