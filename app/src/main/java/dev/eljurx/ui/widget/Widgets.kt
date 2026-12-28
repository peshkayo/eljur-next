package dev.eljurx.ui.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.eljurx.EljurApp
import dev.eljurx.R
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.Lesson
import dev.eljurx.data.Session
import dev.eljurx.ui.AppDestination
import dev.eljurx.ui.home.Phase
import dev.eljurx.ui.home.SchoolDay
import dev.eljurx.ui.home.key
import dev.eljurx.ui.home.shortDate
import dev.eljurx.ui.homeworkKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val scheduleRows = intArrayOf(R.id.lesson1, R.id.lesson2, R.id.lesson3, R.id.lesson4, R.id.lesson5, R.id.lesson6)
private val homeworkRows = intArrayOf(R.id.hw1, R.id.hw2, R.id.hw3, R.id.hw4)
private val summaryRows = intArrayOf(R.id.summary_line1, R.id.summary_line2, R.id.summary_line3)
private val dateFormat = DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale.forLanguageTag("ru"))

internal enum class WidgetType(
    val providerClass: Class<out BaseWidgetProvider>,
    val destination: AppDestination,
) {
    SCHEDULE(ScheduleWidgetProvider::class.java, AppDestination.SCHEDULE),
    HOMEWORK(HomeworkWidgetProvider::class.java, AppDestination.HOMEWORK),
    LESSON(LessonWidgetProvider::class.java, AppDestination.SCHEDULE),
    MARKS(MarksWidgetProvider::class.java, AppDestination.MARKS);

    fun ids(context: Context, manager: AppWidgetManager): IntArray =
        manager.getAppWidgetIds(ComponentName(context, providerClass))

    fun provider(): BaseWidgetProvider = when (this) {
        SCHEDULE -> ScheduleWidgetProvider()
        HOMEWORK -> HomeworkWidgetProvider()
        LESSON -> LessonWidgetProvider()
        MARKS -> MarksWidgetProvider()
    }
}

object WidgetRefresher {
    fun refresh(context: Context) = WidgetType.entries.forEach { refresh(context, it) }

    fun refreshHomework(context: Context) = refresh(context, WidgetType.HOMEWORK)

    internal fun refresh(context: Context, type: WidgetType) {
        if (type.ids(context, AppWidgetManager.getInstance(context)).isEmpty()) return
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInputData(workDataOf("widget" to type.name))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("eljur_widget_${type.name}", ExistingWorkPolicy.REPLACE, request)
    }

    fun clear(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (type in WidgetType.entries) {
            val ids = type.ids(context, manager)
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, type.provider().signedOut(context))
        }
    }
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val type = WidgetType.entries.firstOrNull { it.name == inputData.getString("widget") }
            ?: return Result.failure()
        val manager = AppWidgetManager.getInstance(applicationContext)
        val ids = type.ids(applicationContext, manager)
        if (ids.isNotEmpty()) type.provider().update(applicationContext, manager, ids)
        return Result.success()
    }
}

abstract class BaseWidgetProvider : AppWidgetProvider() {
    internal abstract val type: WidgetType
    protected abstract val layout: Int
    protected abstract val title: Int
    protected abstract suspend fun bind(app: EljurApp, session: Session, views: RemoteViews)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRefresher.refresh(context, type)
    }

    private fun createViews(context: Context) = RemoteViews(context.packageName, layout).apply {
        setTextViewText(R.id.widget_title, context.getString(title))
        val open = PendingIntent.getActivity(
            context, 0, type.destination.intent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        setOnClickPendingIntent(R.id.widget_root, open)
    }

    internal fun signedOut(context: Context) = createViews(context).apply {
        renderRows(this, intArrayOf(), emptyList(), "Войдите в аккаунт")
    }

    internal suspend fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as EljurApp
        val session = app.sessionManager.current()
        val views = if (session.isLoggedIn) {
            try {
                createViews(context).apply { bind(app, session, this) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                createViews(context).apply {
                    renderRows(this, intArrayOf(), emptyList(), "Данные недоступны")
                }
            }
        } else signedOut(context)
        app.repository.sessionLock.withLock {
            if (app.sessionManager.current().scopeId == session.scopeId) manager.updateAppWidget(ids, views)
        }
    }

    protected fun renderRows(views: RemoteViews, rowIds: IntArray, rows: List<String>, empty: String) {
        views.setViewVisibility(R.id.widget_empty, if (rows.isEmpty()) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_empty, empty)
        rowIds.forEachIndexed { index, id ->
            val row = rows.getOrNull(index)
            views.setViewVisibility(id, if (row == null) View.GONE else View.VISIBLE)
            views.setTextViewText(id, row.orEmpty())
        }
    }
}

class ScheduleWidgetProvider : BaseWidgetProvider() {
    override val type = WidgetType.SCHEDULE
    override val layout = R.layout.widget_schedule
    override val title = R.string.widget_schedule_title

    override suspend fun bind(app: EljurApp, session: Session, views: RemoteViews) {
        val today = LocalDate.now()
        views.setTextViewText(R.id.widget_date, today.format(dateFormat))
        val day = app.repository.schedule(today.key(), today.key())
            .firstOrNull { EljurRepository.dateSortKey(it.date) == today.key() }
        renderRows(views, scheduleRows, day?.lessons.orEmpty().map { it.widgetLabel() },
            day?.holiday?.takeIf(String::isNotBlank) ?: "Уроков нет")
    }
}

class HomeworkWidgetProvider : BaseWidgetProvider() {
    override val type = WidgetType.HOMEWORK
    override val layout = R.layout.widget_homework
    override val title = R.string.widget_homework_title

    override suspend fun bind(app: EljurApp, session: Session, views: RemoteViews) {
        val today = LocalDate.now()
        val date = today.key()
        val all = app.repository.homework(date, today.plusDays(7).key(), requiredDay = date)
            .firstOrNull { it.date == date }?.items.orEmpty()
        val done = app.sessionManager.current().takeIf { it.scopeId == session.scopeId }?.doneHomework.orEmpty()
        val remaining = all.filterNot { homeworkKey(date, it) in done }
        val progress = if (all.isEmpty()) "" else "${all.size - remaining.size} из ${all.size}"
        views.setTextViewText(R.id.widget_date, progress)
        val rows = remaining.map { "${it.subject}: ${it.text}" + (it.timeMinutes?.let { " (≈$it мин)" } ?: "") }
        val visibleRows = if (rows.size > homeworkRows.size) {
            rows.take(homeworkRows.size - 1) + "Ещё ${rows.size - homeworkRows.size + 1}"
        } else rows
        renderRows(views, homeworkRows, visibleRows, if (all.isEmpty()) "Сегодня заданий нет" else "Всё выполнено")
    }
}

class MarksWidgetProvider : BaseWidgetProvider() {
    override val type = WidgetType.MARKS
    override val layout = R.layout.widget_summary
    override val title = R.string.widget_marks_title

    override suspend fun bind(app: EljurApp, session: Session, views: RemoteViews) {
        val repo = app.repository
        val marks = repo.marks(repo.currentPeriod()).flatMap { subject ->
            subject.marks.filter { !it.absent && !it.isDebt }.map { subject.name to it }
        }.sortedByDescending { EljurRepository.dateSortKey(it.second.date).orEmpty() }
        val rows = marks.take(summaryRows.size).map { (subject, mark) ->
            "${mark.value} · $subject · ${EljurRepository.fmtDate(mark.date)}"
        }
        renderRows(views, summaryRows, rows, "За этот период оценок нет")
    }
}

class LessonWidgetProvider : BaseWidgetProvider() {
    override val type = WidgetType.LESSON
    override val layout = R.layout.widget_summary
    override val title = R.string.widget_lesson_title

    override suspend fun bind(app: EljurApp, session: Session, views: RemoteViews) {
        val today = LocalDate.now()
        val days = app.repository.schedule(today.key(), today.plusDays(7).key(), requiredDay = today.key())
        val now = LocalDateTime.now()
        val school = SchoolDay(days, now.toLocalDate())
        val bell = school.at(now.toLocalTime())
        val rows = buildList {
            bell.lesson?.let { lesson ->
                val label = if (bell.phase == Phase.LESSON) "Сейчас" else "Далее"
                add("$label · ${lesson.widgetLabel()}")
            }
            bell.next?.let { add("Далее · ${it.widgetLabel()}") }
            if (bell.lesson == null && bell.phase != Phase.UNKNOWN) {
                school.upcoming?.let { (date, lesson) ->
                    add("${date.format(shortDate)} · ${lesson.widgetLabel()}")
                }
            }
        }
        val empty = when (bell.phase) {
            Phase.FINISHED -> "Уроки закончились"
            Phase.UNKNOWN -> "Нет времени звонков"
            else -> school.holiday ?: "Ближайших уроков нет"
        }
        renderRows(views, summaryRows, rows, empty)
        val alarm = app.getSystemService(AlarmManager::class.java)
        val pending = bellIntent(app)
        val seconds = bell.seconds
        if (seconds != null) {
            alarm.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + seconds * 1000L, pending)
        } else {
            alarm.cancel(pending)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == BELL_ACTION) WidgetRefresher.refresh(context, WidgetType.LESSON)
        else super.onReceive(context, intent)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(bellIntent(context))
    }

    private fun bellIntent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, LessonWidgetProvider::class.java).setAction(BELL_ACTION),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val BELL_ACTION = "dev.eljurx.widget.BELL"
    }
}

private fun Lesson.widgetLabel(): String {
    val time = listOfNotNull(startTime, endTime).joinToString("–")
    return listOfNotNull(time.takeIf(String::isNotBlank), name, room.takeIf(String::isNotBlank))
        .joinToString(" · ")
}
