package dev.eljurx.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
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
        val session = app.sessionManager.current()
        if (!session.isLoggedIn) return Result.success()
        if (!session.notifyMarks && !session.notifyHomework) return Result.success()

        repo.invalidateDataCache()
        return try {
            val today = EljurRepository.todayKey()
            val weekLater = EljurRepository.dateKey(EljurRepository.addDays(Date(), 7))
            val marks = if (session.notifyMarks) {
                repo.marks(repo.currentPeriod())
            } else emptyList()
            val hw = if (session.notifyHomework) {
                repo.homework(today, weekLater)
            } else emptyList()
            val schedule = repo.schedule(today, weekLater)

            val newMarks = marks.flatMap { s ->
                s.marks.map { m -> Triple(s.name, m.value, m.date) }
            }
            val newHw = hw.flatMap { d -> d.items.map { Triple(d.date, it.subject, it.text) } }
            val newLessons = schedule.flatMap { d ->
                d.lessons.map { Triple(d.date, it.num.toString(), it.name) }
            }

            val snapshot = repo.loadSnapshot()
            val markKeys = newMarks.map { "${it.first}|${it.third}|${it.second}" }.toSet()
            val hwKeys = newHw.map { "${it.first}|${it.second}|${it.third}" }.toSet()
            val lessonKeys = newLessons.map { "${it.first}|${it.second}|${it.third}" }.toSet()

            if (snapshot != null) {
                val addedMarks = markKeys - snapshot.marks
                val addedHw = hwKeys - snapshot.homework
                val addedLessons = lessonKeys - snapshot.scheduleLessons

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

            repo.saveSnapshot(
                EljurRepository.Snapshot(markKeys, hwKeys, lessonKeys)
            )
            dev.eljurx.ui.widget.WidgetRefresher.refresh(applicationContext)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val WORK_NAME = "eljur_periodic_sync"

        fun syncNow(context: Context) {
            WorkManager.getInstance(context).enqueue(
                androidx.work.OneTimeWorkRequestBuilder<SyncWorker>().build()
            )
        }

        fun schedule(context: Context, intervalHours: Int) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(WORK_NAME)
            val request = PeriodicWorkRequestBuilder<SyncWorker>(
                intervalHours.coerceAtLeast(1).toLong(), TimeUnit.HOURS,
            )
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
