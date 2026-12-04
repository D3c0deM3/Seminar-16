package uz.ttpu.notes.data

import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Q28: the ViewModel talks to this, not to Room. Tests pass a FakeNoteDao. */
class NoteRepository(private val dao: NoteDao) {
    fun observeAll(): Flow<List<Note>> = dao.observeAll()
    fun search(query: String): Flow<List<Note>> = dao.search(query)

    suspend fun add(title: String, content: String, notebookId: Long, createdAt: Instant): Long =
        dao.insert(Note(title = title, content = content, createdAt = createdAt, notebookId = notebookId))

    suspend fun delete(id: Long): Int = dao.deleteById(id)

    suspend fun togglePinned(id: Long) {
        val note = dao.getById(id) ?: return
        dao.update(note.copy(pinned = !note.pinned))
    }
}
