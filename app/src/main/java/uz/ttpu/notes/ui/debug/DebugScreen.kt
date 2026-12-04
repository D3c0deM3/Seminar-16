package uz.ttpu.notes.ui.debug

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.Note
import uz.ttpu.notes.data.NoteTagCrossRef
import uz.ttpu.notes.data.Notebook
import uz.ttpu.notes.data.Tag
import uz.ttpu.notes.data.github.GitHubUserRepository
import uz.ttpu.notes.data.github.createGitHubApi
import java.time.Instant
import kotlin.system.measureTimeMillis

/**
 * Experiments from the worksheet that need a button. Debug tool only: it talks to the database
 * directly, which a real screen must not do.
 */
@Composable
fun DebugScreen() {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val github = remember { GitHubUserRepository(createGitHubApi(), db) }
    val scope = rememberCoroutineScope()
    var output by remember { mutableStateOf("Tap a button.") }
    val notesWithTags by db.tagDao().observeNotesWithTags().collectAsState(emptyList())
    val tagsWithNotes by db.tagDao().observeTagsWithNotes().collectAsState(emptyList())
    val cachedUsers by github.users.collectAsState(emptyList())

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Q8: a blocking DAO call from onClick = on the main thread.
        OutlinedButton(onClick = {
            output = try {
                "Q8: ${db.noteDao().getAllBlocking().size} notes (allowMainThreadQueries is on)"
            } catch (e: IllegalStateException) {
                Log.e("Q8", "blocking call on main thread", e)
                "Q8: ${e::class.java.name}: ${e.message}"
            }
        }) { Text("Q8: getAllBlocking() on the main thread") }

        // Q8, part 3: the suspend version is fine from a main-thread coroutine.
        OutlinedButton(onClick = {
            scope.launch {
                val name = Thread.currentThread().name
                val count = db.noteDao().getAll().size
                output = "Q8: suspend getAll() from $name -> $count notes, no exception"
            }
        }) { Text("Q8: suspend getAll() from a coroutine") }

        // Q6: LIKE and Cyrillic.
        OutlinedButton(onClick = {
            scope.launch {
                val dao = db.noteDao()
                listOf("Salom", "Привет").forEach { dao.insert(Note(title = it, createdAt = Instant.now())) }
                val lines = listOf("Salom", "salom", "SALOM", "Привет", "привет", "ПРИВЕТ").map { q ->
                    "LIKE '%$q%' -> ${dao.search(q).first().map { it.title }}"
                }
                output = "Q6:\n" + lines.joinToString("\n")
            }
        }) { Text("Q6: insert Salom/Привет and search") }

        // Q19: REPLACE vs @Upsert on a parent with CASCADE children.
        OutlinedButton(onClick = {
            scope.launch {
                val nbDao = db.notebookDao()
                val id = nbDao.insert(Notebook(name = "Q19"))
                repeat(3) { db.noteDao().insert(Note(title = "child $it", createdAt = Instant.now(), notebookId = id)) }
                val before = nbDao.countNotes(id)
                nbDao.insertReplace(Notebook(id = id, name = "Q19 (replaced)"))
                val afterReplace = nbDao.countNotes(id)
                repeat(3) { db.noteDao().insert(Note(title = "child $it", createdAt = Instant.now(), notebookId = id)) }
                nbDao.upsert(Notebook(id = id, name = "Q19 (upserted)"))
                val afterUpsert = nbDao.countNotes(id)
                output = "Q19: before=$before, after REPLACE=$afterReplace, after re-adding 3 + @Upsert=$afterUpsert"
            }
        }) { Text("Q19: REPLACE vs @Upsert") }

        // Q20: many-to-many.
        OutlinedButton(onClick = {
            scope.launch {
                val n1 = db.noteDao().insert(Note(title = "Shopping", createdAt = Instant.now()))
                val n2 = db.noteDao().insert(Note(title = "Lecture 21", createdAt = Instant.now()))
                val (t1, t2, t3) = listOf("home", "urgent", "study").map { db.tagDao().insert(Tag(name = it)) }
                listOf(n1 to t1, n1 to t2, n2 to t2, n2 to t3).forEach { (n, t) -> db.tagDao().addTagToNote(NoteTagCrossRef(n, t)) }
                output = "Q20: added 2 notes, 3 tags, 4 links (see the lists below)"
            }
        }) { Text("Q20: insert notes + tags") }

        // Q21: 50,000 rows, then time the query (EXPLAIN QUERY PLAN: run it in Database Inspector).
        OutlinedButton(onClick = {
            scope.launch {
                output = "Q21: seeding…"
                val start = Instant.parse("2020-01-01T00:00:00Z")
                val ms = measureTimeMillis {
                    db.withTransaction {
                        (0 until 50_000).chunked(1_000).forEach { chunk ->
                            db.noteDao().insertAll(chunk.map { i ->
                                Note(title = "Seed $i", createdAt = start.plusSeconds(i * 60L))
                            })
                        }
                    }
                }
                var found = 0
                val queryMs = measureTimeMillis { found = db.noteDao().createdAfter(start.plusSeconds(49_000 * 60L)).size }
                output = "Q21: seeded 50,000 in $ms ms; created_at > ? returned $found rows in $queryMs ms"
            }
        }) { Text("Q21: seed 50,000 notes") }

        // Q29: offline-first.
        OutlinedButton(onClick = {
            scope.launch {
                output = github.refresh().fold(
                    onSuccess = { "Q29: refreshed $it users from GitHub" },
                    onFailure = { "Q29: refresh failed (${it::class.java.simpleName}), showing the cache" },
                )
            }
        }) { Text("Q29: refresh GitHub users") }

        Text(output, style = MaterialTheme.typography.bodyMedium)

        Text("Tags of each note", style = MaterialTheme.typography.titleMedium)
        notesWithTags.filter { it.tags.isNotEmpty() }.forEach { Text("${it.note.title}: ${it.tags.joinToString { t -> t.name }}") }
        Text("Notes of each tag", style = MaterialTheme.typography.titleMedium)
        tagsWithNotes.forEach { Text("#${it.tag.name}: ${it.notes.joinToString { n -> n.title }}") }
        Text("Cached GitHub users (Room)", style = MaterialTheme.typography.titleMedium)
        cachedUsers.forEach { Text("${it.id} ${it.login}") }
    }
}
