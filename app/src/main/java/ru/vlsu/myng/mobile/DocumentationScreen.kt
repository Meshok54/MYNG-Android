package ru.vlsu.myng.mobile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.image.ImagesPlugin
import io.noties.markwon.image.destination.ImageDestinationProcessorRelativeToAbsolute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DocumentationScreen(viewModel: DocsViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val back = { if (state.canGoBack) viewModel.goBack() else onClose() }
    BackHandler(onBack = back)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Документация") },
                navigationIcon = {
                    TextButton(onClick = back) {
                        Text(if (state.canGoBack) "‹ Назад" else "‹ Каталог")
                    }
                },
                actions = {
                    if (state.canGoBack) {
                        TextButton(onClick = viewModel::goHome) { Text("Главная") }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null -> Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.error.orEmpty())
                    TextButton(onClick = viewModel::reload) { Text("Повторить") }
                }
                else -> key(state.url) {
                    MarkdownPage(state.markdown.orEmpty(), state.url) { href ->
                        when (val link = DocsLinks.resolve(state.url, href)) {
                            is DocsLink.Page -> viewModel.openPage(link.uri)
                            is DocsLink.External -> try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.uri.toString())))
                            } catch (_: ActivityNotFoundException) {
                                // На устройстве может не быть браузера.
                            }
                            null -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownPage(markdown: String, url: java.net.URI, onLinkClick: (String) -> Unit) {
    val context = LocalContext.current
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()
    val currentClick by rememberUpdatedState(onLinkClick)
    val markwon = remember(url, context) {
        Markwon.builder(context)
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(TablePlugin.create(context))
            .usePlugin(ImagesPlugin.create())
            .usePlugin(object : AbstractMarkwonPlugin() {
                override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
                    builder.imageDestinationProcessor(
                        ImageDestinationProcessorRelativeToAbsolute.create(url.resolve(".").toString())
                    )
                    builder.linkResolver { _, href -> currentClick(href) }
                }
            })
            .build()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                TextView(ctx).apply {
                    textSize = 16f
                    setLineSpacing(0f, 1.2f)
                }
            },
            update = { view ->
                view.setTextColor(textColor)
                view.setLinkTextColor(linkColor)
                if (markdown != view.tag) {
                    markwon.setMarkdown(view, markdown)
                    view.tag = markdown
                }
            },
        )
    }
}
