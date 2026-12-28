package dev.eljurx.ui.messages

import dev.eljurx.ui.theme.appScaffoldColor
import dev.eljurx.ui.theme.appTopBarColors
import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.ui.Loadable
import dev.eljurx.data.MessagePreview
import dev.eljurx.data.HomeworkFile
import dev.eljurx.ui.homework.AttachmentDialog
import dev.eljurx.ui.homework.FileRow
import dev.eljurx.ui.linkify
import dev.eljurx.ui.loadData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen() {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository
    val scope = rememberCoroutineScope()

    val online by app.connectivity.online.collectAsState()
    val revision = dev.eljurx.ui.LocalRevision.current
    var inbox by remember(revision) { mutableStateOf(InboxPages()) }
    var query by rememberSaveable { mutableStateOf("") }
    var requestedPage by remember { mutableIntStateOf(1) }
    var retry by remember { mutableIntStateOf(0) }
    val searching = query.isNotBlank()
    var loading by remember(searching, requestedPage, retry) { mutableStateOf(false) }
    var error by remember(searching, requestedPage, retry) { mutableStateOf<String?>(null) }
    var openMessage by remember { mutableStateOf<MessagePreview?>(null) }
    val list by androidx.compose.runtime.produceState(inbox.messages, inbox, query) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { inbox.matching(query) }
    }
    val scroll = rememberLazyListState()

    LaunchedEffect(query) {
        if (searching || scroll.firstVisibleItemIndex > 0) scroll.scrollToItem(0)
    }
    LaunchedEffect(searching, requestedPage, retry, revision) {
        error = null
        if (searching) delay(300)
        try {
            while (true) {
                val page = inbox.nextPage ?: break
                if (!searching && page > requestedPage) break
                loading = true
                val previous = inbox
                dev.eljurx.data.loadSavedFirst({ repo.messages(page) }) { (messages, total) ->
                    inbox = previous.append(messages, total)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Не удалось загрузить сообщения"
        } finally {
            loading = false
        }
    }

    Scaffold(containerColor = appScaffoldColor(), contentColor = MaterialTheme.colorScheme.onBackground, topBar = {
        TopAppBar(colors = appTopBarColors(), title = { Text("Сообщения") })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Поиск во входящих") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Очистить поиск") } }
                } else null,
            )
            Spacer(Modifier.height(8.dp))
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (searching && inbox.nextPage != null && error == null) {
                Text("Ищем по страницам входящих…", Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall)
            }
            LazyColumn(state = scroll, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { message ->
                    MessageCard(message, onClick = { openMessage = message })
                }
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        val nextPage = inbox.nextPage
                        when {
                            error != null -> {
                                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { requestedPage = nextPage ?: 1; retry++ }) {
                                    Text("Повторить")
                                }
                            }
                            !loading && nextPage == null && list.isEmpty() -> Text(
                                if (searching) "Ничего не найдено" else "Нет сообщений",
                                Modifier.padding(top = 32.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            !loading && !searching && nextPage != null && inbox.messages.isNotEmpty() ->
                                TextButton(onClick = { requestedPage = nextPage }) {
                                    Text("Загрузить ещё")
                                }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    openMessage?.let { preview ->
        val (detailState, retryDetail) = loadData(preview.id, online) {
            repo.messageInfo(preview.id) ?: error("Не удалось загрузить сообщение")
        }
        val detail = (detailState as? Loadable.Ok)?.value
        var replyText by rememberSaveable(preview.id) { mutableStateOf<String?>(null) }
        var accountScope by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(preview.id) {
            val id = app.sessionManager.current().scopeId
            if (replyText == null) replyText = app.sessionManager.draft(id, preview.id)
            accountScope = id
        }
        var attachment by remember { mutableStateOf<HomeworkFile?>(null) }
        var sending by remember { mutableStateOf(false) }
        var sendError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!sending) openMessage = null },
            title = { Text(preview.subject) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        listOfNotNull(preview.sender.ifBlank { null }, fmtMsgDate(preview.date))
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    when {
                        detailState is Loadable.Loading -> Text(
                            "Загрузка…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        detail != null -> SelectionContainer {
                            Text(linkify(detail.text))
                        }
                        else -> {
                            Text(linkify(preview.shortText))
                            Text(if (online) "Не удалось загрузить сообщение" else "Полный текст ещё не сохранён",
                                color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = retryDetail) { Text("Повторить") }
                        }
                    }
                    detail?.files?.takeIf { it.isNotEmpty() }?.let { files ->
                        Spacer(Modifier.height(10.dp))
                        files.forEach { (name, url) ->
                            val file = HomeworkFile(name, url)
                            FileRow(file) { attachment = file }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = replyText.orEmpty(),
                        enabled = accountScope != null && !sending,
                        onValueChange = { text ->
                            replyText = text
                            accountScope?.let { id ->
                                scope.launch { app.sessionManager.saveDraft(id, preview.id, text) }
                            }
                        },
                        label = { Text("Ответить") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    if (!online) {
                        Text("Черновик сохраняется на устройстве. Отправить ответ можно после подключения.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    sendError?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = online && accountScope != null && !replyText.isNullOrBlank() && !sending,
                    onClick = {
                        scope.launch {
                            sending = true
                            sendError = null
                            runCatching { repo.sendReply(preview.id, replyText.orEmpty()) }
                                .onFailure { sendError = it.message ?: "Не удалось отправить" }
                                .onSuccess {
                                    accountScope?.let { app.sessionManager.saveDraft(it, preview.id, "") }
                                    replyText = ""
                                    openMessage = null
                                }
                            sending = false
                        }
                    },
                ) { Text(if (sending) "Отправка…" else "Отправить") }
            },
            dismissButton = {
                TextButton(enabled = !sending, onClick = { openMessage = null }) { Text("Закрыть") }
            },
        )
        attachment?.let { file ->
            accountScope?.let { id -> AttachmentDialog(file, id) { attachment = null } }
        }
    }
}

@Composable
private fun MessageCard(m: MessagePreview, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        border = appCardBorder(),
        colors = if (m.unread) CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ) else CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(12.dp)) {
            if (m.unread) {
                Box(
                    Modifier
                        .padding(top = 6.dp, end = 10.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        m.sender.ifBlank { "Сообщение" },
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (m.unread) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        fmtMsgDate(m.date),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    m.subject,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (m.shortText.isNotBlank()) {
                    Text(
                        m.shortText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

private val MSG_MONTHS = listOf(
    "янв.", "фев.", "мар.", "апр.", "мая", "июн.",
    "июл.", "авг.", "сен.", "окт.", "нояб.", "дек.",
)

/** "2025-12-04 15:30:00" / "04.12.2025" -> "4 дек." */
private fun fmtMsgDate(raw: String): String {
    val patterns = listOf(
        "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd",
        "dd.MM.yyyy HH:mm:ss", "dd.MM.yyyy",
    )
    for (p in patterns) {
        val fmt = java.text.SimpleDateFormat(p, java.util.Locale.US)
        val d = runCatching { fmt.parse(raw.take(if (p.contains("HH")) raw.length.coerceAtMost(19) else 10)) }.getOrNull()
        if (d != null) {
            val c = java.util.Calendar.getInstance().apply { time = d }
            return "${c.get(java.util.Calendar.DAY_OF_MONTH)} ${MSG_MONTHS[c.get(java.util.Calendar.MONTH)]}"
        }
    }
    return raw.take(10)
}
