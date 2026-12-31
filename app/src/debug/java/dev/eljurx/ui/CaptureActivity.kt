package dev.eljurx.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.eljurx.EljurApp
import dev.eljurx.data.ResponseCache
import dev.eljurx.data.Session
import dev.eljurx.data.parseStudents
import dev.eljurx.data.parseHomeworkDays
import java.io.File
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Temporary debug-only screenshot seeder. Not included in the published app. */
class CaptureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val app = application as EljurApp
            val manager = app.sessionManager
            manager.saveAuth(Session(token = "demo-not-a-real-token", vendor = "demo.invalid", userTitle = "Демо-ученик"))
            val account = manager.current().accountId
            val profile = """{"students":[{"id":"demo","title":"Демо-ученик","class":"8А"}]}"""
            manager.saveProfileJson(account, profile, parseStudents(Json.parseToJsonElement(profile).jsonObject))
            manager.setNotifyMarks(false)
            manager.setNotifyHomework(false)
            manager.setNotifySchedule(false)
            manager.setNotifyMessages(false)
            manager.setThemeMode("light")
            manager.setAccentId("blue")
            val cache = ResponseCache(File(noBackupFilesDir, "accounts"))
            val today = LocalDate.now()
            val f = DateTimeFormatter.BASIC_ISO_DATE
            fun LocalDate.key() = format(f)
            val start = today.minusDays(30).key()
            val end = today.plusDays(30).key()
            val range = "$start-$end"
            fun student(fields: String) = """{"students":[{"id":"demo",$fields}]}"""
            suspend fun seed(method: String, params: Map<String,String>, data: String) {
                cache.get(account, method, params, true, { true }) {
                    Json.parseToJsonElement(data).jsonObject
                }
            }
            val lessons = """{"1":{"num":1,"name":"Алгебра","teacher":"Учитель математики","room":"204","topic":"Квадратные уравнения","starttime":"08:30","endtime":"09:15"},
                "2":{"num":2,"name":"Русский язык","teacher":"Учитель русского языка","room":"301","topic":"Сложные предложения","starttime":"09:25","endtime":"10:10"},
                "3":{"num":3,"name":"Физика","teacher":"Учитель физики","room":"215","topic":"Законы Ньютона","starttime":"10:20","endtime":"11:05","is_control":true},
                "4":{"num":4,"name":"История","room":"108","topic":"История России","starttime":"11:25","endtime":"12:10"},
                "5":{"num":5,"name":"Информатика","room":"312","topic":"Алгоритмы","starttime":"12:20","endtime":"13:05"},
                "6":{"num":6,"name":"Английский язык","room":"206","topic":"Travelling","starttime":"13:15","endtime":"14:00"}}"""
            val scheduleDays = (-30L..30L).map { today.plusDays(it) }
                .filter { it == today || it.dayOfWeek !in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) }
                .joinToString(",") { """"${it.key()}":{"items":$lessons}""" }
            seed("getschedule", mapOf("days" to range, "rings" to "true"), student(""""days":{$scheduleDays}"""))
            val tasks = """{"Алгебра":{"name":"Алгебра","homework":{"1":{"id":"algebra","value":"§ 12, № 215–218. Решить квадратные уравнения.","time":"25"}}},
                "Русский язык":{"name":"Русский язык","homework":{"1":{"id":"russian","value":"Упражнение 148. Повторить знаки препинания.","time":"20"}}},
                "Физика":{"name":"Физика","homework":{"1":{"id":"physics","value":"Подготовиться к контрольной: законы Ньютона.","time":"30"}}},
                "История":{"name":"История","homework":{"1":{"id":"history","value":"Прочитать § 18, ответить на вопросы 1–3.","time":"15"}}}}"""
            val homeworkDays = (0L..7L).map { today.plusDays(it) }.joinToString(",") {
                """"${it.key()}":{"items":$tasks}"""
            }
            val homework = student(""""days":{$homeworkDays}""")
            seed("gethomework", mapOf("days" to range), homework)
            val current = manager.current()
            val first = parseHomeworkDays(Json.parseToJsonElement(homework).jsonObject).first()
            manager.updateHomework(current.scopeId, homeworkKey(first.date, first.items.first()), true, pin = false)
            manager.updateHomework(current.scopeId, homeworkKey(first.date, first.items[2]), true, pin = true)
            val yest = today.minusDays(1).key()
            val marks = student(""""lessons":[
                {"name":"Алгебра","average":"4.75","marks":[{"value":"5","date":"$yest","weight":1,"comment":"Домашняя работа"},{"value":"5","date":"${today.key()}","weight":2,"comment":"Самостоятельная работа"},{"value":"4","date":"${today.key()}","weight":1,"comment":"Устный ответ"}]},
                {"name":"Русский язык","average":"4.50","marks":[{"value":"4","date":"$yest"},{"value":"5","date":"${today.key()}","weight":2,"comment":"Диктант"}]},
                {"name":"Физика","average":"4.67","marks":[{"value":"4","date":"$yest"},{"value":"5","date":"${today.key()}","weight":2,"comment":"Лабораторная работа"}]},
                {"name":"История","average":"5.00","marks":[{"value":"5","date":"${today.key()}","comment":"Ответ на уроке"}]},
                {"name":"Информатика","average":"4.80","marks":[{"value":"5","date":"${today.key()}","comment":"Практическая работа"}]}
            ]""")
            seed("getperiods", mapOf("show_disabled" to "false"), student(""""periods":[{"name":"demo-period","title":"Учебный период","start":"$start","end":"$end"}]"""))
            seed("getmarks", emptyMap(), marks)
            seed("getmarks", mapOf("days" to range), marks)
            seed("getfinalassessments", emptyMap(), student(""""items":[]"""))
            seed("getmessages", mapOf("folder" to "inbox", "page" to "1", "limit" to "50"), """{"total":3,"messages":[
                {"id":"m1","date":"${today.key()}","subject":"Подготовка к контрольной","short_text":"Повторите формулы и решите задачи из сборника.","unread":true,"user_from":"Учитель физики"},
                {"id":"m2","date":"${today.key()}","subject":"Школьная олимпиада","short_text":"Регистрация на олимпиаду открыта до пятницы.","unread":true,"user_from":"Администрация школы"},
                {"id":"m3","date":"$yest","subject":"Материалы к уроку","short_text":"Презентация и задания для самостоятельной работы.","unread":false,"user_from":"Учитель истории","with_files":true}
            ]}""")
            manager.recordSync(current)
            startActivity(Intent(this@CaptureActivity, MainActivity::class.java))
            finish()
        }
    }
}
