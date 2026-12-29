package ru.vlsu.myng.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollectionsScreen(
    api: CollectionsApi,
    onClose: () -> Unit,
    onOpenGame: (Int) -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var collections by remember { mutableStateOf<List<CollectionSummary>>(emptyList()) }
    var detail by remember { mutableStateOf<CollectionDetail?>(null) }
    var changing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val shown = detail?.takeIf { it.id == selectedId }

    LaunchedEffect(selectedId, refresh) {
        loading = true
        error = null
        val id = selectedId
        try {
            if (id == null) {
                collections = api.list()
                detail = null
            } else {
                detail = api.detail(id)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = collectionError(failure)
        } finally {
            loading = false
        }
    }

    val back = {
        if (!changing) {
            if (selectedId != null) selectedId = null else onClose()
        }
    }
    BackHandler(onBack = back)

    fun change(action: suspend () -> Unit) {
        if (changing || loading) return
        changing = true
        error = null
        scope.launch {
            try {
                action()
                refresh++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = collectionError(failure)
            } finally {
                changing = false
            }
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(shown?.name ?: "Мои коллекции", maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            navigationIcon = {
                TextButton(onClick = back, enabled = !changing) {
                    Text(if (selectedId == null) "‹ Профиль" else "‹ Назад")
                }
            },
        )
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (loading || changing) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { refresh++ }, enabled = !loading && !changing) { Text("Обновить") }
            }
            if (selectedId == null) {
                Button(onClick = { creating = true }, enabled = !loading) { Text("Создать коллекцию") }
                if (!loading && error == null && collections.isEmpty()) Text("У вас пока нет коллекций.")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(collections, key = CollectionSummary::id) { collection ->
                        Card(onClick = { selectedId = collection.id }, enabled = !loading && !changing,
                            modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(collection.name, style = MaterialTheme.typography.titleMedium)
                                CollectionCovers(collection.preview)
                            }
                        }
                    }
                }
            } else if (shown != null) {
                OutlinedButton(onClick = { confirmingDelete = true }, enabled = !loading && !changing) {
                    Text("Удалить коллекцию")
                }
                if (!loading && error == null && shown.games.isEmpty()) Text("В коллекции пока нет игр.")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown.games, key = CollectionGame::id) { game ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(8.dp)) {
                                GameCover(game.name, game.cover, Modifier.size(56.dp, 44.dp))
                                TextButton(onClick = { onOpenGame(game.id) },
                                    enabled = !loading && !changing, modifier = Modifier.weight(1f)) {
                                    Text(game.name)
                                }
                                TextButton(onClick = { change { api.remove(shown.id, game.id) } },
                                    enabled = !loading && !changing) { Text("Убрать") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        CollectionNameDialog(api, onClose = { creating = false }) {
            creating = false
            selectedId = it
        }
    }
    if (confirmingDelete && shown != null) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Удалить коллекцию?") },
            text = { Text("«" + shown.name + "» будет удалена. Игры останутся в каталоге.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    change { api.delete(shown.id); selectedId = null }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun CollectionCovers(games: List<CollectionGame>) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(46.dp)) {
        val width = minOf(56.dp, maxWidth)
        val step = if (games.size > 1) minOf(46.dp, (maxWidth - width) / (games.size - 1)) else 0.dp
        games.forEachIndexed { index, game ->
            val shape = MaterialTheme.shapes.small
            GameCover(game.name, game.cover,
                Modifier.offset(x = step * index).size(width, 46.dp).clip(shape)
                    .border(1.dp, MaterialTheme.colorScheme.surface, shape))
        }
    }
}

@Composable
internal fun AddGameToCollectionDialog(
    api: CollectionsApi,
    gameId: Int,
    onClose: () -> Unit,
    onAdded: (String) -> Unit,
) {
    var collections by remember { mutableStateOf<List<CollectionSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }
    var allSaved by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(gameId, refresh) {
        loading = true
        error = null
        try {
            collections = api.list(gameId)
            allSaved = collections.isEmpty() && api.list().isNotEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = collectionError(failure)
        } finally {
            loading = false
        }
    }

    if (creating) {
        CollectionNameDialog(api, onClose = { creating = false }) {
            creating = false
            refresh++
        }
        return
    }

    AlertDialog(
        onDismissRequest = { if (!adding) onClose() },
        title = { Text("Добавить в коллекцию") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loading || adding) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!loading && error == null && collections.isEmpty()) {
                    Text(if (allSaved) "Игра уже есть во всех ваших коллекциях." else "Создайте первую коллекцию.")
                }
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(collections, key = CollectionSummary::id) { collection ->
                        TextButton(
                            enabled = !loading && !adding,
                            onClick = {
                                adding = true
                                error = null
                                scope.launch {
                                    try {
                                        api.add(collection.id, gameId)
                                        onAdded(collection.name)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        error = collectionError(failure)
                                    } finally {
                                        adding = false
                                    }
                                }
                            },
                        ) { Text(collection.name) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { creating = true }, enabled = !loading && !adding) { Text("Создать коллекцию") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !adding) { Text("Закрыть") } },
    )
}

@Composable
private fun CollectionNameDialog(api: CollectionsApi, onClose: () -> Unit, onCreated: (Int) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text("Новая коллекция") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { if (it.length <= 255) name = it }, singleLine = true,
                    enabled = !saving, label = { Text("Название") })
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !saving, onClick = {
                saving = true
                error = null
                scope.launch {
                    try {
                        onCreated(api.create(name))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = collectionError(failure)
                    } finally {
                        saving = false
                    }
                }
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !saving) { Text("Отмена") } },
    )
}

private fun collectionError(error: Exception): String = when (error) {
    is ApiError -> error.serverMessage ?: "Не удалось выполнить запрос (" + error.status + ")."
    else -> "Не удалось загрузить коллекции. Проверьте подключение."
}
