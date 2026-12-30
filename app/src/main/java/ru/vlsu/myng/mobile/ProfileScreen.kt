package ru.vlsu.myng.mobile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ProfilePage(val title: String) {
    Home("Профиль"), Edit("Редактирование профиля"), Reviews("Мои отзывы"), News("Уведомления"),
    DeveloperGames("Мои игры"),
    AdminUsers("Пользователи"),
    Moderation("Очередь модерации"),
    DeveloperApplication("Заявка на роль разработчика"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileScreen(
    api: ProfileApi,
    onClose: () -> Unit,
    onOpenCollections: () -> Unit,
    onOpenGame: (Int) -> Unit,
    onSignOut: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(ProfilePage.Home) }
    var details by remember { mutableStateOf<ProfileDetails?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) {
        loading = true
        problem = null
        try {
            details = api.profile()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            problem = profileError(error)
        } finally {
            loading = false
        }
    }
    var selectedModeration by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedUser by rememberSaveable { mutableStateOf<Int?>(null) }
    val back = {
        when {
            selectedUser != null -> selectedUser = null
            selectedModeration != null -> selectedModeration = null
            page == ProfilePage.Home -> onClose()
            else -> page = ProfilePage.Home
        }
    }
    BackHandler(onBack = back)
    val profile = details
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(page.title) },
            navigationIcon = {
                TextButton(onClick = back) { Text(if (page == ProfilePage.Home) "‹ Каталог" else "‹ Назад") }
            },
        )
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (page) {
                ProfilePage.Home -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    problem?.let { ProfileProblem(it) { refresh++ } }
                    if (profile != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            ProfileAvatar(profile.username, profile.avatar, null)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(profile.username, style = MaterialTheme.typography.headlineSmall)
                                Text(profile.email, style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    RoleIcon(profile.role)
                                    Text(roleTitle(profile.role), color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        Text("О себе", style = MaterialTheme.typography.titleMedium)
                        Text(profile.about.ifBlank { "Описание пока не добавлено." })
                        Button(onClick = { page = ProfilePage.Edit }, modifier = Modifier.fillMaxWidth()) {
                            Text("Редактировать профиль")
                        }
                    }
                    OutlinedButton(onClick = onOpenCollections, modifier = Modifier.fillMaxWidth()) {
                        Text("Мои коллекции")
                    }
                    OutlinedButton(onClick = { page = ProfilePage.Reviews }, modifier = Modifier.fillMaxWidth()) {
                        Text("Мои отзывы")
                    }
                    OutlinedButton(onClick = { page = ProfilePage.News }, modifier = Modifier.fillMaxWidth()) {
                        Text("Уведомления")
                    }
                    if (profile?.role == "admin") {
                        OutlinedButton(onClick = { page = ProfilePage.AdminUsers },
                            modifier = Modifier.fillMaxWidth()) { Text("Пользователи") }
                    }
                    if (profile?.role == "mod" || profile?.role == "admin") {
                        OutlinedButton(onClick = { page = ProfilePage.Moderation },
                            modifier = Modifier.fillMaxWidth()) { Text("Очередь модерации") }
                    }
                    if (profile?.role == "dev") {
                        OutlinedButton(onClick = { page = ProfilePage.DeveloperGames },
                            modifier = Modifier.fillMaxWidth()) { Text("Мои игры") }
                    }
                    if (profile?.role == "user") {
                        OutlinedButton(onClick = { page = ProfilePage.DeveloperApplication },
                            modifier = Modifier.fillMaxWidth()) {
                            Text("Стать разработчиком")
                        }
                    }
                    TextButton(onClick = onSignOut) { Text("Выйти из аккаунта") }
                }
                ProfilePage.Edit -> if (profile != null) EditProfile(api, profile) {
                    details = it
                    page = ProfilePage.Home
                }
                ProfilePage.AdminUsers -> if (profile?.role == "admin") {
                    AdminUsersScreen(api, selectedUser) { selectedUser = it }
                }
                ProfilePage.Moderation -> if (profile?.role == "mod" || profile?.role == "admin") {
                    ModerationScreen(api, selectedModeration) { selectedModeration = it }
                }
                ProfilePage.Reviews -> ReviewsPanel(api, onOpenGame)
                ProfilePage.News -> NotificationsPanel(api)
                ProfilePage.DeveloperGames -> if (profile?.role == "dev") {
                    DeveloperGames(api, onOpenGame)
                }
                ProfilePage.DeveloperApplication -> if (profile?.role == "user") DeveloperApplicationPanel(api)
            }
        }
    }
}

@Composable
private fun DeveloperApplicationPanel(api: ProfileApi) {
    var githubUsername by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var pending by remember { mutableStateOf<Boolean?>(null) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    LaunchedEffect(retry) {
        loading = true
        error = null
        try {
            pending = api.developerApplicationPending()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        } finally {
            loading = false
        }
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (loading || sending) LinearProgressIndicator(Modifier.fillMaxWidth())
        when (pending) {
            true -> {
                Text("Заявка на рассмотрении", style = MaterialTheme.typography.titleLarge)
                Text("Решение появится в разделе «Уведомления».")
            }
            false -> {
                OutlinedTextField(githubUsername, { githubUsername = it }, Modifier.fillMaxWidth(),
                    label = { Text("Имя пользователя GitHub") }, singleLine = true, enabled = !sending)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(),
                    label = { Text("Расскажите о себе как о разработчике") }, minLines = 4, enabled = !sending)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    enabled = !sending && githubUsername.isNotBlank() && text.isNotBlank(),
                    onClick = {
                        focus.clearFocus()
                        sending = true
                        error = null
                        scope.launch {
                            try {
                                api.submitDeveloperApplication(githubUsername, text)
                                pending = true
                                githubUsername = ""
                                text = ""
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                error = profileError(failure)
                            } finally {
                                sending = false
                            }
                        }
                    },
                ) { Text("Отправить заявку") }
            }
            null -> error?.let { ProfileProblem(it) { retry++ } }
        }
    }
}

@Composable
private fun EditProfile(api: ProfileApi, profile: ProfileDetails, onSaved: (ProfileDetails) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var username by rememberSaveable { mutableStateOf(profile.username) }
    var about by rememberSaveable { mutableStateOf(profile.about) }
    var avatar by remember { mutableStateOf<ByteArray?>(null) }
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    var loadingPhoto by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            loadingPhoto = true
            error = null
            scope.launch {
                try {
                    cropSource = withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error("Не удалось открыть выбранное фото.")
                        input.use { stream ->
                            val result = ByteArrayOutputStream()
                            val chunk = ByteArray(8192)
                            var size = stream.read(chunk)
                            while (size != -1) {
                                require(result.size() + size <= 4 * 1024 * 1024) { "Размер фото больше 4 МБ." }
                                result.write(chunk, 0, size)
                                size = stream.read(chunk)
                            }
                            decodeCropPhoto(result.toByteArray())
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.message ?: "Не удалось прочитать фото."
                } finally {
                    loadingPhoto = false
                }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(username, profile.avatar, avatar)
            Column {
                OutlinedButton(onClick = { picker.launch("image/*") }, enabled = !saving && !loadingPhoto) {
                    Text("Выбрать аватар")
                }
                Text("До 4 МБ", style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(username, { if (it.length <= 20) username = it },
            Modifier.fillMaxWidth(), label = { Text("Ник") }, singleLine = true, enabled = !saving)
        OutlinedTextField(about, { if (it.length <= 255) about = it },
            Modifier.fillMaxWidth(), label = { Text("О себе") }, minLines = 3, enabled = !saving)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (saving || loadingPhoto) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(
            enabled = username.isNotBlank() && !saving && !loadingPhoto,
            onClick = {
                focus.clearFocus()
                saving = true
                error = null
                scope.launch {
                    try {
                        onSaved(api.update(username, about, avatar))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = profileError(failure)
                    } finally {
                        saving = false
                    }
                }
            },
        ) { Text("Сохранить профиль") }
    }
    cropSource?.let { photo ->
        AvatarCropDialog(photo, onCancel = { cropSource = null }) { area ->
            loadingPhoto = true
            cropSource = null
            scope.launch {
                try {
                    avatar = withContext(Dispatchers.Default) { cropAvatar(photo, area) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = "Не удалось обрезать фото."
                } finally {
                    loadingPhoto = false
                }
            }
        }
    }
}

@Composable
private fun ReviewsPanel(api: ProfileApi, onOpenGame: (Int) -> Unit) {
    var items by remember { mutableStateOf<List<OwnReview>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<OwnReview?>(null) }
    var deleting by remember { mutableStateOf<OwnReview?>(null) }
    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            items = api.reviews()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        } finally {
            loading = false
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { message -> item { ProfileProblem(message) { refresh++ } } }
        if (items?.isEmpty() == true && !loading && error == null) item { Text("У вас пока нет отзывов.") }
        items(items.orEmpty(), key = OwnReview::id) { review ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GameCover(review.gameName, review.gameCover, Modifier.size(48.dp, 40.dp))
                        TextButton(onClick = { onOpenGame(review.gameId) }) { Text(review.gameName) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        RatingStars(review.rating.toDouble())
                        review.createdAt?.let { Text(it.take(10), style = MaterialTheme.typography.bodySmall) }
                    }
                    Text(review.text)
                    if (review.hidden) Text("Скрыт модерацией", color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { edit = review }, enabled = !loading) {
                            Text("Редактировать")
                        }
                        TextButton(onClick = { deleting = review }, enabled = !loading) {
                            Text("Удалить")
                        }
                    }
                }
            }
        }
    }
    edit?.let { review ->
        ReviewDialog(review, onClose = { edit = null }, submit = { rating, text ->
            api.editReview(review.id, rating, text)
        }) {
            edit = null
            refresh++
        }
    }
    deleting?.let { review ->
        ReviewDeleteDialog(api, review.id, review.gameName, onClose = { deleting = null }) {
            items = items?.filterNot { it.id == review.id }
            deleting = null
            refresh++
        }
    }
}

@Composable
internal fun ReviewDeleteDialog(api: ProfileApi, id: Int, gameName: String, onClose: () -> Unit, onDeleted: () -> Unit) {
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!deleting) onClose() },
        title = { Text("Удалить отзыв?") },
        text = {
            Column {
                Text(gameName)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !deleting, onClick = {
                deleting = true
                scope.launch {
                    try {
                        api.deleteReview(id)
                        onDeleted()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = profileError(failure)
                    } finally {
                        deleting = false
                    }
                }
            }) { Text("Удалить отзыв") }
        },
        dismissButton = { TextButton(enabled = !deleting, onClick = onClose) { Text("Отмена") } },
    )
}

@Composable
internal fun ReviewDialog(
    review: OwnReview?,
    onClose: () -> Unit,
    submit: suspend (Int, String) -> Unit,
    onSaved: () -> Unit,
) {
    var rating by rememberSaveable { mutableIntStateOf(review?.rating ?: 0) }
    var text by rememberSaveable { mutableStateOf(review?.text.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text(if (review == null) "Оставить отзыв" else "Редактировать отзыв") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Оценка")
                StarPicker(rating, enabled = !saving) { rating = it }
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3,
                    label = { Text("Текст отзыва") }, supportingText = { Text("От 10 символов") }, enabled = !saving)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = rating in 1..5 && text.trim().length >= 10 && !saving, onClick = {
                saving = true
                error = null
                scope.launch {
                    try {
                        submit(rating, text)
                        onSaved()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = profileError(failure)
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (review == null) "Опубликовать" else "Сохранить отзыв") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onClose) { Text("Отмена") } },
    )
}

@Composable
private fun NotificationsPanel(api: ProfileApi) {
    var notifications by remember { mutableStateOf<List<ProfileNotification>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            notifications = api.notifications()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = profileError(failure)
        } finally {
            loading = false
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { message -> item { ProfileProblem(message) { refresh++ } } }
        if (notifications?.isEmpty() == true && !loading && error == null) item { Text("Уведомлений пока нет.") }
        items(notifications.orEmpty(), key = ProfileNotification::id) { notification ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(when (notification.type) {
                        "warning" -> "Предупреждение"
                        "moderation" -> "Модерация"
                        "news" -> "Новости"
                        else -> "Система"
                    }, style = MaterialTheme.typography.titleMedium)
                    Text(notification.text)
                    notification.createdAt?.let { Text(it.take(10), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun ProfileProblem(message: String, retry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = retry) { Text("Повторить") }
    }
}

@Composable
internal fun ProfileAvatar(username: String, encoded: String?, local: ByteArray?, modifier: Modifier = Modifier.size(84.dp)) {
    val image by produceState<Bitmap?>(null, encoded, local) {
        value = withContext(Dispatchers.Default) {
            val bytes = local ?: encoded?.let { runCatching { Base64.decode(it.substringAfter(','), Base64.DEFAULT) }.getOrNull() }
            bytes?.let(::decodeAvatar)
        }
    }
    Box(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        val picture = image
        if (picture == null) {
            Text(username.take(1).uppercase(), style = MaterialTheme.typography.headlineMedium)
        } else {
            Image(picture.asImageBitmap(), "Аватар профиля", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

private fun decodeAvatar(bytes: ByteArray): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > 600) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

internal fun profileError(error: Exception): String = when (error) {
    is ApiError -> error.serverMessage ?: "Сервер отклонил запрос (" + error.status + ")."
    else -> "Не удалось выполнить запрос. Проверьте подключение к MYNG."
}

internal fun roleTitle(role: String): String = when (role) {
    "user" -> "Пользователь"
    "dev" -> "Разработчик"
    "mod" -> "Модератор"
    "admin" -> "Администратор"
    else -> role
}
