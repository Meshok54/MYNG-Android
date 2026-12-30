package ru.vlsu.myng.mobile

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val colors = darkColorScheme(
    primary = Color(0xFFB4F38F),
    onPrimary = Color(0xFF143109),
    background = Color(0xFF101716),
    surface = Color(0xFF131D1A),
    surfaceVariant = Color(0xFF25332E),
    onSurface = Color(0xFFF0F5EF),
)
private val genres = linkedMapOf(
    "" to "Все жанры", "action" to "Экшен", "adventure" to "Приключения", "rpg" to "Ролевые",
    "simulation" to "Симуляторы", "strategy" to "Стратегии", "sports" to "Спорт",
    "puzzle" to "Головоломки", "horror" to "Хоррор", "platformer" to "Платформеры",
    "sandbox" to "Песочницы", "visual_novel" to "Визуальные новеллы", "roguelike" to "Рогалики",
)
private val genreIcons = mapOf(
    "" to R.drawable.catalog_all,
    "action" to R.drawable.catalog_action,
    "adventure" to R.drawable.catalog_adventure,
    "rpg" to R.drawable.catalog_rpg,
    "simulation" to R.drawable.catalog_simulation,
    "strategy" to R.drawable.catalog_strategy,
    "sports" to R.drawable.catalog_sports,
    "puzzle" to R.drawable.catalog_puzzle,
    "horror" to R.drawable.catalog_horror,
    "platformer" to R.drawable.catalog_platformer,
    "sandbox" to R.drawable.catalog_sandbox,
    "visual_novel" to R.drawable.catalog_visual_novel,
    "roguelike" to R.drawable.catalog_roguelike,
)
private val sorts = linkedMapOf(
    "newest" to "Сначала новые", "oldest" to "Сначала старые",
    "rating_high" to "Высокий рейтинг", "rating_low" to "Низкий рейтинг", "popular" to "По просмотрам",
)
private val ratings = linkedMapOf("" to "Любой рейтинг", "1" to "1 и выше", "2" to "2 и выше",
    "3" to "3 и выше", "4" to "4 и выше", "5" to "Только 5")

class MainActivity : ComponentActivity() {
    private val catalog by viewModels<CatalogViewModel>()
    private val documentation by viewModels<DocsViewModel>()
    private val auth by viewModels<AuthViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = colors) {
                val state by catalog.state.collectAsStateWithLifecycle()
                val authState by auth.state.collectAsStateWithLifecycle()
                val collections = remember { CollectionsApi(auth) }
                val profileApi = remember { ProfileApi(auth) }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                val email = authState.account?.email
                LaunchedEffect(email, authState.loading && email == null) {
                    if (email == null) {
                        if (!authState.loading) ForegroundNotifications.clear(this@MainActivity)
                        return@LaunchedEffect
                    }
                    val context = this@MainActivity
                    if (ForegroundNotifications.shouldRequestPermission(context)) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    val seen = NotificationHistory()
                    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                        if (ForegroundNotifications.canPost(context)) {
                            ForegroundNotifications.watch(context, profileApi, seen)
                        }
                    }
                }
                var showCollections by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(authState.account, authState.loading) {
                    if (authState.account == null && !authState.loading) showCollections = false
                }
                var showDocumentation by rememberSaveable { mutableStateOf(false) }
                var showProfile by rememberSaveable { mutableStateOf(false) }
                var returnToProfile by rememberSaveable { mutableStateOf(false) }
                val screens = rememberSaveableStateHolder()
                if (showDocumentation) {
                    DocumentationScreen(documentation) { showDocumentation = false }
                } else if (showCollections && authState.account != null) {
                    CollectionsScreen(
                        collections,
                        onClose = { showCollections = false },
                        onOpenGame = { id ->
                            showCollections = false
                            showProfile = false
                            catalog.openGame(id)
                        },
                    )
                } else if (showProfile && authState.account != null) {
                    screens.SaveableStateProvider("profile-${authState.account?.email}") {
                        ProfileScreen(
                            profileApi,
                            onClose = { showProfile = false },
                            onOpenCollections = { showCollections = true },
                            onOpenGame = { id ->
                                returnToProfile = true
                                showProfile = false
                                catalog.openGame(id, profileApi.takeIf { authState.account?.role == "dev" })
                            },
                            onSignOut = auth::signOut,
                        )
                    }
                } else if (showProfile) {
                    AuthScreen(auth) { showProfile = false }
                } else {
                    screens.SaveableStateProvider("catalog") {
                        MyngScreen(
                            state, catalog, collections, profileApi, authState.account,
                            onOpenDocumentation = { showDocumentation = true },
                            onOpenProfile = { showProfile = true },
                            onCloseGame = {
                                catalog.closeGame()
                                if (returnToProfile && authState.account != null) showProfile = true
                                returnToProfile = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyngScreen(
    state: CatalogState,
    catalog: CatalogViewModel,
    collections: CollectionsApi,
    profileApi: ProfileApi,
    account: MyngAccount?,
    onOpenDocumentation: () -> Unit,
    onOpenProfile: () -> Unit,
    onCloseGame: () -> Unit,
) {
    val selectedId = state.selectedId
    var addingToCollection by rememberSaveable(selectedId) { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val ownerApi = profileApi.takeIf { account?.role == "dev" }
    BackHandler(enabled = selectedId != null, onBack = onCloseGame)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (selectedId == null) "MYNG" else "Карточка игры", fontWeight = FontWeight.Bold) },
                actions = {
                    if (selectedId == null) {
                        TextButton(onClick = onOpenDocumentation) { Text("Документация") }
                        TextButton(onClick = onOpenProfile) {
                            if (account == null) {
                                Text("Войти или\nзарегистрироваться", textAlign = TextAlign.Center)
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    RoleIcon(account.role, roleTitle(account.role))
                                    Text(account.username, Modifier.widthIn(max = 96.dp),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    if (selectedId != null) TextButton(onClick = onCloseGame) { Text("‹ Назад") }
                },
            )
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets)) {
            when {
                selectedId == null -> CatalogScreen(state, catalog)
                state.selected != null -> key(state.selected.id, account?.email) {
                    GameScreen(state.selected, profileApi, account,
                        onAddToCollection = { addingToCollection = true },
                        onLogin = onOpenProfile,
                        onChanged = { message ->
                            catalog.openGame(state.selected.id, ownerApi)
                            scope.launch { snackbar.showSnackbar(message) }
                        })
                }
                state.detailError != null -> StatusPanel(state.detailError) { catalog.openGame(selectedId, ownerApi) }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }
    if (addingToCollection && selectedId != null) {
        if (account != null) {
            AddGameToCollectionDialog(collections, selectedId, onClose = { addingToCollection = false }) {
                addingToCollection = false
                scope.launch { snackbar.showSnackbar("Добавлено в «" + it + "»") }
            }
        } else {
            AlertDialog(
                onDismissRequest = { addingToCollection = false },
                title = { Text("Вход в аккаунт") },
                text = { Text("Войдите, чтобы добавить игру в свою коллекцию.") },
                confirmButton = {
                    TextButton(onClick = { addingToCollection = false; onOpenProfile() }) { Text("Войти") }
                },
                dismissButton = {
                    TextButton(onClick = { addingToCollection = false }) { Text("Отмена") }
                },
            )
        }
    }
}

@Composable
private fun CatalogScreen(state: CatalogState, catalog: CatalogViewModel) {
    var search by rememberSaveable { mutableStateOf(state.filters.search) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        catalog.applyFilters(state.filters.copy(search = search.trim()))
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Каталог игр", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Название, описание или автор") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = submit) { Text("Найти") }
                OutlinedButton(onClick = { focus.clearFocus(); showFilters = true }) { Text("Фильтры") }
                if (!state.loading && state.error == null) {
                    Text("Игр: ${state.total}", modifier = Modifier.align(Alignment.CenterVertically))
                }
            }
            AppliedFilters(state.filters, catalog::applyFilters)
        }
        if (state.loading && state.items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.error == null && state.items.isEmpty()) {
            StatusPanel("Игры по этим параметрам не найдены.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.items, key = Game::id) { game ->
                    GameCard(game) { catalog.openGame(game.id) }
                }
                item {
                    when {
                        state.error != null -> StatusPanel(state.error, catalog::retryCatalog)
                        state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.page + 1 < state.totalPages ->
                            OutlinedButton(onClick = catalog::loadMore, modifier = Modifier.fillMaxWidth()) {
                                Text("Показать ещё")
                            }
                    }
                }
            }
        }
    }
    if (showFilters) {
        FiltersDialog(state.filters, onDismiss = { showFilters = false }) {
            showFilters = false
            catalog.applyFilters(it.copy(search = state.filters.search))
        }
    }
}

@Composable
private fun GameCard(game: Game, open: () -> Unit) {
    Card(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cover(game, Modifier.size(92.dp, 80.dp))
            Column(Modifier.weight(1f)) {
                Text(game.name, style = MaterialTheme.typography.titleLarge, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                if (game.developer.isNotBlank()) Text(game.developer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                GameGenre(game.genre)
                RatingStars(game.rating, game.reviewsCount)
                GameCounters(game.views, game.launches)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppliedFilters(filters: Filters, onChange: (Filters) -> Unit) {
    val active = buildList {
        genres[filters.genre]?.takeIf { filters.genre.isNotBlank() }?.let {
            add(it to filters.copy(genre = ""))
        }
        filters.tags.forEach { tag -> add("#$tag" to filters.copy(tags = filters.tags - tag)) }
        if (filters.developerUsername.isNotBlank()) {
            add("@${filters.developerUsername}" to filters.copy(developerUsername = ""))
        }
        ratings[filters.minRating]?.takeIf { filters.minRating.isNotBlank() }?.let {
            add("Рейтинг: $it" to filters.copy(minRating = ""))
        }
        val defaultSort = Filters().sort
        sorts[filters.sort]?.takeIf { filters.sort != defaultSort }?.let {
            add(it to filters.copy(sort = defaultSort))
        }
    }
    if (active.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(max = 144.dp).verticalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        active.forEach { (label, updated) -> RemovableFilter(label) { onChange(updated) } }
    }
}

@Composable
private fun RemovableFilter(label: String, onRemove: () -> Unit) {
    InputChip(selected = true, onClick = onRemove,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = { Text("×") })
}

@Composable
private fun FiltersDialog(current: Filters, onDismiss: () -> Unit, onApply: (Filters) -> Unit) {
    var genre by rememberSaveable { mutableStateOf(current.genre) }
    var tags by rememberSaveable { mutableStateOf(ArrayList(current.tags)) }
    var developer by rememberSaveable { mutableStateOf(current.developerUsername) }
    var rating by rememberSaveable { mutableStateOf(current.minRating) }
    var sort by rememberSaveable { mutableStateOf(current.sort) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Фильтры каталога") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("Жанр", genre, genres, genreIcons) { genre = it }
                TagPicker(tags, onAdd = { tags = ArrayList(tags + it) }, onRemove = { tags = ArrayList(tags - it) })
                val api = remember { GameApi() }
                SuggestionField(
                    value = developer,
                    onChange = { developer = it },
                    label = "Ник разработчика",
                    unavailable = "Не удалось загрузить разработчиков",
                    noMatches = "Нет подходящих разработчиков",
                    load = { api.developerSuggestions(it.removePrefix("@")) },
                    onChoose = { developer = it },
                    showOnEmpty = false,
                )
                Choice("Рейтинг", rating, ratings) { rating = it }
                Choice("Сортировка", sort, sorts) { sort = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(current.copy(genre = genre, tags = tags.toList(),
                developerUsername = developer.trim().removePrefix("@"), minRating = rating, sort = sort)) }) {
                Text("Применить")
            }
        },
        dismissButton = { TextButton(onClick = { onApply(Filters()) }) { Text("Сбросить фильтры") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagPicker(selected: List<String>, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    val api = remember { GameApi() }
    var query by rememberSaveable { mutableStateOf("") }
    if (selected.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            selected.forEach { tag -> RemovableFilter("#$tag") { onRemove(tag) } }
        }
    }
    SuggestionField(query, { query = it }, "Добавить тег",
        unavailable = "Не удалось загрузить теги",
        noMatches = "Нет подходящих тегов",
        load = { api.tagSuggestions(it).filterNot(selected::contains) },
        onChoose = { onAdd(it); query = "" })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestionField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    unavailable: String,
    noMatches: String,
    load: suspend (String) -> List<String>,
    onChoose: (String) -> Unit,
    showOnEmpty: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val query = value.trim()
    val show = expanded && (showOnEmpty || query.isNotEmpty())
    LaunchedEffect(query, show) {
        if (show) {
            loading = true
            message = null
            suggestions = emptyList()
            try {
                delay(200)
                suggestions = load(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = unavailable
            } finally {
                loading = false
            }
        }
    }
    ExposedDropdownMenuBox(expanded = show, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it); suggestions = emptyList(); expanded = true },
            label = { Text(label) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable).fillMaxWidth(),
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(show) },
        )
        ExposedDropdownMenu(expanded = show, onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 220.dp)) {
            if (suggestions.isEmpty()) {
                DropdownMenuItem(text = { Text(message ?: if (loading) "Поиск…" else noMatches) },
                    onClick = {}, enabled = false)
            }
            suggestions.forEach { result ->
                DropdownMenuItem(text = { Text(result) }, onClick = {
                    expanded = false
                    onChoose(result)
                })
            }
        }
    }
}

@Composable
private fun Choice(label: String, value: String, options: Map<String, String>,
                   icons: Map<String, Int> = emptyMap(), select: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            icons[value]?.let {
                Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text("$label: ${options[value].orEmpty()}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp)) {
            options.forEach { (key, title) ->
                val icon = icons[key]
                DropdownMenuItem(text = { Text(title) }, onClick = { select(key); expanded = false },
                    leadingIcon = if (icon == null) null else ({
                        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
                    }))
            }
        }
    }
}

@Composable
private fun GameScreen(
    game: Game,
    api: ProfileApi,
    account: MyngAccount?,
    onAddToCollection: () -> Unit,
    onLogin: () -> Unit,
    onChanged: (String) -> Unit,
) {
    var status by remember { mutableStateOf<ReviewStatus?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var failure by remember { mutableStateOf<String?>(null) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var reporting by remember { mutableStateOf<Review?>(null) }
    var editing by remember { mutableStateOf<Review?>(null) }
    var deleting by remember { mutableStateOf<Review?>(null) }
    LaunchedEffect(retry) {
        if (account != null && game.published) {
            failure = null
            try {
                status = api.reviewStatus(game.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failure = profileError(error)
            }
        }
    }
    if (writing) {
        ReviewDialog(null, onClose = { writing = false }, submit = { rating, text ->
            api.publishReview(game.id, rating, text)
        }) {
            writing = false
            onChanged("Отзыв опубликован")
        }
    }
    reporting?.let { review ->
        ReportDialog(review, onClose = { reporting = null }) {
            api.reportReview(game.id, review.id)
            reporting = null
            onChanged("Жалоба отправлена")
        }
    }
    editing?.let { review ->
        ReviewDialog(
            OwnReview(review.id, game.id, game.name, review.rating, review.text, null, false),
            onClose = { editing = null }, submit = { rating, text -> api.editReview(review.id, rating, text) },
        ) {
            editing = null
            onChanged("Отзыв изменён")
        }
    }
    deleting?.let { review ->
        ReviewDeleteDialog(api, review.id, game.name, onClose = { deleting = null }) {
            deleting = null
            onChanged("Отзыв удалён")
        }
    }
    val actions = status
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Cover(game, Modifier.fillMaxWidth().aspectRatio(2f))
            Spacer(Modifier.height(12.dp))
            Text(game.name, style = MaterialTheme.typography.headlineMedium)
            if (game.published) {
                OutlinedButton(onClick = onAddToCollection) { Text("В коллекцию") }
            } else {
                Text("Игра пока не опубликована")
            }
            if (game.developer.isNotBlank()) Text("Автор: ${game.developer}")
            GameGenre(game.genre)
            game.releaseDate?.let { Text("Публикация: ${it.take(10)}") }
            RatingStars(game.rating, game.reviewsCount)
            GameCounters(game.views, game.launches)
            if (game.tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(game.tags.joinToString(" · "), color = MaterialTheme.colorScheme.primary)
            }
            if (game.description.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text("Об игре", style = MaterialTheme.typography.titleLarge)
                Text(game.description)
            }
        }
        if (account?.role == "dev" && (actions?.developer == true || !game.published)) {
            developerControls(api, game.id, onChanged)
        }
        item {
            Text("Последние отзывы", style = MaterialTheme.typography.titleLarge)
            when {
                !game.published -> Unit
                account == null -> TextButton(onClick = onLogin) { Text("Войти, чтобы оставить отзыв") }
                failure != null -> {
                    Text(failure.orEmpty(), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { retry++ }) { Text("Повторить") }
                }
                actions == null -> LinearProgressIndicator()
                actions.ownId != null -> Text("Ваш отзыв доступен в профиле")
                !actions.developer -> Button(onClick = { writing = true }) { Text("Оставить отзыв") }
            }
        }
        if (game.reviews.isEmpty()) item { Text("Отзывов пока нет.") }
        items(game.reviews) { review ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProfileAvatar(review.author, review.avatar, null, Modifier.size(36.dp))
                        Column {
                            Text(review.author, fontWeight = FontWeight.SemiBold)
                            RatingStars(review.rating.toDouble())
                        }
                    }
                    if (review.text.isNotBlank()) Text(review.text)
                    if (actions?.ownId == review.id) {
                        Row {
                            TextButton(onClick = { editing = review }) { Text("Редактировать") }
                            TextButton(onClick = { deleting = review }) { Text("Удалить") }
                        }
                    } else if (actions != null) {
                        if (review.id in actions.reported) {
                            Text("Жалоба отправлена", style = MaterialTheme.typography.bodySmall)
                        } else {
                            TextButton(onClick = { reporting = review }) { Text("Пожаловаться") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportDialog(review: Review, onClose: () -> Unit, submit: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!sending) onClose() },
        title = { Text("Пожаловаться на отзыв?") },
        text = {
            Column {
                Text(review.author, fontWeight = FontWeight.SemiBold)
                Text(review.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !sending, onClick = {
                sending = true
                scope.launch {
                    try {
                        submit()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = if (failure is ApiError && failure.status == 409)
                            "Вы уже жаловались на этот отзыв" else profileError(failure)
                    } finally {
                        sending = false
                    }
                }
            }) { Text("Отправить жалобу") }
        },
        dismissButton = { TextButton(enabled = !sending, onClick = onClose) { Text("Отмена") } },
    )
}

@Composable
private fun Cover(game: Game, modifier: Modifier) = GameCover(game.name, game.cover, modifier)

@Composable
internal fun GameCover(name: String, cover: String?, modifier: Modifier) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = cover) {
        value = withContext(Dispatchers.Default) {
            val encoded = cover ?: return@withContext null
            try {
                val bytes = Base64.decode(encoded.substringAfter(','), Base64.DEFAULT)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1200) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample })
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image.asImageBitmap(), contentDescription = "Обложка игры $name",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Text(name.take(1), style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun StatusPanel(text: String, retry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text)
        if (retry != null) TextButton(onClick = retry) { Text("Повторить") }
    }
}

@Composable
private fun GameGenre(genre: String) {
    if (genre.isBlank()) return
    val title = genres[genre] ?: return
    val icon = genreIcons[genre] ?: return
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
