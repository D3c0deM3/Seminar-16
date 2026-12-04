package uz.ttpu.notes.ui.notes

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import uz.ttpu.notes.ui.theme.NotesTheme

@Composable
fun NoteRoute(
    // Q11, step 1 (the wrong way, try it once): a new object on every recreation:
    //     val vm = remember { NoteViewModel(NoteRepository(AppDatabase.getInstance(context).noteDao())) }
    // Rotation -> the Activity is recreated -> a NEW hashCode in Logcat (and the state is lost).
    // Q11, step 2 (the right way): the factory + viewModel() -> the SAME hashCode after rotation.
    vm: NoteViewModel = viewModel(factory = NoteViewModel.Factory),
) {
    LaunchedEffect(vm) { Log.d("Q11", "NoteViewModel hashCode = ${vm.hashCode()}") }

    val state by vm.uiState.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val sortOrder by vm.sortOrder.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()

    NoteScreen(
        state = state,
        query = query,
        sortOrder = sortOrder,
        error = error,
        onQueryChange = vm::onQueryChange,
        onSortOrderChange = vm::onSortOrderChange,
        onAdd = { title -> vm.addNote(title) },
        onDelete = vm::delete,
        onTogglePinned = vm::togglePinned,
    )
}

/** Q12: stateless. It reads state and calls lambdas: it doesn't know Room exists. */
@Composable
fun NoteScreen(
    state: NotesUiState,
    query: String,
    sortOrder: SortOrder,
    error: String?,
    onQueryChange: (String) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onAdd: (String) -> Boolean,
    onDelete: (Long) -> Unit,
    onTogglePinned: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by rememberSaveable { mutableStateOf("") }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text("Search titles") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SortOrder.all.forEach { order ->
                FilterChip(
                    selected = order == sortOrder,
                    onClick = { onSortOrderChange(order) },
                    label = { Text(order.label) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("New note title") },
                isError = error != null,
                supportingText = if (error != null) { { Text(error) } } else null,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { if (onAdd(title)) title = "" }) { Text("Add") }
        }

        when (state) {
            NotesUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            is NotesUiState.Loaded ->
                if (state.notes.isEmpty()) {
                    Text("No notes yet", style = MaterialTheme.typography.bodyLarge)
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(state.notes, key = { it.id }) { note ->
                            ListItem(
                                headlineContent = { Text(note.title) },
                                supportingContent = {
                                    Text(if (note.preview.isBlank()) note.dateText else "${note.preview} · ${note.dateText}")
                                },
                                leadingContent = {
                                    IconButton(onClick = { onTogglePinned(note.id) }) {
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = if (note.pinned) "Unpin" else "Pin",
                                            tint = if (note.pinned) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                        )
                                    }
                                },
                                trailingContent = {
                                    IconButton(onClick = { onDelete(note.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                                    }
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NoteScreenPreview() = NotesTheme {
    NoteScreen(
        state = NotesUiState.Loaded(
            listOf(
                NoteUi(1, "Salom", "Birinchi eslatma", "4 Dec 2026, 10:00", pinned = true),
                NoteUi(2, "Привет", "", "3 Dec 2026, 09:12", pinned = false),
            )
        ),
        query = "", sortOrder = SortOrder.PinnedFirst, error = null,
        onQueryChange = {}, onSortOrderChange = {}, onAdd = { true }, onDelete = {}, onTogglePinned = {},
    )
}
