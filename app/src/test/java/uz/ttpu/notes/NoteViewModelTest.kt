package uz.ttpu.notes

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.ttpu.notes.data.Note
import uz.ttpu.notes.data.NoteRepository
import uz.ttpu.notes.ui.notes.NoteViewModel
import uz.ttpu.notes.ui.notes.NotesUiState
import uz.ttpu.notes.ui.notes.SortOrder
import java.time.Instant

/** Q12 + Q28: JVM only (./gradlew test), no device, no Room. */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModelTest {

    private lateinit var dao: FakeNoteDao
    private lateinit var vm: NoteViewModel
    private var clock = Instant.parse("2026-12-04T10:00:00Z")

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())    // viewModelScope runs on virtual time
        dao = FakeNoteDao()
        vm = NoteViewModel(NoteRepository(dao), clock = { clock.also { clock = clock.plusSeconds(60) } })
    }

    @After fun tearDown() = Dispatchers.resetMain()

    /** WhileSubscribed only runs the upstream while someone collects, like the screen does. */
    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    private fun titles() = (vm.uiState.value as NotesUiState.Loaded).notes.map { it.title }

    // ---- loading ----
    @Test fun startsLoading_thenLoadedEmpty() = runTest {
        assertEquals(NotesUiState.Loading, vm.uiState.value)
        subscribe()
        advanceUntilIdle()
        assertEquals(NotesUiState.Loaded(emptyList()), vm.uiState.value)
    }

    @Test fun showsExistingNotesNewestFirst() = runTest {
        dao.insert(Note(title = "old", createdAt = Instant.parse("2026-01-01T00:00:00Z")))
        dao.insert(Note(title = "new", createdAt = Instant.parse("2026-06-01T00:00:00Z")))
        subscribe(); advanceUntilIdle()
        assertEquals(listOf("new", "old"), titles())
    }

    // ---- adding + the three validation rules ----
    @Test fun add_validTitle_isStoredAndShown() = runTest {
        subscribe()
        assertTrue(vm.addNote("Buy milk"))
        advanceUntilIdle()
        assertEquals(listOf("Buy milk"), titles())
        assertNull(vm.error.value)
    }

    @Test fun add_blankTitle_isRejected() = runTest {
        assertFalse(vm.addNote("   "))
        assertFalse(vm.addNote(""))
        advanceUntilIdle()
        assertTrue(dao.notes.value.isEmpty())
        assertNotNull(vm.error.value)
    }

    @Test fun add_titleIsTrimmed() = runTest {
        vm.addNote("   Salom  ")
        advanceUntilIdle()
        assertEquals("Salom", dao.notes.value.single().title)
    }

    @Test fun add_maxLength100() = runTest {
        assertTrue(vm.addNote("a".repeat(100)))
        assertFalse(vm.addNote("a".repeat(101)))
        assertTrue(vm.addNote("  " + "b".repeat(100) + "  "))   // 100 after trimming -> OK
        advanceUntilIdle()
        assertEquals(2, dao.notes.value.size)
    }

    @Test fun validAddClearsPreviousError() = runTest {
        vm.addNote("")
        assertNotNull(vm.error.value)
        vm.addNote("ok")
        assertNull(vm.error.value)
    }

    // ---- deleting ----
    @Test fun delete_removesNote() = runTest {
        val id = dao.insert(Note(title = "temp", createdAt = clock))
        subscribe(); advanceUntilIdle()
        vm.delete(id)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), titles())
    }

    // ---- search with debounce (Q14) and sort (Q15) ----
    @Test fun search_waitsForDebounce() = runTest {
        listOf("Salom", "Hello", "salom dunyo").forEach { vm.addNote(it) }
        subscribe(); advanceUntilIdle()

        vm.onQueryChange("sal")
        advanceTimeBy(299)
        assertEquals(3, titles().size)               // still the old list: 300 ms haven't passed
        advanceTimeBy(2); advanceUntilIdle()
        assertEquals(setOf("Salom", "salom dunyo"), titles().toSet())
    }

    @Test fun sortOrderChangesTheList() = runTest {
        listOf("b", "a", "c").forEach { vm.addNote(it) }
        subscribe(); advanceUntilIdle()
        vm.onSortOrderChange(SortOrder.ByTitle); advanceUntilIdle()
        assertEquals(listOf("a", "b", "c"), titles())
    }
}
