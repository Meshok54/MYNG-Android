package ru.vlsu.myng.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class AdminUser(val id: Int, val username: String, val email: String, val role: String,
                              val banned: Boolean, val self: Boolean)
internal data class AdminUserPage(val users: List<AdminUser>, val hasNext: Boolean)

private val roles = listOf("user", "dev", "mod", "admin")
private val durations = linkedMapOf(1 to "1 час", 3 to "3 часа", 6 to "6 часов", 12 to "12 часов",
    24 to "24 часа", 72 to "3 дня", 168 to "7 дней", 720 to "30 дней", 0 to "Бессрочно")

@Composable
internal fun AdminUsersScreen(api: ProfileApi, selectedId: Int?, onOpen: (Int) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var appliedSearch by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    if (selectedId != null) {
        key(selectedId) { AdminUserDetails(api, selectedId) }
        return
    }

    var users by remember { mutableStateOf<List<AdminUser>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    var hasNext by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val searchUsers: () -> Unit = {
        focus.clearFocus()
        appliedSearch = search.trim()
        page = 0
        reload++
    }

    LaunchedEffect(appliedSearch, role, status, page, reload) {
        loading = true
        error = null
        try {
            val result = api.adminUsers(page, appliedSearch, role, status)
            users = if (page == 0) result.users else (users + result.users).distinctBy(AdminUser::id)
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
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(search, { search = it }, Modifier.weight(1f), singleLine = true,
                    label = { Text("Ник или почта") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { searchUsers() }))
                TextButton(onClick = searchUsers) { Text("Найти") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AdminChoice(if (role.isEmpty()) "Все роли" else roleTitle(role),
                    listOf("" to "Все роли") + roles.map { it to roleTitle(it) }) { role = it; page = 0 }
                val options = listOf("" to "Все статусы", "active" to "Активные", "blocked" to "Заблокированные")
                AdminChoice(options.first { it.first == status }.second, options) { status = it; page = 0 }
            }
        }
        items(users, key = AdminUser::id) { user ->
            OutlinedCard(onClick = { onOpen(user.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) { UserSummary(user) }
            }
        }
        item {
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                error != null -> AdminError(error.orEmpty()) { reload++ }
                users.isEmpty() -> Text("Пользователи не найдены")
                hasNext -> OutlinedButton(onClick = { page++ }) { Text("Показать ещё") }
            }
        }
    }
}

private enum class UserAction(val title: String, val button: String) {
    Ban("Заблокировать пользователя?", "Заблокировать"),
    Unban("Снять блокировку?", "Разблокировать"),
    Warning("Выдать предупреждение?", "Выдать предупреждение"),
    Role("Изменить роль пользователя?", "Сохранить роль"),
}

@Composable
private fun AdminUserDetails(api: ProfileApi, id: Int) {
    var user by remember { mutableStateOf<AdminUser?>(null) }
    var action by rememberSaveable { mutableStateOf<UserAction?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, refresh) {
        loading = true
        error = null
        try {
            user = api.adminUser(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        } finally {
            loading = false
        }
    }

    val current = user
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { item { AdminError(it) { refresh++ } } }
        if (current != null) {
            item { UserSummary(current) }
            note?.let { item { Text(it, color = MaterialTheme.colorScheme.primary) } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (current.banned || (!current.self && current.role != "admin")) {
                        val option = if (current.banned) UserAction.Unban else UserAction.Ban
                        OutlinedButton(onClick = { action = option }, enabled = !loading) { Text(option.button) }
                    }
                    OutlinedButton(onClick = { action = UserAction.Warning }, enabled = !loading) {
                        Text(UserAction.Warning.button)
                    }
                    if (!current.self) {
                        OutlinedButton(onClick = { action = UserAction.Role }, enabled = !loading) { Text("Изменить роль") }
                    }
                }
            }
        }
    }
    val selected = action
    if (selected != null && current != null) {
        AdminActionDialog(api, current, selected, onClose = { action = null }) { message ->
            action = null
            note = message
            refresh++
        }
    }
}

@Composable
private fun UserSummary(user: AdminUser) {
    Text(user.username, style = MaterialTheme.typography.titleMedium)
    Text(user.email)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RoleIcon(user.role)
        Text(roleTitle(user.role))
    }
    Text(if (user.banned) "Заблокирован" else "Активен",
        color = if (user.banned) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
}

@Composable
private fun AdminActionDialog(api: ProfileApi, user: AdminUser, action: UserAction, onClose: () -> Unit,
                              onDone: (String) -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    var hours by rememberSaveable { mutableIntStateOf(24) }
    var role by rememberSaveable { mutableStateOf(user.role) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val needsReason = action == UserAction.Ban || action == UserAction.Warning
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(action.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(user.username)
                if (needsReason) OutlinedTextField(reason, { if (it.length <= 255) reason = it },
                    label = { Text("Причина") }, enabled = !busy, minLines = 2, maxLines = 5)
                if (action == UserAction.Ban) {
                    AdminChoice(durations.getValue(hours), durations.map { it.key to it.value }, !busy) { hours = it }
                }
                if (action == UserAction.Role) {
                    AdminChoice(roleTitle(role), roles.map { it to roleTitle(it) }, !busy) { role = it }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && (!needsReason || reason.isNotBlank()) && (action != UserAction.Role || role != user.role),
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val message = when (action) {
                                UserAction.Ban -> {
                                    api.banUser(user.id, reason.trim(), hours.takeIf { it > 0 })
                                    "Пользователь заблокирован"
                                }
                                UserAction.Unban -> {
                                    api.unbanUser(user.id)
                                    "Блокировка снята"
                                }
                                UserAction.Warning -> {
                                    api.warnUser(user.id, reason.trim())
                                    "Предупреждение выдано"
                                }
                                UserAction.Role -> {
                                    api.changeUserRole(user.id, role)
                                    "Роль изменена"
                                }
                            }
                            onDone(message)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            error = profileError(failure)
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(action.button) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Отмена") } },
    )
}

@Composable
private fun <T> AdminChoice(label: String, options: List<Pair<T, String>>, enabled: Boolean = true, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) { Text(label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; onSelect(value) })
            }
        }
    }
}

@Composable
private fun AdminError(message: String, onRetry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onRetry) { Text("Повторить") }
    }
}
