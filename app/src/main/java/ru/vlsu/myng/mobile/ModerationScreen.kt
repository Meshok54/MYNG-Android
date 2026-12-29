package ru.vlsu.myng.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class ModerationPage(val entries: List<ModerationEntry>, val hasNext: Boolean)

internal data class ModerationEntry(
    val verdictId: Int, val entityId: Int, val type: String, val author: String?, val github: String?,
    val description: String?, val date: String?, val repo: String?, val commit: String?,
    val changelog: String?, val review: String?, val rating: Int?, val reports: Int?,
    val approved: Boolean?, val reason: String?,
) {
    val typeLabel: String get() = when (type) {
        "DEV_APPLICATION" -> "Заявка на роль разработчика"
        "GAME_VERSION" -> "Версия игры"
        "REVIEW" -> "Отзыв"
        else -> "Объект модерации"
    }

    val subject: String get() = when (type) {
        "DEV_APPLICATION" -> author?.let { "@$it" }
        "GAME_VERSION" -> repo?.trimEnd('/')?.substringAfterLast('/')
        "REVIEW" -> review?.lineSequence()?.firstOrNull()
        else -> null
    }?.takeIf(String::isNotBlank) ?: "#$entityId"
}

@Composable
internal fun ModerationScreen(api: ProfileApi, selectedId: Int?, onSelect: (Int?) -> Unit) {
    if (selectedId == null) {
        ModerationQueue(api) { onSelect(it) }
    } else {
        key(selectedId) { ModerationDetail(api, selectedId) { onSelect(null) } }
    }
}

@Composable
private fun ModerationQueue(api: ProfileApi, onOpen: (Int) -> Unit) {
    var entries by remember { mutableStateOf<List<ModerationEntry>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    var hasNext by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(page, attempt) {
        loading = true
        error = null
        try {
            val result = api.moderationQueue(page)
            entries = if (page == 0) result.entries else (entries + result.entries).distinctBy { it.verdictId }
            hasNext = result.hasNext
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        } finally {
            loading = false
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(entries, key = { it.verdictId }) { entry ->
            OutlinedCard(onClick = { onOpen(entry.verdictId) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(entry.typeLabel, style = MaterialTheme.typography.titleMedium)
                    Text(entry.subject, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    entry.date?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item {
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                error != null -> ModerationError(error.orEmpty()) { attempt++ }
                entries.isEmpty() -> Text("Очередь модерации пуста")
                hasNext -> OutlinedButton(onClick = { page++ }) { Text("Показать ещё") }
            }
        }
    }
}

@Composable
private fun ModerationDetail(api: ProfileApi, id: Int, onDone: () -> Unit) {
    var record by remember { mutableStateOf<ModerationEntry?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var decision by rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(id, attempt) {
        loading = true
        error = null
        try {
            record = api.moderationDetail(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        } finally {
            loading = false
        }
    }
    val entry = record
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { message -> item { ModerationError(message) { attempt++ } } }
        if (entry != null) {
            item {
                Text(entry.typeLabel, style = MaterialTheme.typography.headlineSmall)
                entry.date?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            item {
                when (entry.type) {
                    "DEV_APPLICATION" -> {
                        Text("Заявитель: ${entry.author.orEmpty()}")
                        entry.github?.let { Text("GitHub: $it") }
                        entry.description?.let { Text(it, Modifier.padding(top = 8.dp)) }
                    }
                    "GAME_VERSION" -> {
                        entry.repo?.let { Text(it) }
                        entry.commit?.let { Text("Коммит: $it") }
                        entry.changelog?.let { Text(it, Modifier.padding(top = 8.dp)) }
                    }
                    "REVIEW" -> {
                        entry.rating?.let { RatingStars(it.toDouble()) }
                        entry.reports?.let { Text("Жалоб: $it") }
                        entry.review?.let { Text(it) }
                    }
                }
            }
            if (entry.approved != null) item {
                Text(if (entry.approved) "Одобрено" else "Отклонено")
                entry.reason?.let { Text(it) }
            } else if (entry.type == "DEV_APPLICATION") item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { decision = true }) { Text("Одобрить") }
                    OutlinedButton(onClick = { decision = false }) { Text("Отклонить") }
                }
            }
        }
    }
    decision?.let { approved ->
        ApplicationDecisionDialog(approved, { decision = null }) { reason ->
            api.decideApplication(id, approved, reason)
            onDone()
        }
    }
}

@Composable
private fun ApplicationDecisionDialog(approved: Boolean, onClose: () -> Unit, submit: suspend (String) -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(if (approved) "Одобрить заявку?" else "Отклонить заявку?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (approved) Text("Заявитель получит роль разработчика и уведомление.")
                else OutlinedTextField(reason, { if (it.length <= 255) reason = it },
                    enabled = !busy, label = { Text("Причина отклонения") }, minLines = 2, maxLines = 5)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (approved || reason.isNotBlank()), onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        submit(reason.trim())
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = profileError(failure)
                    } finally {
                        busy = false
                    }
                }
            }) { Text(if (approved) "Одобрить" else "Отклонить") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Отмена") } },
    )
}

@Composable
private fun ModerationError(message: String, retry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = retry) { Text("Повторить") }
    }
}
