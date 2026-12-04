package uz.ttpu.notes.ui.notes

import uz.ttpu.notes.data.Note
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Q15: the composable only ever sees this, never the Room entity. */
data class NoteUi(
    val id: Long,
    val title: String,
    val preview: String,
    val dateText: String,
    val pinned: Boolean,
)

private val dateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault())

fun Note.toUi(): NoteUi = NoteUi(
    id = id,
    title = title,
    preview = content.lineSequence().firstOrNull().orEmpty().take(60),
    dateText = dateFormatter.format(createdAt),
    pinned = pinned,
)

/** Q15: ordering is a UI concern, so it lives here and not in four DAO functions. */
sealed interface SortOrder {
    val label: String

    data object ByDate : SortOrder { override val label = "Newest" }
    data object ByTitle : SortOrder { override val label = "Title" }
    data object PinnedFirst : SortOrder { override val label = "Pinned first" }

    companion object {
        val all = listOf(ByDate, ByTitle, PinnedFirst)
    }
}

/** Pure function: easy to unit test. Ties are always broken (date, then id), so the order is stable. */
fun sortNotes(notes: List<Note>, order: SortOrder): List<Note> = when (order) {
    SortOrder.ByDate -> notes.sortedWith(
        compareByDescending<Note> { it.createdAt }.thenBy { it.id }
    )
    SortOrder.ByTitle -> notes.sortedWith(
        compareBy<Note, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
            .thenByDescending { it.createdAt }
            .thenBy { it.id }
    )
    SortOrder.PinnedFirst -> notes.sortedWith(
        compareByDescending<Note> { it.pinned }.thenByDescending { it.createdAt }.thenBy { it.id }
    )
}
