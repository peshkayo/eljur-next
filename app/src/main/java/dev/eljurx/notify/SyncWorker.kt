package dev.eljurx.notify

import android.content.Context
import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.MessagePreview
import dev.eljurx.data.Session
import java.time.LocalTime
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Периодическая синхронизация: сверяет оценки/ДЗ/расписание со снапшотом
 * и шлёт локальные уведомления о новом.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as EljurApp
        val repo = app.repository
        return withContext(Dispatchers.IO) {
            repo.syncLock.withLock { sync(app) }
        }
    }

    private suspend fun sync(app: EljurApp): Result {
        val repo = app.repository
        val session = app.sessionManager.current()
        if (!session.isLoggedIn) return Result.success()
        return try {
            val today = EljurRepository.todayKey()
            val weekLater = EljurRepository.dateKey(EljurRepository.addDays(Date(), 7))
            val marks = repo.marks(repo.currentPeriod(refresh = true), refresh = true)
            val hw = repo.homework(today, weekLater, refresh = true)
            val schedule = repo.schedule(today, weekLater, refresh = true)
            val inbox = if (session.notifyMessages) try {
                repo.messages(refresh = true).first
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } else null

            val newMarks = marks.flatMap { s ->
                s.marks.map { m -> Triple(s.name, m.value, m.date) }
            }
            val newHw = hw.flatMap { d -> d.items.map { Triple(d.date, it.subject, it.text) } }
            val newLessons = schedule.flatMap { d ->
                d.lessons.map { Triple(d.date, it.num.toString(), it.name) }
            }

            val snapshot = repo.loadSnapshot(session)
            val markKeys = newMarks.map { "${it.first}|${it.third}|${it.second}" }.toSet()
            val hwKeys = newHw.map { "${it.first}|${it.second}|${it.third}" }.toSet()
            val lessonKeys = newLessons.map { "${it.first}|${it.second}|${it.third}" }.toSet()

            repo.sessionLock.withLock {
                val current = app.sessionManager.current()
                if (session.scopeId != current.scopeId) return Result.success()
                val next = EljurRepository.Snapshot(
                    markKeys, hwKeys, lessonKeys,
                    messages = if (current.notifyMessages) {
                        inbox?.mapTo(mutableSetOf()) { it.id } ?: snapshot?.messages
                    } else null,
                )
                val now = LocalTime.now()
                if (snapshot != null && !current.notificationsPaused(now)) {
                    postChanges(notificationChanges(current, snapshot, next), inbox.orEmpty(), today)
                }

                repo.saveSnapshot(session, next)
                dev.eljurx.ui.widget.WidgetRefresher.refresh(applicationContext)
                repo.revision.value++
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private fun postChanges(changes: EljurRepository.Snapshot, inbox: List<MessagePreview>, today: String) {
        for ((subject, keys) in changes.marks.groupBy { it.substringBefore("|") }) {
            val values = keys.map { it.substringAfterLast("|") }
            Notifier.notify(
                applicationContext, NotificationCategory.MARKS, subject.hashCode(),
                "ЭлЖур: $subject", "Новые оценки: ${values.joinToString(", ")}",
            )
        }
        val homework = changes.homework.size
        if (homework > 0) {
            Notifier.notify(applicationContext, NotificationCategory.HOMEWORK, 0,
                "ЭлЖур: домашние задания", "Появилось новых заданий: $homework")
        }
        val lessons = changes.scheduleLessons.count { it.substringBefore("|") == today }
        if (lessons > 0) {
            Notifier.notify(applicationContext, NotificationCategory.SCHEDULE, 0,
                "ЭлЖур: расписание", "В расписании на сегодня $lessons новых уроков")
        }
        val messages = inbox.count { it.unread && it.id in changes.messages.orEmpty() }
        if (messages > 0) {
            Notifier.notify(applicationContext, NotificationCategory.MESSAGES, 0,
                "ЭлЖур: сообщения", "Новых непрочитанных сообщений: $messages")
        }
    }

    companion object {
        private const val WORK_NAME = "eljur_periodic_sync"

        fun syncNow(context: Context): java.util.UUID {
            val request = androidx.work.OneTimeWorkRequestBuilder<SyncWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "eljur_sync_now", ExistingWorkPolicy.REPLACE, request
            )
            return request.id
        }

        fun schedule(context: Context, intervalHours: Int) {
            val wm = WorkManager.getInstance(context)
            val request = PeriodicWorkRequestBuilder<SyncWorker>(
                intervalHours.coerceAtLeast(1).toLong(), TimeUnit.HOURS,
            )
                .setInitialDelay(intervalHours.coerceAtLeast(1).toLong(), TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request
            )
        }
    }
}

internal fun notificationChanges(
    session: Session,
    previous: EljurRepository.Snapshot,
    next: EljurRepository.Snapshot,
) = EljurRepository.Snapshot(
    marks = if (session.notifyMarks) next.marks - previous.marks else emptySet(),
    homework = if (session.notifyHomework) next.homework - previous.homework else emptySet(),
    scheduleLessons = if (session.notifySchedule) {
        next.scheduleLessons - previous.scheduleLessons
    } else emptySet(),
    messages = if (session.notifyMessages && previous.messages != null) {
        next.messages?.minus(previous.messages)
    } else null,
)

internal fun Session.notificationsPaused(now: LocalTime) =
    quietHoursEnabled && quietHours.contains(now.hour * 60 + now.minute)
