package ru.vlsu.myng.mobile

import android.net.Uri
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class ProfileDetails(
    val username: String,
    val email: String,
    val role: String,
    val about: String,
    val avatar: String?,
)

internal data class OwnReview(
    val id: Int,
    val gameId: Int,
    val gameName: String,
    val rating: Int,
    val text: String,
    val createdAt: String?,
    val hidden: Boolean,
    val gameCover: String? = null,
)

internal data class ProfileNotification(val id: Int, val type: String?, val text: String, val createdAt: String?)

internal data class ReviewStatus(val developer: Boolean, val ownId: Int?, val reported: Set<Int>)

internal class ProfileApi(private val auth: AuthViewModel) {

    private val api = ApiClient()
    private val path = "api/v1/profile"

    suspend fun profile(): ProfileDetails = request(path).profile()

    suspend fun update(username: String, about: String, avatar: ByteArray?): ProfileDetails =
        auth.withSession { token ->
            val boundary = UUID.randomUUID().toString()
            val body = withContext(Dispatchers.IO) {
                val out = ByteArrayOutputStream()
                fun write(text: String) = out.write(text.toByteArray(Charsets.UTF_8))
                for ((name, value) in listOf("username" to username.trim(), "about" to about.trim())) {
                    write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n")
                    write("Content-Type: text/plain; charset=UTF-8\r\n\r\n$value\r\n")
                }
                if (avatar != null) {
                    write("--$boundary\r\nContent-Disposition: form-data; name=\"avatar\"; filename=\"avatar\"\r\n")
                    write("Content-Type: application/octet-stream\r\n\r\n")
                    out.write(avatar)
                    write("\r\n")
                }
                write("--$boundary--\r\n")
                out.toByteArray()
            }
            api.requestBytes(path, token, "POST", "multipart/form-data; boundary=$boundary", body).profile()
        }

    suspend fun developerApplicationPending(): Boolean =
        request("$path/developer-application").getBoolean("pending")

    suspend fun submitDeveloperApplication(githubUsername: String, text: String) {
        request("$path/developer-application", "POST", JSONObject()
            .put("githubUsername", githubUsername.trim())
            .put("text", text.trim()))
    }

    private val developerGamesPath get() = "$path/developer/games"

    suspend fun developerGames(): List<DeveloperGame> {
        val items = request(developerGamesPath).getJSONArray("items")
        return List(items.length()) { items.getJSONObject(it).developerGame() }
    }

    suspend fun developerCard(id: Int): Game =
        request("$developerGamesPath/$id/card").game().copy(published = false)

    suspend fun developerGame(id: Int): DeveloperGameDetails {
        val result = request("$developerGamesPath/$id")
        val versions = result.getJSONArray("versions")
        return DeveloperGameDetails(result.getJSONObject("game").developerGame(),
            result.value("description").orEmpty(), List(versions.length()) { index ->
                val version = versions.getJSONObject(index)
                DeveloperGameVersion(version.getInt("id"), version.getString("name"),
                    version.value("createdAt")?.take(10),
                    if (version.isNull("approved")) null else version.getBoolean("approved"))
            })
    }

    suspend fun editDeveloperGame(id: Int, name: String, description: String) {
        request("$developerGamesPath/$id", "PUT",
            JSONObject().put("name", name.trim()).put("description", description.trim()))
    }

    suspend fun deleteDeveloperVersion(gameId: Int, versionId: Int) {
        request("$developerGamesPath/$gameId/versions/$versionId", "DELETE")
    }

    private fun JSONObject.developerGame() = DeveloperGame(
        getInt("id"), getString("name"), getInt("views"), getInt("launches"),
        getDouble("rating"), getInt("reviewCount"), value("base64Image"))

    suspend fun reviewStatus(gameId: Int): ReviewStatus {
        val result = request("$path/games/$gameId/reviews")
        val ids = result.getJSONArray("reportedIds")
        return ReviewStatus(result.getBoolean("developer"),
            if (result.isNull("ownReviewId")) null else result.getInt("ownReviewId"),
            List(ids.length()) { ids.getInt(it) }.toSet())
    }

    suspend fun publishReview(gameId: Int, rating: Int, text: String) {
        request("$path/games/$gameId/reviews", "POST", JSONObject().put("rating", rating).put("text", text.trim()))
    }

    suspend fun reportReview(gameId: Int, reviewId: Int) {
        request("$path/games/$gameId/reviews/$reviewId/report", "POST")
    }

    suspend fun reviews(): List<OwnReview> {
        val items = request("$path/reviews").getJSONArray("items")
        return List(items.length()) { index ->
            val item = items.getJSONObject(index)
            OwnReview(item.getInt("id"), item.getInt("gameId"), item.getString("gameName"),
                item.getInt("rating"), item.value("text").orEmpty(), item.value("createdAt"),
                item.getBoolean("hidden"), item.value("base64Image"))
        }
    }

    suspend fun editReview(id: Int, rating: Int, text: String) {
        request("$path/reviews/$id", "PUT", JSONObject().put("rating", rating).put("text", text.trim()))
    }

    suspend fun deleteReview(id: Int) {
        request("$path/reviews/$id", "DELETE")
    }

    private val adminUsersPath get() = "$path/admin/users"

    suspend fun adminUsers(page: Int, search: String, role: String, status: String): AdminUserPage {
        val uri = Uri.Builder().path(adminUsersPath).appendQueryParameter("page", page.toString())
        if (search.isNotBlank()) uri.appendQueryParameter("search", search)
        if (role.isNotEmpty()) uri.appendQueryParameter("role", role)
        if (status.isNotEmpty()) uri.appendQueryParameter("status", status)
        val result = request(uri.toString())
        val items = result.getJSONArray("items")
        return AdminUserPage(List(items.length()) { items.getJSONObject(it).adminUser() }, result.getBoolean("hasNext"))
    }

    suspend fun adminUser(id: Int): AdminUser = request("$adminUsersPath/$id").adminUser()

    private fun JSONObject.adminUser() = AdminUser(getInt("id"), getString("username"), getString("email"),
        getString("role"), getBoolean("banned"), getBoolean("self"))

    suspend fun banUser(id: Int, reason: String, hours: Int?) {
        request("$adminUsersPath/$id/ban", "POST", JSONObject().put("reason", reason).put("durationHours", hours))
    }

    suspend fun unbanUser(id: Int) { request("$adminUsersPath/$id/unban", "POST") }

    suspend fun warnUser(id: Int, reason: String) {
        request("$adminUsersPath/$id/warning", "POST", JSONObject().put("reason", reason))
    }

    suspend fun changeUserRole(id: Int, role: String) {
        request("$adminUsersPath/$id/role", "PUT", JSONObject().put("role", role))
    }

    suspend fun moderationQueue(page: Int): ModerationPage {
        val result = request("$path/moderation/queue?page=$page")
        val items = result.getJSONArray("items")
        return ModerationPage(List(items.length()) { items.getJSONObject(it).moderationItem() },
            result.getBoolean("hasNext"))
    }

    suspend fun moderationDetail(id: Int): ModerationEntry =
        request("$path/moderation/queue/$id").moderationItem()

    suspend fun decideApplication(id: Int, approved: Boolean, reason: String) {
        request("$path/moderation/queue/$id/decision", "POST",
            JSONObject().put("approved", approved).put("reason", reason))
    }

    private fun JSONObject.moderationItem() = ModerationEntry(
        getInt("moderationVerdictId"), getInt("id"), getString("type"), value("username"),
        value("githubLogin"), value("description"), value("createdAt")?.take(10),
        value("repoUrl"), value("commitHash"), value("changelog"), value("reviewText"),
        if (isNull("rating")) null else getInt("rating"),
        if (isNull("reportCount")) null else getInt("reportCount"),
        if (isNull("approved")) null else getBoolean("approved"), value("reason"),
    )

    suspend fun notifications(): List<ProfileNotification> {
        val items = request("$path/notifications").getJSONArray("items")
        return List(items.length()) { index ->
            val item = items.getJSONObject(index)
            ProfileNotification(item.getInt("id"), item.value("type"), item.value("text").orEmpty(),
                item.value("createdAt"))
        }
    }

    private suspend fun request(path: String, method: String = "GET", data: JSONObject? = null) =
        auth.withSession { token -> api.request(path, data, token, method) }

    private fun JSONObject.profile() = ProfileDetails(getString("username"), getString("email"),
        getString("role"), value("about").orEmpty(), value("avatar"))

    private fun JSONObject.value(key: String): String? = if (isNull(key)) null else getString(key)
}
