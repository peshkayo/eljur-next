# EljurX — неофициальный клиент ЭлЖур Дневник (Android, Kotlin + Compose)

## Сборка

- Требуется JDK 17: `JAVA_HOME=/home/pavel/tools/jdk-17.0.21.1+2` (системная Java 27 не поддерживается Gradle 8.14)
- SDK: `/home/pavel/Android/Sdk` (в `local.properties` прописан `sdk.dir`)
- Платформа android-37 лежит в `platforms/android-37.0`; для AGP создан symlink `platforms/android-37 -> android-37.0`
- Comand: `JAVA_HOME=... ./gradlew assembleDebug`
- APK: `app/build/outputs/apk/debug/app-debug.apk`

## API

- Auth: `POST https://api.eljur.ru/api/auth` (form: login, password, vendor, devkey, out_format=json) → `result.token`, `result.expires`
- Data: `GET https://api.eljur.ru/api/{method}` params: `devkey`, `vendor`, `auth_token`, `out_format=json`
- Методы: `getrules`, `getperiods`, `getschedule` (params `days=YYYYMMDD-YYYYMMDD`, `rings=true`), `gethomework`, `getmarks` (`days=start-end`), `getfinalassessments`, `getmessages`, `getmessageinfo`, `sendmessage`, `sendreplymessage`, `getmessagereceivers`
- DEVKEY: `9235e26e80ac2c509c48fe62db23642c`
- vendor = поддомен школы (`{vendor}.eljur.ru`)

## Структура

- `data/` — API-клиент, модели/парсеры, репозиторий, DataStore-сессия
- `notify/` — WorkManager-периодическая синхронизация + локальные уведомления (diff по snapshot.json)
- `ui/` — экраны Compose: login, home, schedule, homework, marks, messages, settings
