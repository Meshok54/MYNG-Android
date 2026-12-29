package ru.vlsu.myng.mobile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogState(
    val filters: Filters = Filters(),
    val items: List<Game> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
    val total: Long = 0,
    val loading: Boolean = true,
    val error: String? = null,
    val selectedId: Int? = null,
    val selected: Game? = null,
    val detailError: String? = null,
)

class CatalogViewModel : ViewModel() {
    private val api = GameApi()
    private val mutableState = MutableStateFlow(CatalogState())
    val state = mutableState.asStateFlow()
    private var catalogJob: Job? = null
    private var detailJob: Job? = null
    private var requestedPage = 0

    init {
        applyFilters(Filters())
    }

    fun applyFilters(filters: Filters) {
        catalogJob?.cancel()
        mutableState.update {
            it.copy(filters = filters, items = emptyList(), page = 0, totalPages = 0, total = 0)
        }
        loadPage(0)
    }

    fun loadMore() {
        val current = state.value
        if (!current.loading && current.page + 1 < current.totalPages) loadPage(current.page + 1)
    }

    fun retryCatalog() = loadPage(requestedPage)

    private fun loadPage(page: Int) {
        val filters = state.value.filters
        requestedPage = page
        mutableState.update { it.copy(loading = true, error = null) }
        catalogJob = viewModelScope.launch {
            try {
                val result = api.catalog(filters, page)
                mutableState.update {
                    it.copy(
                        items = if (page == 0) result.items else (it.items + result.items).distinctBy(Game::id),
                        page = result.page,
                        totalPages = result.totalPages,
                        total = result.total,
                        loading = false,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (BuildConfig.DEBUG) android.util.Log.w("MYNG", "Game request failed", error)
                mutableState.update { it.copy(loading = false, error = message(error)) }
            }
        }
    }

    internal fun openGame(id: Int, ownerApi: ProfileApi? = null) {
        detailJob?.cancel()
        mutableState.update { it.copy(selectedId = id, selected = null, detailError = null) }
        detailJob = viewModelScope.launch {
            try {
                val game = try {
                    api.game(id)
                } catch (failure: ApiError) {
                    if (failure.status != 404 || ownerApi == null) throw failure
                    ownerApi.developerCard(id)
                }
                mutableState.update { current ->
                    current.copy(selected = game, items = current.items.mapNotNull { item ->
                        if (item.id == game.id) game.takeIf { it.published } else item
                    })
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (BuildConfig.DEBUG) android.util.Log.w("MYNG", "Game request failed", error)
                mutableState.update { it.copy(detailError = message(error)) }
            }
        }
    }

    fun closeGame() {
        detailJob?.cancel()
        mutableState.update { it.copy(selectedId = null, selected = null, detailError = null) }
    }

    private fun message(error: Exception): String = when {
        error is ApiError && error.status == 404 -> "Игра недоступна."
        error is ApiError && error.status == 400 -> "Сервер отклонил параметры запроса."
        error is ApiError -> "Сервер ответил с ошибкой (${error.status})."
        BuildConfig.API_URL.isBlank() -> "Укажи адрес API в параметрах сборки."
        else -> "Не удалось загрузить данные. Проверь подключение к серверу MYNG."
    }
}
