package ru.vlsu.myng.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class DeveloperGame(
    val id: Int, val name: String, val views: Int, val launches: Int, val rating: Double, val reviewCount: Int,
    val cover: String?,
)

internal data class DeveloperGameVersion(val id: Int, val name: String, val date: String?, val approved: Boolean?)
internal data class DeveloperGameDetails(
    val game: DeveloperGame, val description: String, val versions: List<DeveloperGameVersion>,
)

@Composable
internal fun DeveloperGames(api: ProfileApi, onSelect: (Int) -> Unit) {
    var games by remember { mutableStateOf<List<DeveloperGame>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) {
        error = null
        try {
            games = api.developerGames()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        error?.let { message -> item { DeveloperGameError(message) { refresh++ } } }
        if (games == null && error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (games?.isEmpty() == true) item { Text("У вас пока нет игр") }
        items(games.orEmpty(), key = DeveloperGame::id) { game ->
            OutlinedCard(onClick = { onSelect(game.id) }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    GameCover(game.name, game.cover, Modifier.size(72.dp, 52.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(game.name, style = MaterialTheme.typography.titleMedium)
                        RatingStars(game.rating, game.reviewCount)
                        GameCounters(game.views, game.launches)
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.developerControls(
    api: ProfileApi,
    gameId: Int,
    onChange: (String) -> Unit,
) {
    item(key = "developer-controls") { DeveloperGameControls(api, gameId, onChange) }
}

@Composable
private fun DeveloperGameControls(api: ProfileApi, gameId: Int, onChange: (String) -> Unit) {
    var details by remember { mutableStateOf<DeveloperGameDetails?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(gameId, refresh) {
        error = null
        try {
            details = api.developerGame(gameId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        }
    }
    error?.let { DeveloperGameError(it) { refresh++ } }
    val current = details ?: return
    val game = current.game
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DeveloperGameVersion?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Управление игрой", style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = { editing = true }) { Text("Изменить название и описание") }
        Text("Версии", style = MaterialTheme.typography.titleMedium)
        if (current.versions.isEmpty()) Text("У игры пока нет версий")
        current.versions.forEach { version ->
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
        var description by remember { mutableStateOf(current.description) }
        DeveloperGameAction("Редактирование игры", "Сохранить",
            enabled = name.trim().length in 3..100 && description.trim().length in 10..2000,
            onClose = { editing = false },
            submit = { api.editDeveloperGame(game.id, name, description); onChange("Изменения сохранены") },
        ) { busy ->
            OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true, enabled = !busy)
            OutlinedTextField(description, { description = it }, label = { Text("Описание") },
                minLines = 3, maxLines = 5, enabled = !busy)
        }
    }
    deleting?.let { version ->
        DeveloperGameAction("Удалить версию?", "Удалить", enabled = true, onClose = { deleting = null },
            submit = { api.deleteDeveloperVersion(game.id, version.id); onChange("Версия удалена") },
        ) {
            Text("Версия «${version.name}» и её файлы будут удалены.")
            if (version.approved == true && current.versions.count { it.approved == true } == 1) {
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
