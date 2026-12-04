package uz.ttpu.notes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import uz.ttpu.notes.ui.debug.DebugScreen
import uz.ttpu.notes.ui.notebooks.NotebooksRoute
import uz.ttpu.notes.ui.notes.NoteRoute
import uz.ttpu.notes.ui.theme.NotesTheme

private enum class Tab(val label: String, val icon: ImageVector) {
    Notes("Notes", Icons.Default.Edit),
    Notebooks("Notebooks", Icons.AutoMirrored.Filled.List),
    Debug("Debug", Icons.Default.Build),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NotesTheme {
                var selected by rememberSaveable { mutableIntStateOf(0) }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            Tab.entries.forEachIndexed { index, tab ->
                                NavigationBarItem(
                                    selected = index == selected,
                                    onClick = { selected = index },
                                    icon = { Icon(tab.icon, contentDescription = null) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(Modifier.padding(innerPadding)) {
                        when (Tab.entries[selected]) {
                            Tab.Notes -> NoteRoute()
                            Tab.Notebooks -> NotebooksRoute()
                            Tab.Debug -> DebugScreen()
                        }
                    }
                }
            }
        }
    }
}
