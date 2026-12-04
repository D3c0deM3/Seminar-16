package uz.ttpu.notes

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.ttpu.notes.data.Note
import uz.ttpu.notes.ui.notes.SortOrder
import uz.ttpu.notes.ui.notes.sortNotes
import java.time.Instant

/** Q15: three orderings, five notes, two with the same title. */
class SortNotesTest {
    private fun note(id: Long, title: String, day: Long, pinned: Boolean = false) =
        Note(id = id, title = title, createdAt = Instant.parse("2026-12-01T00:00:00Z").plusSeconds(day * 86_400), pinned = pinned)

    private val notes = listOf(
        note(1, "Milk", day = 1),
        note(2, "apple", day = 4),
        note(3, "Zebra", day = 2, pinned = true),
        note(4, "Milk", day = 5),             // same title as #1, newer
        note(5, "Banana", day = 3, pinned = true),
    )

    @Test fun byDate_newestFirst() =
        assertEquals(listOf(4L, 2, 5, 3, 1), sortNotes(notes, SortOrder.ByDate).map { it.id })

    @Test fun byTitle_caseInsensitive_sameTitleNewestFirst() =
        assertEquals(listOf(2L, 5, 4, 1, 3), sortNotes(notes, SortOrder.ByTitle).map { it.id })

    @Test fun pinnedFirst_thenNewest() =
        assertEquals(listOf(5L, 3, 4, 2, 1), sortNotes(notes, SortOrder.PinnedFirst).map { it.id })

    @Test fun inputOrderDoesNotMatter() =
        SortOrder.all.forEach { order ->
            assertEquals(sortNotes(notes, order), sortNotes(notes.reversed(), order))
        }
}
