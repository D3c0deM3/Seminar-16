package uz.ttpu.notes

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.SeedInbox

/** Q26: a fresh in-memory database (it disappears when closed). Inbox (id 1) is seeded like in the app. */
fun newInMemoryDb(): AppDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries()      // tests only
        .addCallback(SeedInbox)
        .build()
