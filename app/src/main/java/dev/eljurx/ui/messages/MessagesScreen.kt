package dev.eljurx.ui.messages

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.ui.Loadable
import dev.eljurx.data.MessagePreview
import dev.eljurx.data.hasNextPage
import dev.eljurx.ui.LoadableContent
import dev.eljurx.ui.linkify
import dev.eljurx.ui.loadData
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen() {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository
    val scope = rememberCoroutineScope()

    var page by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(1) }
    val (state, reload) = androidx.compose.runtime.key(page) { loadData { repo.messages(page) } }
    var openMessage by remember { mutableStateOf<MessagePreview?>(null) }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Сообщения") })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(8.dp))
            val result = (state as? Loadable.Ok)?.value
            val more = result != null && hasNextPage(page, result.first.size, result.second)
            if (page > 1 || more) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { page-- }, enabled = page > 1) { Text("Назад") }
                    Text("Страница $page")
                    TextButton(onClick = { page++ }, enabled = more) {
                        Text("Далее")
                    }
                }
            }
            LoadableContent(state, reload) { (list, _) ->
                if (list.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "Нет сообщений",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list) { m ->
                            MessageCard(m, onClick = { openMessage = m })
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    openMessage?.let { preview ->
        val (detailState, retryDetail) = loadData(preview.id) {
            repo.messageInfo(preview.id) ?: error("Не удалось загрузить сообщение")
        }
        val detail = (detailState as? Loadable.Ok)?.value
        var replyText by remember { mutableStateOf("") }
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
                            Text("Не удалось загрузить сообщение", color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = retryDetail) { Text("Повторить") }
                        }
                    }
                    detail?.files?.takeIf { it.isNotEmpty() }?.let { files ->
                        Spacer(Modifier.height(10.dp))
                        files.forEach { (name, url) ->
                            Text(
                                linkify("📎 $name — $url"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("Ответить") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    sendError?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = replyText.isNotBlank() && !sending,
                    onClick = {
                        scope.launch {
                            sending = true
                            sendError = null
                            runCatching { repo.sendReply(preview.id, replyText) }
                                .onFailure { sendError = it.message ?: "Не удалось отправить" }
                                .onSuccess {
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
    }
}

@Composable
private fun MessageCard(m: MessagePreview, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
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
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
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
