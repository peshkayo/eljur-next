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
import dev.eljurx.data.Session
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
                val next = EljurRepository.Snapshot(markKeys, hwKeys, lessonKeys)
                if (snapshot != null) {
                    val (addedMarks, addedHw, addedLessons) = notificationChanges(current, snapshot, next)

                    // группируем новые оценки по предмету
                    val bySubject = addedMarks.groupBy {
                        it.substringBefore("|")
                    }
                    var nid = 100
                    for ((subject, keys) in bySubject) {
                        val values = keys.map { it.substringAfterLast("|") }
                        Notifier.notify(
                            applicationContext, nid++,
                            "ЭлЖур: $subject",
                            "Новые оценки: ${values.joinToString(", ")}",
                        )
                    }
                    val hwCount = addedHw.size
                    if (hwCount > 0) {
                        Notifier.notify(
                            applicationContext, nid++,
                            "ЭлЖур: домашние задания",
                            "Появилось новых заданий: $hwCount",
                        )
                    }
                    val todayLessons = addedLessons.count { it.substringBefore("|") == today }
                    if (todayLessons > 0) {
                        Notifier.notify(
                            applicationContext, nid,
                            "ЭлЖур: расписание",
                            "В расписании на сегодня $todayLessons новых уроков",
                        )
                    }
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
    scheduleLessons = if (session.notifyMarks || session.notifyHomework) {
        next.scheduleLessons - previous.scheduleLessons
    } else emptySet(),
)
