package uz.ttpu.notes

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.HttpException
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.github.GitHubUserRepository
import uz.ttpu.notes.data.github.createGitHubApi
import java.io.IOException

/** Q29: offline-first with MockWebServer. One database = "the phone", repositories = "app launches". */
@RunWith(AndroidJUnit4::class)
class GitHubUserRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer

    private val twoUsers = """[
        {"login":"mojombo","id":1,"avatar_url":"https://avatars.githubusercontent.com/u/1?v=4","type":"User"},
        {"login":"defunkt","id":2,"avatar_url":"https://avatars.githubusercontent.com/u/2?v=4","type":"User"}
    ]"""

    @Before fun setUp() {
        db = newInMemoryDb()
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() {
        db.close()
        runCatching { server.shutdown() }
    }

    private fun launchApp(baseUrl: String = server.url("/").toString()) =
        GitHubUserRepository(createGitHubApi(baseUrl), db)

    @Test fun firstLaunch_fetchesAndStores() = runTest {
        server.enqueue(MockResponse().setBody(twoUsers))
        val repo = launchApp()
        assertTrue(repo.refresh().isSuccess)
        assertEquals(listOf("mojombo", "defunkt"), repo.users.first().map { it.login })
        assertEquals("/users?per_page=5", server.takeRequest().path)
    }

    @Test fun secondLaunch_serverDown_showsCache() = runTest {
        server.enqueue(MockResponse().setBody(twoUsers))
        val url = server.url("/").toString()
        launchApp(url).refresh()
        server.shutdown()

        val secondLaunch = launchApp(url)
        val result = secondLaunch.refresh()
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(2, secondLaunch.users.first().size)
    }

    @Test fun refreshWith404_leavesCacheUnchanged() = runTest {
        server.enqueue(MockResponse().setBody(twoUsers))
        server.enqueue(MockResponse().setResponseCode(404))
        val repo = launchApp()
        repo.refresh()
        val before = repo.users.first()

        val result = repo.refresh()
        assertEquals(404, (result.exceptionOrNull() as HttpException).code())
        assertEquals(before, repo.users.first())
    }
}
