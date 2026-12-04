package uz.ttpu.notes.ui.notebooks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.Notebook
import uz.ttpu.notes.data.NotebookDao
import uz.ttpu.notes.data.NotebookWithNotes

/** Q16: notebooks with their notes (one @Transaction query). */
class NotebooksViewModel(private val dao: NotebookDao) : ViewModel() {
    val notebooks: StateFlow<List<NotebookWithNotes>> =
        dao.observeWithNotes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun add(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { dao.insert(Notebook(name = name.trim())) }
    }

    /** CASCADE: deleting a notebook deletes its notes too. */
    fun delete(notebook: Notebook) {
        viewModelScope.launch { dao.delete(notebook) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                NotebooksViewModel(AppDatabase.getInstance(app).notebookDao())
            }
        }
    }
}

@Composable
fun NotebooksRoute(vm: NotebooksViewModel = viewModel(factory = NotebooksViewModel.Factory)) {
    val notebooks by vm.notebooks.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("New notebook") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { vm.add(name); name = "" }) { Text("Add") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notebooks, key = { it.notebook.id }) { item ->
                Card {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${item.notebook.name} (${item.notes.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (item.notebook.id != Notebook.INBOX_ID) {
                                IconButton(onClick = { vm.delete(item.notebook) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete notebook and its notes")
                                }
                            }
                        }
                        item.notes.forEach { Text("• ${it.title}") }
                    }
                }
            }
        }
    }
}
