package ru.vlsu.myng.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class DeveloperGame(
    val id: Int, val name: String, val views: Int, val launches: Int, val rating: Double, val reviewCount: Int,
)

internal data class DeveloperGameVersion(val id: Int, val name: String, val date: String?, val approved: Boolean?)
internal data class DeveloperGameDetails(
    val game: DeveloperGame, val description: String, val versions: List<DeveloperGameVersion>,
)

@Composable
internal fun DeveloperGames(api: ProfileApi, selectedId: Int?, onSelect: (Int) -> Unit) {
    var games by remember { mutableStateOf<List<DeveloperGame>?>(null) }
    var details by remember(selectedId) { mutableStateOf<DeveloperGameDetails?>(null) }
    var error by remember(selectedId) { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedId, refresh) {
        error = null
        try {
            if (selectedId == null) games = api.developerGames()
            else details = api.developerGame(selectedId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        }
    }

    val game = details
    if (selectedId != null && game != null) {
        DeveloperGameContent(api, game, error) { refresh++ }
        return
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        error?.let { message -> item { DeveloperGameError(message) { refresh++ } } }
        if (selectedId == null) {
            val current = games
            if (current == null && error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (current?.isEmpty() == true) item { Text("У вас пока нет игр") }
            items(current.orEmpty(), key = DeveloperGame::id) { item ->
                OutlinedButton(onClick = { onSelect(item.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text(item.name)
                }
            }
        } else if (error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun DeveloperGameContent(
    api: ProfileApi,
    details: DeveloperGameDetails,
    error: String?,
    onChange: () -> Unit,
) {
    val game = details.game
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DeveloperGameVersion?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        error?.let { message -> item { DeveloperGameError(message, onChange) } }
        item {
            Text(game.name, style = MaterialTheme.typography.headlineSmall)
            if (details.description.isNotBlank()) Text(details.description)
            TextButton(onClick = { editing = true }) { Text("Изменить название и описание") }
        }
        item {
            Text("Статистика", style = MaterialTheme.typography.titleLarge)
            Text("Просмотры: ${game.views}")
            Text("Запуски: ${game.launches}")
            Text("Рейтинг: ${if (game.reviewCount == 0) "Нет оценок" else "%.1f".format(game.rating) + "/5"}")
            Text("Отзывы: ${game.reviewCount}")
        }
        item { Text("Версии", style = MaterialTheme.typography.titleLarge) }
        if (details.versions.isEmpty()) item { Text("У игры пока нет версий") }
        items(details.versions, key = DeveloperGameVersion::id) { version ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(version.name, style = MaterialTheme.typography.titleMedium)
                    val state = when (version.approved) {
                        true -> "Опубликована"
                        false -> "Отклонена"
                        null -> "На модерации"
                    }
                    Text(listOfNotNull(state, version.date).joinToString(" · "))
                    TextButton(onClick = { deleting = version }) { Text("Удалить версию") }
                }
            }
        }
    }
    if (editing) {
        var name by remember { mutableStateOf(game.name) }
        var description by remember { mutableStateOf(details.description) }
        DeveloperGameAction("Редактирование игры", "Сохранить",
            enabled = name.trim().length in 3..100 && description.trim().length in 10..2000,
            onClose = { editing = false },
            submit = { api.editDeveloperGame(game.id, name, description); onChange() },
        ) { busy ->
            OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true, enabled = !busy)
            OutlinedTextField(description, { description = it }, label = { Text("Описание") },
                minLines = 3, maxLines = 5, enabled = !busy)
        }
    }
    deleting?.let { version ->
        DeveloperGameAction("Удалить версию?", "Удалить", enabled = true, onClose = { deleting = null },
            submit = { api.deleteDeveloperVersion(game.id, version.id); onChange() },
        ) {
            Text("Версия «${version.name}» и её файлы будут удалены.")
            if (version.approved == true && details.versions.count { it.approved == true } == 1) {
                Text("После удаления последней одобренной версии игра исчезнет из публичного каталога.")
            }
        }
    }
}

@Composable
private fun DeveloperGameAction(
    title: String, confirm: String, enabled: Boolean,
    onClose: () -> Unit, submit: suspend () -> Unit, content: @Composable (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content(busy)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = enabled && !busy, onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        submit()
                        onClose()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = profileError(failure)
                    } finally {
                        busy = false
                    }
                }
            }) { Text(confirm) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Отмена") } },
    )
}

@Composable
private fun DeveloperGameError(message: String, onRetry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onRetry) { Text("Повторить") }
    }
}
