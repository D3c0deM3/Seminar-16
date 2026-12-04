package uz.ttpu.notes.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.Note
import uz.ttpu.notes.data.NoteRepository
import uz.ttpu.notes.data.Notebook
import java.time.Instant

sealed interface NotesUiState {
    data object Loading : NotesUiState
    data class Loaded(val notes: List<NoteUi>) : NotesUiState
}

/** Q12: validation is plain Kotlin, so it is tested without Android. */
sealed interface TitleValidation {
    data class Valid(val title: String) : TitleValidation
    data class Invalid(val message: String) : TitleValidation
}

const val MAX_TITLE_LENGTH = 100

fun validateTitle(raw: String): TitleValidation {
    val title = raw.trim()
    return when {
        title.isEmpty() -> TitleValidation.Invalid("Title can't be empty")
        title.length > MAX_TITLE_LENGTH -> TitleValidation.Invalid("Title is too long (${title.length}/$MAX_TITLE_LENGTH)")
        else -> TitleValidation.Valid(title)
    }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NoteViewModel(
    private val repository: NoteRepository,
    private val clock: () -> Instant = { Instant.now() },
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _sortOrder = MutableStateFlow<SortOrder>(SortOrder.ByDate)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * Q14: text -> debounce(300) -> flatMapLatest { search } -> stateIn.
     *   - debounce: wait until typing pauses for 300 ms (0 ms for an empty box, so the first load isn't delayed)
     *   - flatMapLatest: a new query cancels the previous query's Flow
     * Q15: combine with the sort order and map to NoteUi.
     * Q13: stateIn(scope, WhileSubscribed(5_000), initial).
     */
    val uiState: StateFlow<NotesUiState> =
        combine(
            _query
                .debounce { if (it.isBlank()) 0L else 300L }
                .map { it.trim() }
                .distinctUntilChanged()
                .flatMapLatest { q -> if (q.isEmpty()) repository.observeAll() else repository.search(q) },
            _sortOrder,
        ) { notes: List<Note>, order: SortOrder ->
            NotesUiState.Loaded(sortNotes(notes, order).map { it.toUi() })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState.Loading)

    fun onQueryChange(query: String) { _query.value = query }

    fun onSortOrderChange(order: SortOrder) { _sortOrder.value = order }

    /** Returns true if the note was accepted (so the screen can clear the input). */
    fun addNote(title: String, content: String = "", notebookId: Long = Notebook.INBOX_ID): Boolean =
        when (val result = validateTitle(title)) {
            is TitleValidation.Invalid -> {
                _error.value = result.message
                false
            }
            is TitleValidation.Valid -> {
                _error.value = null
                viewModelScope.launch { repository.add(result.title, content.trim(), notebookId, clock()) }
                true
            }
        }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun togglePinned(id: Long) {
        viewModelScope.launch { repository.togglePinned(id) }
    }

    companion object {
        /**
         * Q11: the default factory can only call a no-argument constructor, so this tells it how
         * to build NoteViewModel(dao). viewModel(factory = Factory) then gives back THE SAME
         * instance after a rotation (it lives in the ViewModelStore, not in the composition).
         */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                NoteViewModel(NoteRepository(AppDatabase.getInstance(app).noteDao()))
            }
        }
    }
}
