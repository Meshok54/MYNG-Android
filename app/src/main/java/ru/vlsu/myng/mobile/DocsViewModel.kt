package ru.vlsu.myng.mobile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface DocsLink {
    data class Page(val uri: URI) : DocsLink
    data class External(val uri: URI) : DocsLink
}

internal object DocsLinks {
    private val base = URI("https://meshok54.github.io/indie-library-docs/")
    val home: URI = base.resolve("README.md")

    fun resolve(current: URI, link: String): DocsLink? {
        val href = link.trim()
        if (href.isEmpty() || href.startsWith('#')) return null
        val uri = runCatching {
            when {
                href.startsWith("/") && !href.startsWith("//") -> base.resolve(href.drop(1))
                else -> current.resolve(href)
            }.normalize()
        }.getOrNull() ?: return null

        if (uri.scheme !in setOf("https", "http") || uri.host == null || uri.userInfo != null) return null
        if (!isHosted(uri)) return DocsLink.External(uri)

        val path = uri.path
        val page = when {
            path.endsWith("/") -> path + "README.md"
            path.endsWith(".md") -> path
            path.substringAfterLast('/').contains('.') -> return DocsLink.External(uri)
            else -> "$path/README.md"
        }
        return DocsLink.Page(URI(base.scheme, base.authority, page, uri.query, null))
    }

    fun isHosted(uri: URI): Boolean =
        uri.scheme == base.scheme && uri.host.equals(base.host, ignoreCase = true) &&
            (uri.port == -1 || uri.port == 443) && uri.userInfo == null &&
            uri.path.startsWith(base.path) && uri.path.split('/').none { it == ".." || it == "." }
}

internal data class DocsState(
    val url: URI = DocsLinks.home,
    val markdown: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val canGoBack: Boolean = false,
)

internal class DocsViewModel : ViewModel() {
    private val current = MutableStateFlow(DocsState())
    val state = current.asStateFlow()
    private val history = ArrayDeque<URI>()
    private var request: Job? = null

    init {
        reload()
    }

    fun openPage(url: URI) {
        if (url == current.value.url) return
        history.addLast(current.value.url)
        load(url)
    }

    fun goBack() {
        history.removeLastOrNull()?.let(::load)
    }

    fun goHome() {
        history.clear()
        load(DocsLinks.home)
    }

    fun reload() = load(current.value.url)

    private fun load(url: URI) {
        request?.cancel()
        current.value = DocsState(url = url, canGoBack = history.isNotEmpty())
        request = viewModelScope.launch {
            try {
                val markdown = fetchMarkdown(url)
                current.update { it.copy(markdown = markdown, loading = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IOException) {
                val message = if (error is MissingDocPage) "Страница документации не найдена."
                else "Не удалось загрузить документацию. Проверьте подключение к интернету."
                current.update { it.copy(loading = false, error = message) }
            }
        }
    }

    private suspend fun fetchMarkdown(url: URI): String = withContext(Dispatchers.IO) {
        check(DocsLinks.isHosted(url))
        val connection = url.toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            when (val status = connection.responseCode) {
                200 -> connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                404 -> throw MissingDocPage()
                else -> throw IOException("HTTP $status")
            }
        } finally {
            connection.disconnect()
        }
    }

    private class MissingDocPage : IOException()
}
