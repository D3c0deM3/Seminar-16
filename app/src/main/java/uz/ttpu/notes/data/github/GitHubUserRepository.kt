package uz.ttpu.notes.data.github

import androidx.room.withTransaction
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import uz.ttpu.notes.data.AppDatabase
import uz.ttpu.notes.data.UserEntity
import java.io.IOException

/** Q29: the Lecture 20 API, now with a Room cache in front of it. */
interface GitHubApi {
    @GET("users")
    suspend fun users(@Query("per_page") perPage: Int = 5): List<GitHubUserDto>
}

data class GitHubUserDto(
    val id: Long,
    val login: String,
    @SerializedName("avatar_url") val avatarUrl: String?,
)

/** What the UI sees. */
data class GitHubUser(val id: Long, val login: String, val avatarUrl: String?)

fun createGitHubApi(baseUrl: String = "https://api.github.com/"): GitHubApi =
    Retrofit.Builder()
        .baseUrl(baseUrl)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GitHubApi::class.java)

/**
 * Offline-first: the UI ALWAYS reads Room. The network only refreshes Room.
 *  - first launch: refresh() fetches and stores, the Flow emits the stored users
 *  - server down: refresh() fails, the Flow still shows the cache
 *  - 404: refresh() fails BEFORE touching the table, the cache is unchanged
 */
class GitHubUserRepository(private val api: GitHubApi, private val db: AppDatabase) {

    val users: Flow<List<GitHubUser>> =
        db.userDao().observeAll().map { rows -> rows.map { GitHubUser(it.id, it.login, it.avatarUrl) } }

    suspend fun refresh(): Result<Int> =
        try {
            val remote = api.users(perPage = 5)          // 1. network first, nothing deleted yet
            db.withTransaction {                         // 2. replace the table in ONE transaction
                db.userDao().deleteAll()
                db.userDao().insertAll(remote.map { UserEntity(it.id, it.login, it.avatarUrl) })
            }
            Result.success(remote.size)
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: HttpException) {
            Result.failure(e)
        }
}
