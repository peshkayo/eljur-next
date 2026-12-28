package dev.eljurx.ui

import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.HomeworkItem
import dev.eljurx.data.MarkItem
import dev.eljurx.data.loadSavedFirst
import dev.eljurx.data.SubjectMarks
import kotlinx.coroutines.CancellationException

val LocalRevision = androidx.compose.runtime.compositionLocalOf { 0 }

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ok<T>(val value: T) : Loadable<T>
    data class Err(val message: String) : Loadable<Nothing>
}

/**
 * Запускает suspend-загрузку, возвращает состояние и функцию повтора.
 */
@Composable
fun <T> loadData(vararg keys: Any?, loader: suspend () -> T): Pair<Loadable<T>, () -> Unit> {
    var tick by remember { mutableIntStateOf(0) }
    val state by produceState<Loadable<T>>(Loadable.Loading, *keys, tick) {
        if (value !is Loadable.Ok) value = Loadable.Loading
        try {
            loadSavedFirst(loader) { value = Loadable.Ok(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            value = Loadable.Err(e.message ?: "Ошибка загрузки")
        }
    }
    return state to { tick++ }
}

@Composable
fun <T> LoadableContent(
    state: Loadable<T>,
    onRetry: () -> Unit,
    content: @Composable (T) -> Unit,
) {
    when (state) {
        is Loadable.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is Loadable.Err -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    state.message,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(onClick = onRetry) {
                    Icon(Icons.Filled.Refresh, contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text("Повторить")
                }
            }
        }
        is Loadable.Ok -> content(state.value)
    }
}

/** Стабильный ключ задания для отметки «выполнено» (id из API, иначе текст). */
fun homeworkKey(date: String, item: HomeworkItem): String =
    "$date|${item.subject}|${item.id.ifBlank { item.text }}"

/** Средний балл для отображения: пустой/нулевой балл показываем как «—». */
fun SubjectMarks.displayAverage(): String {
    val t = averageText.trim()
    val v = t.replace(',', '.').toDoubleOrNull()
    return if (v == null || v <= 0.0) "—" else t
}

/**
 * Карточка «Долги (ДЛГ)»: предмет + дата оценки + срок исправления.
 * Список пар (название предмета, отметка ДЛГ), отсортированный по сроку.
 */
@Composable
fun MarkDebtsCard(dlgs: List<Pair<String, MarkItem>>) {
    Card(
        Modifier.fillMaxWidth(),
        border = appCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "Долги (ДЛГ): ${dlgs.size}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.height(6.dp))
            dlgs.forEach { (subject, m) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(subject, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            "оценка от ${EljurRepository.fmtDate(m.date)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Text(
                        m.fixUntil?.let { "до ${EljurRepository.fmtDate(it)}" }
                            ?: "срок не указан",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** Коэффициент веса оценки («×2»); null — обычная оценка без веса. */
val MarkItem.weightLabel: String?
    get() = weight?.takeIf { it != 1.0 }?.let { w ->
        val num = if (w == kotlin.math.floor(w)) w.toLong().toString() else w.toString()
        "×$num"
    }

/** Цветной кружок с оценкой + коэффициент веса («×2»), если он ≠ 1. */
@Composable
fun MarkBadge(m: MarkItem, size: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(markColor(m)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                m.value,
                color = Color.White,
                style = if (size >= 30.dp) MaterialTheme.typography.titleSmall
                    else MaterialTheme.typography.labelSmall,
            )
        }
        m.weightLabel?.let {
            Text(
                it,
                Modifier.padding(start = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Цвет отметки: по первой цифре значения, ДЛГ — красный, «н»/«оп» — серый. */
fun markColor(m: MarkItem): Color {
    if (m.isDebt) return Color(0xFFD32F2F)
    if (m.absent) return Color(0xFF9E9E9E)
    // value может быть "5", "5-", "4+" и т.п. — берём первую цифру
    return when (m.value.firstOrNull { it.isDigit() }) {
        '5' -> Color(0xFF43A047)
        '4' -> Color(0xFF7CB342)
        '3' -> Color(0xFFFFA726)
        '2' -> Color(0xFFEF5350)
        '1' -> Color(0xFFEF5350)
        else -> Color(0xFF90A4AE)
    }
}

private val URL_REGEX = Regex("""https?://[^\s<>"']+|www\.[^\s<>"']+""")

/**
 * Текст со ссылками: URL определяются regex'ом и становятся кликабельными
 * (LinkAnnotation.Url открывает браузер).
 */
@OptIn(ExperimentalTextApi::class)
fun linkify(text: String): AnnotatedString {
    val b = AnnotatedString.Builder()
    var pos = 0
    for (m in URL_REGEX.findAll(text)) {
        b.append(text, pos, m.range.first)
        var raw = m.value
        var trailing = ""
        while (raw.isNotEmpty() && raw.last() in ".,;:!?)]}»") {
            trailing = raw.last() + trailing
            raw = raw.dropLast(1)
        }
        if (raw.isNotEmpty()) {
            val url = if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
            b.withLink(LinkAnnotation.Url(url)) { append(raw) }
        }
        b.append(trailing)
        pos = m.range.last + 1
    }
    b.append(text, pos, text.length)
    return b.toAnnotatedString()
}
