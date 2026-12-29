package ru.vlsu.myng.mobile

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class Filters(
    val search: String = "",
    val genre: String = "",
    val tags: List<String> = emptyList(),
    val developerUsername: String = "",
    val minRating: String = "",
    val sort: String = "newest",
)

data class Game(
    val id: Int,
    val name: String,
    val description: String,
    val genre: String,
    val developer: String,
    val tags: List<String>,
    val cover: String?,
    val rating: Double,
    val reviewsCount: Int,
    val views: Int,
    val launches: Int,
    val releaseDate: String?,
    val reviews: List<Review>,
    val published: Boolean = true,
)

data class Review(val id: Int, val author: String, val rating: Int, val text: String, val avatar: String?)
data class GamePage(val items: List<Game>, val page: Int, val totalPages: Int, val total: Long)

class GameApi(baseUrl: String = BuildConfig.API_URL) {
    private val api = ApiClient(baseUrl)

    suspend fun catalog(filters: Filters, page: Int): GamePage {
        val path = Uri.Builder().path("api/v1/games")
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", "12")
            .appendQueryParameter("sort", filters.sort)
        if (filters.search.isNotBlank()) path.appendQueryParameter("search", filters.search.trim())
        if (filters.genre.isNotBlank()) path.appendQueryParameter("genre", filters.genre)
        filters.tags.forEach {
            path.appendQueryParameter("tags", it)
        }
        if (filters.developerUsername.isNotBlank()) path.appendQueryParameter("developerUsername", filters.developerUsername.trim())
        if (filters.minRating.isNotBlank()) path.appendQueryParameter("minRating", filters.minRating)
        val result = api.request(path.toString())
        return GamePage(
            items = result.getJSONArray("items").map { it.game() },
            page = result.getInt("page"),
            totalPages = result.getInt("totalPages"),
            total = result.getLong("totalElements"),
        )
    }

    suspend fun tagSuggestions(query: String): List<String> = suggestions("tags", query)

    suspend fun developerSuggestions(query: String): List<String> = suggestions("developers", query)

    private suspend fun suggestions(resource: String, query: String): List<String> {
        val path = Uri.Builder().path("api/v1/games/$resource").appendQueryParameter("query", query).toString()
        val items = api.request(path).getJSONArray("items")
        return List(items.length()) { items.getString(it) }
    }

    suspend fun game(id: Int): Game = api.request("api/v1/games/$id").game()
}

internal fun JSONObject.game(): Game {
    val tagArray = optJSONArray("tags")
    return Game(
        id = getInt("id"),
        name = getString("name"),
        description = stringOrNull("description").orEmpty(),
        genre = stringOrNull("genre").orEmpty(),
        developer = optJSONObject("developer")?.stringOrNull("username")
            ?: stringOrNull("developerUsername").orEmpty(),
        tags = if (tagArray == null) emptyList() else List(tagArray.length()) { tagArray.getString(it) },
        cover = stringOrNull("base64Image"),
        rating = optDouble("averageRating", 0.0),
        reviewsCount = optInt("reviewsCount"),
        views = optInt("totalViews"),
        launches = optInt("totalLaunches"),
        releaseDate = stringOrNull("firstReleaseDate"),
        reviews = optJSONArray("recentReviews")?.map {
            Review(
                it.getInt("id"),
                it.stringOrNull("authorUsername") ?: "Пользователь",
                it.optInt("rating"),
                it.stringOrNull("text").orEmpty(),
                it.stringOrNull("authorAvatar"),
            )
        }.orEmpty(),
    )
}

private fun JSONObject.stringOrNull(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf(String::isNotBlank)

private fun <T> JSONArray.map(transform: (JSONObject) -> T): List<T> =
    List(length()) { transform(getJSONObject(it)) }
