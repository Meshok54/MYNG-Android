package ru.vlsu.myng.mobile

import org.json.JSONObject

internal data class CollectionSummary(val id: Int, val name: String, val preview: List<CollectionGame>)
internal data class CollectionGame(val id: Int, val name: String, val cover: String?)
internal data class CollectionDetail(val id: Int, val name: String, val games: List<CollectionGame>)

internal class CollectionsApi(private val auth: AuthViewModel) {

    private val api = ApiClient()
    private val base = "api/v1/collections"

    suspend fun list(gameId: Int? = null): List<CollectionSummary> {
        val path = if (gameId == null) base else "$base?gameId=$gameId"
        val items = request(path).getJSONArray("items")
        return List(items.length()) { index ->
            val item = items.getJSONObject(index)
            val games = item.optJSONArray("games")
            val preview = if (games == null) emptyList() else List(minOf(10, games.length())) {
                games.getJSONObject(it).collectionGame()
            }
            CollectionSummary(item.getInt("id"), item.getString("name"), preview)
        }
    }

    suspend fun detail(id: Int): CollectionDetail {
        val data = request("$base/$id")
        val games = data.getJSONArray("games")
        return CollectionDetail(data.getInt("id"), data.getString("name"), List(games.length()) { index ->
            games.getJSONObject(index).collectionGame()
        })
    }

    private fun JSONObject.collectionGame() = CollectionGame(
        getInt("id"), getString("name"), optString("base64Image").takeUnless { isNull("base64Image") })

    suspend fun create(name: String): Int =
        request(base, "POST", JSONObject().put("name", name.trim())).getInt("id")

    suspend fun delete(id: Int) {
        request("$base/$id", "DELETE")
    }

    suspend fun add(id: Int, gameId: Int) {
        request("$base/$id/games/$gameId", "PUT")
    }

    suspend fun remove(id: Int, gameId: Int) {
        request("$base/$id/games/$gameId", "DELETE")
    }

    private suspend fun request(path: String, method: String = "GET", body: JSONObject? = null) =
        auth.withSession { token -> api.request(path, body, token, method) }
}
