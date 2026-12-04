# NOTES — Room practice questions (Lecture 21)

> **How to read this file.** The project was written without a build machine (no JDK), so it has not
> been compiled or run yet. Each hands-on answer has the code (file named in it) and the **expected**
> result according to the Room/SQLite docs. Lines marked **✎ fill in** need what *you* see on your emulator
> (a screenshot, an exact error, a timing). Theoretical answers are based on the Room documentation; check
> slide numbers against Lecture 21.

---

## Section 1 — Entities, DAOs & the Database

### Q1 (theory)
Room's three building blocks:
- **Entity** (`@Entity`): a Kotlin class, which becomes a **table**. Each property is a column.
- **DAO** (`@Dao`): an interface with the **queries and writes**. Room generates the implementation.
- **Database** (`@Database`, extends `RoomDatabase`): the **access point**. It lists the entities and the version, and gives out the DAOs.

What Room checks or generates that raw `SQLiteOpenHelper` leaves to run time:
1. **SQL in `@Query` is checked at compile time**: table names, column names, syntax, and parameters such as `:id`.
2. **Mapping**: Room generates the cursor-to-object and object-to-ContentValues code, and checks that the query's columns fit the return type.
3. **Schema**: it generates `CREATE TABLE`/indices/foreign keys, and validates the schema after every migration.
4. **Threading**: it refuses main-thread queries. It supports `suspend` and `Flow`/`LiveData`, so the UI updates on writes.
5. **Versioning**: it detects a schema change without a migration (identity hash), and supports exported schemas, auto-migrations and testing helpers.

"Verified at compile time" means a typo like `SELECT * FROM note WHERE titel = :t` **fails the build**
("no such column: titel"). It doesn't crash the app on a user's phone.

### Q2 (hands-on): KSP setup and generated code
Setup: `gradle/libs.versions.toml` (`room-runtime`, `room-ktx`, `room-compiler`, plugin `ksp`) and
`app/build.gradle.kts` → `ksp(libs.room.compiler)`. There is **no kapt** anywhere.
After a build, look in `app/build/generated/ksp/debug/kotlin/uz/ttpu/notes/data/` for `NoteDao_Impl.kt` and `AppDatabase_Impl.kt`.

Expected shape of the generated `insert` (✎ paste the exact one from your build):
```kotlin
// adapter created once:
override fun createQuery(): String =
    "INSERT OR ABORT INTO `note` (`id`,`title`,`content`,`created_at`,`pinned`,`notebookId`,`priority`) VALUES (nullif(?, 0),?,?,?,?,?,?)"
// the DAO method:
override suspend fun insert(note: Note): Long = performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfNote.insertAndReturnId(_connection, note)
}
```
(`nullif(?, 0)`: an id of 0 becomes NULL, so SQLite generates the id. That is what `autoGenerate = true` means.)

**Why KSP over KAPT:** KAPT first generates Java *stubs* of all your Kotlin code and runs Java annotation
processors on them. That is slow, and it loses Kotlin information such as nullability and default values.
KSP reads Kotlin symbols directly, so builds are roughly 2× faster and it can generate Kotlin code. KAPT is in maintenance mode.

### Q3 (hands-on): the Note entity
See `data/Entities.kt`:
- `@PrimaryKey(autoGenerate = true) id`
- `@ColumnInfo(name = "created_at")`
- `@Ignore var isSelected` (declared in the class body)
- `indices = [Index("created_at"), Index("notebookId")]`

Database Inspector should show the table `note` with columns `id, title, content, created_at, pinned, notebookId, priority`,
index `index_note_created_at`, and **no `isSelected` column**.
✎ Screenshot: `![Database Inspector](docs/q03-inspector.png)`

### Q4 (hands-on): DAO return values
`NoteDao` in `data/Daos.kt`. The test is `NoteDaoTest.q4_returnValues`, and it prints:
`insert=1 insertAll=[2, 3] update=1 updateMissing=0 delete=1 deleteMissing=0`
- `@Insert`: the **new row id** (`Long`) / a list of ids.
- `@Update` / `@Delete`: the **number of rows** changed or deleted.
- **Missing row:** `update`/`delete` return **0**. There is no exception.
- **Duplicate primary key** with the default strategy (`ABORT`): `android.database.sqlite.SQLiteConstraintException:
  UNIQUE constraint failed: note.id (code 1555 SQLITE_CONSTRAINT_PRIMARYKEY)` (test `q4_duplicatePrimaryKey_throws`).

### Q5 (hands-on): three compile errors
Try each one, build, then undo it. These are the expected Room messages (✎ copy yours):
1. `@Query("SELECT titel FROM note")` →
   `There is a problem with the query: [SQLITE_ERROR] SQL error or missing database (no such column: titel)`
   **Fix pointer:** "no such column: **titel**" names the wrong column.
2. `@Query("SELECT COUNT(*) FROM note") suspend fun count(): Note` →
   `The columns returned by the query does not have the fields [id,title,content,createdAt,pinned,notebookId,priority] in uz.ttpu.notes.data.Note even though they are annotated as non-null or primitive. Columns returned by the query: [COUNT(*)]`
   **Fix pointer:** "Columns returned by the query: [COUNT(*)]". The query gives one number, so the return type must be `Int`.
3. `val uuid: java.util.UUID` in `Note` →
   `Cannot figure out how to save this field into database. You can consider adding a type converter for it.`
   **Fix pointer:** "adding a **type converter**". Add a `UUID ↔ String` converter to `Converters`.

---

## Section 2 — Queries, Threads & Type Converters

### Q6 (hands-on): queries and Cyrillic
Queries are in `NoteDao`:
- `observeAll` (`ORDER BY created_at DESC`)
- `getById`
- `search` (`LIKE '%' || :q || '%'`)
- `count` (`COUNT(*)`)
- `createdAfter`

The test is `NoteDaoTest.search_likeAndCyrillic`, and the debug tab has a button for it.
- **Latin:** `LIKE` is **case-insensitive**, so `salom` finds `Salom`.
- **Cyrillic:** `LIKE` is **case-sensitive**, so `привет` does **not** find `Привет`. SQLite's built-in `LIKE` only folds case for ASCII letters (A–Z).

**What to do:**
- Store a normalized copy (`title_search = title.lowercase()`, computed in Kotlin, which knows Unicode) and search it with `q.lowercase()`.
- Or use an **FTS4/FTS5** table with the `unicode61` tokenizer, which folds case for Cyrillic too.

### Q7 (theory)
| Function | Thread Room uses | Callable from main? | If you break the rule |
|---|---|---|---|
| `suspend fun getAll(): List<Note>` | Room's background query executor; the coroutine suspends | **Yes** | — |
| `fun observeAll(): Flow<List<Note>>` | the query runs on Room's executor at every emission | **Yes** (collect anywhere) | — |
| `fun getAllBlocking(): List<Note>` | **the caller's** thread | **No** | `IllegalStateException: Cannot access database on the main thread since it may potentially lock the UI for a long period of time.` |
| `fun count(): LiveData<Int>` | Room's executor; values are delivered on main | **Yes** (observe on main) | — |

`Flow`/`LiveData` need no `suspend`: calling the function **only creates** a cold stream and runs nothing.
The query runs later, when someone collects or observes it, on Room's thread.
Room re-notifies after every write because of its **InvalidationTracker**. Room installs triggers on each observed table that record
"table X changed". After a write transaction ends, Room checks which tables changed and re-runs the queries that read
those tables. That is also why a write to a *different* table doesn't re-emit (Q27).

### Q8 (hands-on): proving the main-thread rule
- **Debug tab → "Q8: getAllBlocking() on the main thread"**: `java.lang.IllegalStateException: Cannot access database on the main thread since it may potentially lock the UI for a long period of time.`
  The test `NoteDaoTest.q8_blockingCallOnMainThread_throws` checks the same thing.
- Set `ALLOW_MAIN_THREAD_QUERIES = true` in `AppDatabase` and tap again: it works.
  - **Why the option exists:** tests and quick prototypes, where blocking a thread doesn't matter.
  - **Why never in production:** a query can take hundreds of milliseconds on a big table or a slow flash chip. That freezes the UI (jank, and an **ANR** after 5 s), and it hides the bug until users with more data hit it.
- **"Q8: suspend getAll() from a coroutine"**: it runs from `scope.launch` on the main dispatcher (the message shows `main`) and
  works. Room moves the actual query to its own executor and resumes on main.

### Q9 (hands-on): converters
`data/Converters.kt`, registered with `@TypeConverters(Converters::class)` on `AppDatabase`:
- `Instant? ↔ Long?`
- `List<String> ↔ JSON` (kotlinx.serialization)
- `Priority ↔ name`

JVM tests are in `ConvertersTest`: empty list, a tag with a comma, a tag with a quote, a Cyrillic tag, a null instant, and all priorities.

**Enum by name, not ordinal:** an ordinal is the position in the `enum` declaration. If someone adds `URGENT` before
`HIGH` or reorders the constants, every stored number silently means a different priority. A name stays correct
when constants are added or reordered. Renaming a constant needs a migration, and that is a visible, deliberate change.

### Q10 (hands-on): @Embedded
`Contact` embeds `home: Address` and `work: Address`. Without a prefix, the build fails with (expected; ✎ copy yours)
`Multiple fields have the same columnName: street. Field names: home > street, work > street.` (and the same for `city`).
With `@Embedded(prefix = "work_")` the columns are `street, city, work_street, work_city` (✎ Database Inspector screenshot).

**Rule:**
- Use `@Embedded` for a small **value object** that belongs to exactly one row and is always loaded with it (an address, a money amount). It has no identity and nothing else points to it.
- Use a **separate table** if the object has its own identity, if it can be shared by several rows, if a row can have *many* of them, or if you query it on its own.

---

## Section 3 — ViewModel, Flow & Compose

### Q11 (hands-on): the factory
`NoteViewModel.Factory` (`viewModelFactory { initializer { … } }`) gets the DAO from `AppDatabase.getInstance(app)`.
`NoteRoute` logs `Q11: NoteViewModel hashCode = …`.
1. **By hand** (`remember { NoteViewModel(...) }`, shown in the comment in `NoteRoute`): rotation recreates the Activity, so you get a **new hashCode
   every rotation** and the state (query, sort order) is lost.
2. **Factory + `viewModel(factory = …)`**: the **same hashCode** before and after rotation. The instance lives in the
   Activity's `ViewModelStore`, which survives configuration changes.
✎ Paste both Logcat excerpts.

### Q12 (hands-on): NoteScreen and validation
`ui/notes/NoteScreen.kt` has the input, Add, the list, and delete. `NoteScreen` is stateless.
Validation is `validateTitle()` in `NoteViewModel.kt`:
- blank → rejected
- trimmed
- maximum 100 characters, measured after trimming

Tests are in `NoteViewModelTest`, using `FakeNoteDao` (a `MutableStateFlow`):
- `add_blankTitle_isRejected`
- `add_titleIsTrimmed`
- `add_maxLength100`

### Q13 (theory)
`stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())`:
1. **scope**: the coroutine that collects the upstream lives here. With `viewModelScope` it is cancelled when the ViewModel is cleared.
2. **started**: *when* the upstream (the Room query) runs. `WhileSubscribed(5_000)` runs it while the UI collects, and keeps it
   running for **5 s after the last collector leaves**.
3. **initialValue**: what `value` returns before the first emission (an empty list or `Loading`).

**Why 5 000 ms:**
- On a **rotation**, the old UI stops collecting and the new one starts well under 5 s later, so the Room query is **not restarted**. There is no re-query and no flash of the initial value.
- On **backgrounding** (longer than 5 s), the upstream **stops**, so Room isn't queried for an invisible screen. When the user comes back, it restarts and re-reads.

**`Eagerly`:** the upstream starts immediately when the ViewModel is created and **never stops** until the ViewModel is cleared.
It keeps re-querying in the background after every write, even when nobody looks.

**`collectAsState()` vs `collectAsStateWithLifecycle()`:**
- `collectAsState()` keeps collecting as long as the composable is in the composition, *even when the app is in the background*.
- `collectAsStateWithLifecycle()` stops collecting when the lifecycle drops below `STARTED`. That is what lets `WhileSubscribed` see "0 subscribers" and stop the upstream.

### Q14 (hands-on): debounce and the query log
The pipeline is `_query.debounce(300).map(trim).distinctUntilChanged().flatMapLatest { dao.search(it) }.stateIn(...)` in `NoteViewModel`.
`setQueryCallback` logs every statement under the tag **`RoomSQL`**, in debug builds only.

Expected when typing `salom` quickly:
- **without** `debounce`: **5** `SELECT … LIKE` statements: `s`, `sa`, `sal`, `salo`, `salom`.
- **with** `debounce(300)`: **1** statement, for `salom`.

To compare, temporarily replace the debounce line with `.debounce(0)`.
✎ Paste both `RoomSQL` logs and the counts.

### Q15 (hands-on): sort order
`SortOrder` (sealed interface) and `sortNotes()` are in `ui/notes/NoteUi.kt`. They are combined in the ViewModel with
`combine(notesFlow, sortOrder)`. The UI gets `NoteUi(id, title, preview, dateText)` and never the entity.
The test is `SortNotesTest`: five notes, two titled "Milk", and the three orderings. Ties are always broken by date and then id, so the order is stable.

---

## Section 4 — Relations & Constraints

### Q16 (hands-on): one-to-many
- The `Notebook` entity.
- `Note.notebookId` with `ForeignKey(onDelete = CASCADE)` and `Index("notebookId")`.
- `NotebookWithNotes(@Embedded notebook, @Relation(parentColumn = "id", entityColumn = "notebookId") notes)`.
- `NotebookDao.observeWithNotes()` is `@Transaction @Query`, shown in the **Notebooks** tab.

**Why `@Transaction`:** Room loads a relation with **two queries**: first the notebooks, then the notes of those
notebooks. Without a transaction, a write could happen between them, and you'd get a notebook paired with an
inconsistent list of notes. `@Transaction` makes both reads one atomic snapshot. For large results it also avoids
problems when the cursor is read in several windows.

### Q17 (theory)
When the parent row is deleted:
- **CASCADE**: the child rows are deleted too.
- **RESTRICT**: the delete fails while children exist. It is checked **immediately**, even inside a transaction.
- **SET_NULL**: the children stay and their FK column becomes `NULL`, so the column must be nullable.
- **NO_ACTION** (the default): like RESTRICT, but checked at the **end of the statement** (or at commit if the FK is deferred). If children still exist then, it fails.

**SQLite doesn't enforce foreign keys by default.** For backward compatibility, `PRAGMA foreign_keys` is OFF on
every new connection, so the FK declaration alone does nothing. **Room turns it on** (`PRAGMA foreign_keys = ON`)
when it opens a database that has foreign keys.

**The missing-index warning** (`notebookId column references a foreign key but it is not part of an index…`)
means this: every time a parent row is deleted or its key updated, SQLite must find the children. Without an index on the
child column, that is a **full table scan** of `note` for every parent change. The fix is `Index("notebookId")`.

### Q18 (hands-on): constraint tests
- `RelationsTest.q18_cascade_deletingNotebookDeletesItsNotes`: the notes are gone.
- `RelationsTest.q18_noteWithMissingNotebook_throws`: `SQLiteConstraintException: FOREIGN KEY constraint failed (code 787)`.
- `RestrictTest.deletingParentWithChildren_fails`: uses a small test-only database with `onDelete = RESTRICT`, and throws `SQLiteConstraintException`.

All three use `assertFailsWith<SQLiteConstraintException>` and print the message (✎ paste it).

### Q19 (hands-on): REPLACE vs @Upsert
The test is `RelationsTest.q19_replaceLosesChildren_upsertDoesNot`, and the debug tab has a button for it.
Expected: `REPLACE -> 0 notes, @Upsert -> 3 notes`.
- `OnConflictStrategy.REPLACE` resolves the conflict by **DELETING the existing row** and inserting the new one. The
  delete is a real delete, so **CASCADE removes all its notes**. The "same" notebook comes back empty.
- `@Upsert` tries an `INSERT`, and on a conflict it does an **`UPDATE`** of the existing row. Nothing is deleted, so the children stay.

### Q20 (hands-on): many-to-many
- The `Tag` entity.
- `NoteTagCrossRef(noteId, tagId)`: composite primary key, two foreign keys with CASCADE, and an index on each column.
- `NoteWithTags` / `TagWithNotes` with `@Relation(associateBy = Junction(NoteTagCrossRef::class, …))`.
- `TagDao` queries both directions.

The **Debug tab** ("Q20: insert notes + tags") shows *tags of each note* and *notes of each tag*.
The test is `RelationsTest.q20_manyToMany_bothDirections`.

---

## Section 5 — Indexes & Migrations

### Q21 (hands-on): EXPLAIN QUERY PLAN
`IndexPlanTest` seeds 50,000 notes and runs `EXPLAIN QUERY PLAN SELECT * FROM note WHERE created_at > ?`
with and without the index. In the app, use **Debug → Q21 seed**, then run the same query in Database Inspector. Expected:
- without the index: `SCAN note`. This is a full table scan, O(n).
- with the index: `SEARCH note USING INDEX index_note_created_at (created_at>?)`. This is a B-tree search, O(log n + matches).

✎ Times printed by the test: with index ___ ms/query, without ___ ms/query.

### Q22 (theory)
- **How Room decides:**
  - At compile time Room computes an **identity hash** of the schema (tables, columns, types, keys, indices) and stores it in the `room_master_table`.
  - On open, it compares the file's `user_version` with `@Database(version)`.
    - If the version is **lower**, it looks for a migration path (manual + auto).
    - If there is none, it crashes: "A migration from X to Y was required but not found".
  - If the version is the **same but the hash differs** ("you renamed a column but didn't bump the version"), it crashes:
    "Room cannot verify the data integrity… you've changed schema but forgot to update the version number."
  - That is the teammate's crash: the user's phone still has the old schema.
- **`exportSchema = true`** and the schema JSON files: Room writes `schemas/<version>.json` for every version. They are the **history** of
  the schema. You commit them, review the diff in PRs, and they are **required** to generate `@AutoMigration`s and for
  `MigrationTestHelper` to create old versions in tests.
- **The three options:**
  1. A manual `Migration(from, to)` with SQL: full control, needed for complex changes.
  2. `@AutoMigration(from, to, spec)`: Room generates the SQL from the two JSON files. It needs a spec (`@RenameColumn`, `@DeleteColumn`…) when a change is ambiguous.
  3. `fallbackToDestructiveMigration()`: drop everything and recreate.
- **Only (3) is acceptable in a debug build only.** It deletes all the user's data instead of migrating it. That is fine
  while you develop, and unacceptable for real users.

### Q23 (hands-on): schema history
`ksp { arg("room.schemaLocation", "$projectDir/schemas") }` is in `app/build.gradle.kts`, and the files are in
`app/schemas/uz.ttpu.notes.data.AppDatabase/`:
- **`1.json`–`3.json` are already in the project.** I wrote them by hand in Room's format, because KSP only exports the
  *current* version, and the 2→3 auto-migration and the migration tests need the old ones.
- **`4.json`** is generated by the first build.
- ✎ If a migration test complains about a schema file, regenerate the history the way the question describes: check out
  the version, build, and commit.

Lines changed between `1.json` and `2.json`:
1. `"version": 1` → `"version": 2`
2. `"identityHash": "b77daf4f…"` → `"identityHash": "d6e5dfb2…"`
3. the `note` `createSql`: `` , `priority` TEXT NOT NULL DEFAULT 'NORMAL' `` is added before the `FOREIGN KEY` clause
4. a new field object in `note.fields`: `{ "fieldPath": "priority", "columnName": "priority", "affinity": "TEXT", "notNull": true, "defaultValue": "'NORMAL'" }`
5. the `setupQueries` line that writes the identity hash into `room_master_table` (new hash)

### Q24 (hands-on): MIGRATION_1_2 + MigrationTestHelper
`MIGRATION_1_2` (`data/Migrations.kt`): `ALTER TABLE note ADD COLUMN priority TEXT NOT NULL DEFAULT 'NORMAL'`.
The test is `MigrationTest.migrate1To2_keepsRows_addsDefaultPriority`:
1. Create v1 with two rows.
2. Run `runMigrationsAndValidate(…, 2, true, MIGRATION_1_2)`, which validates against `2.json`.
3. Assert both rows have `priority = 'NORMAL'`.

**Break it on purpose.** For example, drop `NOT NULL` from the SQL. Expected failure (✎ paste yours):
```
java.lang.IllegalStateException: Migration didn't properly handle: note(uz.ttpu.notes.data.Note).
 Expected: TableInfo{name='note', columns={… priority=Column{name='priority', type='TEXT', affinity='2', notNull=true, … defaultValue=''NORMAL''} …}
 Found:    TableInfo{name='note', columns={… priority=Column{name='priority', type='TEXT', affinity='2', notNull=false, … defaultValue=''NORMAL''} …}
```
A plain SQL typo (`ADD COLUMN priority TEXTT NOT NUL`) fails even earlier, with `SQLiteException: near "NUL": syntax error`.

### Q25 (hands-on): rename + drop column
- **v3, the rename:** `@AutoMigration(from = 2, to = 3, spec = RenameBodyToContent::class)` with
  `@RenameColumn(tableName = "note", fromColumnName = "body", toColumnName = "content")`.
  - Without the spec, Room can't tell a rename from "drop `body`, add `content`", so it fails the build and asks for the spec.
  - Test: `migrate2To3_renamesBodyToContent`.
- **v4, the drop:** `MIGRATION_3_4` is a manual rebuild:
  1. `CREATE TABLE _new_note`
  2. `INSERT … SELECT`
  3. `DROP TABLE note`
  4. `ALTER TABLE … RENAME`
  5. recreate the indices
  6. `PRAGMA foreign_key_check`

  This works on every SQLite version (`DROP COLUMN` only exists from SQLite 3.35, which is Android 14+). It also keeps FKs and indices exactly as Room expects.
  - Test: `migrate3To4_dropsColor_keepsDataAndLinks`. The full chain through Room is `migrate1To4_withRoom`.
- **Shipping without a migration** (`missingMigration_crashes`): the app crashes on the first database access with
  `IllegalStateException: A migration from 1 to 4 was required but not found…`. The user can't open the app.
- **With `fallbackToDestructiveMigration()`** (`destructiveFallback_wipesData`): no crash, but **every note is gone**.
  In the app it is behind `DESTRUCTIVE_FALLBACK_IN_DEBUG && BuildConfig.DEBUG`, so it can never reach a release build.

---

## Section 6 — Testing, Offline-first & Capstone

### Q26 (hands-on): in-memory DAO tests
`newInMemoryDb()` (`androidTest/TestDb.kt`) uses `Room.inMemoryDatabaseBuilder(...).allowMainThreadQueries()`.
`NoteDaoTest` has `@Before` (create) and `@After` (close), so every test gets a **fresh** database.
The six tests are `insertAndRead`, `update`, `delete`, `ordering_newestFirst`, `search_likeAndCyrillic` and `upsert_insertsThenUpdates`. The Q4/Q8 tests are extra.

### Q27 (hands-on): Turbine
`NotesFlowTest`:
1. `emitsEmpty_thenInsertedNote`: `[]`, then `[first]`.
2. `updateEmitsNewList`: the updated title is emitted.
3. `writeToOtherTable_doesNotEmit`: insert a `Contact`, wait 500 ms of real time, then `expectNoEvents()`.

**Why (3) would differ with a custom `invalidate` approach:** a hand-made "observable" usually has one
`MutableSharedFlow<Unit>` that every DAO write pings (`invalidate()`). Each ping re-runs *every* observed query.
It doesn't know *which table* changed, so writing a contact would re-query notes and emit the same list again, and
`expectNoEvents()` would fail. Room's InvalidationTracker is per **table**, and `observeAll()` only reads `note`.

### Q28 (hands-on): JVM ViewModel tests
`NoteRepository` (`data/NoteRepository.kt`) wraps `NoteDao`. `NoteViewModelTest` uses `FakeNoteDao`, `runTest`, and
`Dispatchers.setMain(StandardTestDispatcher())`. It covers:
- loading (`Loading`, then `Loaded`)
- showing existing notes
- adding
- the three validation rules
- deleting
- debounce timing (`advanceTimeBy(299)`, then the list changes)
- sorting

Run it with **`./gradlew test`**. No device is needed.

### Q29 (hands-on): offline-first GitHub users
- `UserEntity` (table `github_user`) and `UserDao`.
- `GitHubUserRepository` (`data/github/`):
  - `users: Flow<List<GitHubUser>>` is **read from Room**.
  - `refresh()` fetches with Retrofit **first**, then deletes and inserts in **one `withTransaction`**.
- `GitHubUserRepositoryTest` (MockWebServer):
  - `firstLaunch_fetchesAndStores`
  - `secondLaunch_serverDown_showsCache`: the server is shut down, `refresh()` fails with an `IOException`, and the Flow still shows 2 users.
  - `refreshWith404_leavesCacheUnchanged`: `HttpException(404)` is thrown before the table is touched.
- A cleartext exception for `localhost` only is in `res/xml/network_security_config.xml`, because MockWebServer uses http.

### Q30: the capstone
See `README.md`: the ER diagram, the feature checklist and how to run everything.
