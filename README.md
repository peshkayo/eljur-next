# EljurX

Неофициальный клиент [ЭлЖур Дневник](https://eljur.ru) для Android (Kotlin + Jetpack Compose).

## Возможности

- Расписание уроков (дни, звонки)
- Домашние задания
- Оценки
- Сообщения (чтение, ответы, файлы)
- Виджеты на рабочий стол
- Фоновая синхронизация и локальные уведомления (WorkManager)

## Сборка

Требуется JDK 17 и Android SDK (platform android-37).

```bash
JAVA_HOME=/path/to/jdk-17 ./gradlew assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## API

- Auth: `POST https://api.eljur.ru/api/auth`
- Data: `GET https://api.eljur.ru/api/{method}` с `auth_token`, `vendor` (поддомен школы) и `devkey`

## Дисклеймер

Неофициальный клиент. Не аффилирован с ЭлЖур. Данные авторизации хранятся локально на устройстве.

## Лицензия

[MIT](LICENSE)
