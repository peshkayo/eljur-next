package dev.eljurx.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eljurx.data.EljurRepository
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val WEEKDAYS = listOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС")
private val dayNumFmt = SimpleDateFormat("d", Locale.US)
private val keyFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
private val WEEK_MS = 7L * 24 * 3600 * 1000

/** Даты пн–вс недели со смещением weekOffset относительно текущей. */
fun weekDates(weekOffset: Int): List<Date> {
    val cal = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY }
    cal.add(Calendar.DAY_OF_YEAR, weekOffset * 7)
    cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    return (0..6).map {
        val d = cal.time
        cal.add(Calendar.DAY_OF_YEAR, 1)
        d
    }
}

fun weekKeys(weekOffset: Int): List<String> = weekDates(weekOffset).map { EljurRepository.dateKey(it) }

/** Смещение недели (пн–вс), в которой лежит dateKey, относительно текущей. */
fun weekOffsetFor(dateKey: String): Int {
    fun mondayOf(key: String): Long {
        val d = keyFmt.parse(key) ?: return 0L
        val c = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            time = d
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return c.timeInMillis
    }
    val diff = mondayOf(dateKey) - mondayOf(EljurRepository.todayKey())
    return (diff.toDouble() / WEEK_MS).roundToInt()
}

/** dateKey ± delta дней -> yyyyMMdd. */
fun shiftDateKey(dateKey: String, delta: Int): String {
    val d = keyFmt.parse(dateKey) ?: return dateKey
    val c = Calendar.getInstance().apply {
        time = d
        add(Calendar.DAY_OF_YEAR, delta)
    }
    return keyFmt.format(c.time)
}

/**
 * Горизонтальный свайп: onSwipe(1) — свайп влево (вперёд), onSwipe(-1) — вправо (назад).
 */
fun Modifier.horizontalSwipe(
    threshold: Dp = 64.dp,
    onSwipe: (Int) -> Unit,
): Modifier = composed {
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    pointerInput(Unit) {
        val thresholdPx = threshold.toPx()
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onHorizontalDrag = { _, dragAmount -> total += dragAmount },
            onDragEnd = {
                when {
                    total <= -thresholdPx -> currentOnSwipe(1)
                    total >= thresholdPx -> currentOnSwipe(-1)
                }
            },
            onDragCancel = { total = 0f },
        )
    }
}

/**
 * Лента недели: стрелки, 7 дней, диапазон дат и кнопка «Текущая неделя».
 * Свайп по ленте переключает неделю.
 */
@Composable
fun WeekStrip(
    weekOffset: Int,
    selectedKey: String,
    onWeekChange: (Int) -> Unit,
    onSelectDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dates = weekDates(weekOffset)
    val keys = dates.map { EljurRepository.dateKey(it) }
    val todayKey = EljurRepository.todayKey()
    val from = keys.first()
    val to = keys.last()

    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .horizontalSwipe { dir -> onWeekChange(weekOffset + dir) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onWeekChange(weekOffset - 1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Назад")
            }
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                dates.forEachIndexed { i, d ->
                    WeekDayCell(
                        modifier = Modifier.weight(1f),
                        weekday = WEEKDAYS[i],
                        dayNum = dayNumFmt.format(d),
                        selected = keys[i] == selectedKey,
                        isToday = keys[i] == todayKey,
                        onClick = { onSelectDay(keys[i]) },
                    )
                }
            }
            IconButton(onClick = { onWeekChange(weekOffset + 1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Вперёд")
            }
        }
        Text(
            "${EljurRepository.fmtDate(from)} — ${EljurRepository.fmtDate(to)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        if (weekOffset != 0) {
            TextButton(
                onClick = { onWeekChange(0) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Текущая неделя") }
        }
    }
}

@Composable
private fun WeekDayCell(
    modifier: Modifier = Modifier,
    weekday: String,
    dayNum: String,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 1.dp, vertical = 4.dp),
    ) {
        Text(
            weekday,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                isToday -> MaterialTheme.colorScheme.primaryContainer
                else -> Color.Transparent
            },
        ) {
            Text(
                dayNum,
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    selected -> MaterialTheme.colorScheme.onPrimary
                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                maxLines = 1,
            )
        }
    }
}

// виртуальный диапазон дат для HorizontalPager: epochDay ∈ [-30000, +29999]
private const val PAGER_OFFSET = 30000
private const val PAGER_COUNT = 60000

private fun pagerIndex(dateKey: String): Int = runCatching {
    (LocalDate.parse(dateKey, DateTimeFormatter.BASIC_ISO_DATE).toEpochDay() + PAGER_OFFSET).toInt()
}.getOrDefault(PAGER_OFFSET)

private fun pagerKey(index: Int): String =
    LocalDate.ofEpochDay((index - PAGER_OFFSET).toLong())
        .format(DateTimeFormatter.BASIC_ISO_DATE)

/**
 * Пейджер по дням на HorizontalPager: контент следует за пальцем при
 * горизонтальном свайпе, соседние дни подгружаются за краями.
 * Программная смена selectedKey (тап по ленте недели и т.п.) анимируется.
 */
@Composable
fun DayPager(
    selectedKey: String,
    onSelectDay: (String) -> Unit,
    content: @Composable (String) -> Unit,
) {
    val pagerState = rememberPagerState(
        initialPage = remember { pagerIndex(selectedKey) },
    ) { PAGER_COUNT }
    val currentOnSelect by rememberUpdatedState(onSelectDay)

    // тап по ленте недели — докручиваем пейджер до нужного дня
    LaunchedEffect(selectedKey) {
        val target = pagerIndex(selectedKey)
        if (pagerState.currentPage != target) {
            if (kotlin.math.abs(target - pagerState.currentPage) <= 2) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    // пользователь долистал/досвайпал страницу — сообщаем выбранный день
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            currentOnSelect(pagerKey(page))
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
    ) { page ->
        content(pagerKey(page))
    }
}

/**
 * Кэш данных по неделям: грузит текущую неделю и предзагружает соседние,
 * поэтому свайп/стрелки между неделями не показывают пустоту — день
 * соседней недели уже лежит в кэше. Возвращает (данные, ошибка, reload).
 */
@Composable
fun <T> rememberWeekCache(
    weekOffset: Int,
    loader: suspend (from: String, to: String) -> List<T>,
): Triple<List<T>?, String?, () -> Unit> {
    val revision = LocalRevision.current
    val cache = remember { mutableStateMapOf<String, List<T>>() }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val keys = weekKeys(weekOffset)
    val from = keys.first()
    val loaded = remember(revision) { mutableSetOf<String>() }

    LaunchedEffect(from, tick, revision) {
        error = null
        val nearby = (-1..1).map { weekKeys(weekOffset + it).first() }
        cache.keys.toList().filterNot { it in nearby }.forEach { cache.remove(it) }
        loaded.retainAll(nearby.toSet())
        coroutineScope {
            listOf(weekOffset, weekOffset - 1, weekOffset + 1).forEach { off ->
                val ks = weekKeys(off)
                val f = ks.first()
                val t = ks.last()
                if (f !in loaded) {
                    launch {
                        try {
                            dev.eljurx.data.loadSavedFirst({ loader(f, t) }) { cache[f] = it }
                            loaded.add(f)
                            if (off == weekOffset) error = null
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (off == weekOffset) {
                                error = e.message ?: "Ошибка загрузки"
                            }
                        }
                    }
                }
            }
        }
    }

    val data = if (from in cache) cache.values.flatten() else null
    val reload = {
        loaded.remove(from)
        cache.remove(from)
        tick++
        Unit
    }
    return Triple(data, error, reload)
}
