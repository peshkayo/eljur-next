package dev.eljurx.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.eljurx.EljurApp
import dev.eljurx.R
import dev.eljurx.data.EljurRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SCHEDULE_IDS = intArrayOf(
    R.id.lesson1, R.id.lesson2, R.id.lesson3,
    R.id.lesson4, R.id.lesson5, R.id.lesson6,
)
private val HOMEWORK_IDS = intArrayOf(R.id.hw1, R.id.hw2, R.id.hw3, R.id.hw4)

private val dateFmt get() = SimpleDateFormat("d MMMM, EEEE", Locale.forLanguageTag("ru"))

/** Обновляет все виджеты немедленно (после синхронизации). */
object WidgetRefresher {
    fun refresh(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        listOf(
            ComponentName(context, ScheduleWidgetProvider::class.java),
            ComponentName(context, HomeworkWidgetProvider::class.java),
        ).forEach { cn ->
            val ids = mgr.getAppWidgetIds(cn)
            if (ids.isNotEmpty()) {
                val intent = Intent().setComponent(cn).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}

abstract class BaseWidgetProvider : AppWidgetProvider() {

    protected abstract fun layoutId(): Int
    protected abstract suspend fun bind(context: Context, views: RemoteViews)

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as EljurApp
                val scope = app.sessionManager.current().scopeId
                val views = RemoteViews(context.packageName, layoutId())
                bind(context, views)
                // тап по виджету открывает приложение
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?.let { launch ->
                        val pi = PendingIntent.getActivity(
                            context, 0, launch,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                        views.setOnClickPendingIntent(R.id.widget_root, pi)
                    }
                if (app.sessionManager.current().scopeId != scope) return@launch
                appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/** Виджет «Расписание»: уроки на сегодня. */
class ScheduleWidgetProvider : BaseWidgetProvider() {
    override fun layoutId() = R.layout.widget_schedule

    override suspend fun bind(context: Context, views: RemoteViews) {
        val today = EljurRepository.todayKey()
        views.setTextViewText(R.id.widget_date, dateFmt.format(Date()))

        val app = context.applicationContext as EljurApp
        val session = app.sessionManager.current()
        if (!session.isLoggedIn) {
            showEmpty(views, "Войдите в аккаунт")
            return
        }

        val day = try {
            app.repository.schedule(today, today).firstOrNull()
        } catch (e: Exception) {
            null
        }

        when {
            day == null -> showEmpty(views, "Нет данных (офлайн)")
            day.holiday != null -> showEmpty(views, day.holiday)
            day.lessons.isEmpty() -> showEmpty(views, "Уроков нет")
            else -> {
                views.setViewVisibility(R.id.widget_empty, android.view.View.GONE)
                day.lessons.take(SCHEDULE_IDS.size).forEachIndexed { i, l ->
                    val id = SCHEDULE_IDS[i]
                    val time = listOfNotNull(l.startTime, l.endTime?.let { "–$it" })
                        .joinToString("")
                    val room = l.room.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                    views.setTextViewText(
                        id,
                        "${time.ifBlank { "" }} ${l.name}$room".trim(),
                    )
                    views.setViewVisibility(id, android.view.View.VISIBLE)
                }
            }
        }
    }

    private fun showEmpty(views: RemoteViews, text: String) {
        SCHEDULE_IDS.forEach { views.setViewVisibility(it, android.view.View.GONE) }
        views.setTextViewText(R.id.widget_empty, text)
        views.setViewVisibility(R.id.widget_empty, android.view.View.VISIBLE)
    }
}

/** Виджет «Домашка»: задания на сегодня. */
class HomeworkWidgetProvider : BaseWidgetProvider() {
    override fun layoutId() = R.layout.widget_homework

    override suspend fun bind(context: Context, views: RemoteViews) {
        val today = EljurRepository.todayKey()
        views.setTextViewText(R.id.widget_date, dateFmt.format(Date()))

        val app = context.applicationContext as EljurApp
        val session = app.sessionManager.current()
        if (!session.isLoggedIn) {
            showEmpty(views, "Войдите в аккаунт")
            return
        }

        val items = try {
            app.repository.homework(today, today)
                .firstOrNull { it.date == today }
                ?.items.orEmpty()
        } catch (e: Exception) {
            showEmpty(views, "Нет данных (офлайн)")
            return
        }

        if (items.isEmpty()) {
            showEmpty(views, "Заданий нет")
        } else {
            views.setViewVisibility(R.id.widget_empty, android.view.View.GONE)
            items.take(HOMEWORK_IDS.size).forEachIndexed { i, h ->
                val id = HOMEWORK_IDS[i]
                views.setTextViewText(
                    id,
                    "${h.subject}: ${h.text}" +
                        (h.timeMinutes?.let { " (≈$it мин)" } ?: ""),
                )
                views.setViewVisibility(id, android.view.View.VISIBLE)
            }
        }
    }

    private fun showEmpty(views: RemoteViews, text: String) {
        HOMEWORK_IDS.forEach { views.setViewVisibility(it, android.view.View.GONE) }
        views.setTextViewText(R.id.widget_empty, text)
        views.setViewVisibility(R.id.widget_empty, android.view.View.VISIBLE)
    }
}
