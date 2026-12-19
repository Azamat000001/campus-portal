# Campus Portal

Университетский учебный портал на Java 17, Spring Boot 3.5.15, Spring JDBC (`JdbcTemplate`), PostgreSQL и vanilla JavaScript. Backend организован по пакетам `model`, `service`, `controller`; интерфейс раздаёт Spring Boot.

## Функции

- **Студент:** персональный дашборд (GPA, кредиты учебного плана, посещаемость, долг), недельный календарь, оценки, каталог и запись на курсы, задания и отправка работ, история посещаемости, уведомления.
- **Преподаватель:** свои занятия, отметка посещаемости за дату, выставление оценок своим курсам, создание заданий, просмотр и оценка отправленных работ.
- **Администратор:** сводка, управление профилями студентов и их блокировкой, просмотр групп, управление расписанием, финансовая сводка, объявления, посещаемость и журнал аудита.
- **Безопасность:** сессии Spring Security, BCrypt, CSRF, проверка владельца данных и ролей на сервере; файлы ограничены по размеру/типам и хранятся вне web-root.
- **Campus-помощник:** локальный FAQ с чтением разрешённых данных текущего пользователя; внешняя языковая модель не подключена.

## Технологии и инструменты

- Flyway управляет SQL-миграциями (`V1__baseline_schema.sql`, `V2__university_features.sql`). SQL больше не выполняется при каждом старте.
- Только demo — Springdoc OpenAPI / Swagger UI: `http://localhost:8080/swagger-ui.html`.
- Spring Boot Actuator публикует только /actuator/health.
- Файлы загружаются в `./uploads` (можно задать `CAMPUS_UPLOAD_DIR`). Лимит одного файла — 10 МБ.
- Тесты: JUnit 5, Mockito и Spring Test.

## Быстрый запуск с PostgreSQL в Docker

Нужен Docker Desktop. Создайте .env по .env.example и задайте уникальный DB_PASSWORD. Используйте только отдельную демобазу.

```powershell
docker compose up --build
```

Откройте http://localhost:8080. Пример для .env приведён ниже.

```text
DB_PASSWORD=replace-with-a-local-password
```

Остановка: `docker compose down`. Данные PostgreSQL и загрузки остаются в Docker volumes. Чтобы удалить базу вместе с данными, используйте `docker compose down -v`.

## Запуск с PostgreSQL/pgAdmin и Maven

1. Создайте в pgAdmin отдельную пустую базу данных `campus_portal_demo`. Не запускайте миграционные SQL вручную.
2. Укажите подключение в PowerShell:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/campus_portal_demo"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="ваш пароль PostgreSQL"
```

3. Установите JDK 17+ и Maven. Запустите из корня проекта:

```powershell
$env:SPRING_PROFILES_ACTIVE="demo"
mvn spring-boot:run
```

Только demo применяет учебные миграции. В остальных профилях Flyway применяет db/clean без заполнения аккаунтов. Не подключайте демобазу к production. См. docs/DEPLOYMENT.md.

## Демо-аккаунты

| Роль | Логин | Пароль |
| --- | --- | --- |
| Студент | `261201`, `261202`, `261301` | `Campus123!` |
| Преподаватель | `teacher.elena`, `teacher.ruslan` | `Teach123!` |
| Администратор | `admin` | `Admin123!` |

Студенческий логин: `YYGGNN` — год поступления, номер группы и номер студента по две цифры (например, `261201`). Новый аккаунт студента/преподавателя получает одноразовый временный пароль в ответе админского API; в production нужна процедура безопасной передачи/сброса пароля и обязательная смена пароля.

## Основные API

- Авторизация: `/api/auth/login`, `/api/auth/me`, `/api/auth/logout`, `/api/auth/csrf`.
- Личные данные и учеба: `/api/dashboard/student`, `/api/students/{id}/schedule`, `/api/students/{id}/grades`, `/api/students/{id}/courses`, `/api/courses`.
- Календарь: `GET /api/schedule/week?from=YYYY-MM-DD`; администрация управляет шаблонами через `/api/schedule` и переносами через `/api/schedule/{id}/overrides`.
- Посещаемость: `/api/attendance/teacher/courses`, `/api/attendance/roster`, `/api/attendance/batch`, `/api/attendance/students/{id}/summary`, `/api/attendance/students/{id}/history`.
- Преподаватель получает roster только назначенного курса через `/api/teacher/courses/{courseId}/students`; оценки в `/api/grades` для учителя фильтруются по его курсам.
- Задания: `/api/assignments`, `/api/assignments/{id}/submit`, `/api/assignments/{id}/submissions`, `/api/assignments/submissions/{id}/grade`.
- Уведомления: `/api/notifications`, `/api/notifications/unread-count`, `/api/notifications/{id}/read`, `/api/notifications/read-all`.
- Администрирование: `/api/admin/students`, `/api/admin/teachers`, `/api/admin/groups`, `/api/admin/finance`, `/api/admin/attendance/summary`, `/api/admin/announcements`; журнал доступен через `/api/notifications/audit`.
- Помощник: `POST /api/support/chat`.

Swagger UI содержит интерактивный каталог API. Для защищённых методов сначала войдите в браузерный интерфейс, чтобы получить сессию и CSRF-cookie.

## Проверки

```powershell
mvn test
```

Тесты проверяют публикацию оценки и создание уведомления/аудита, запрет чтения чужого профиля, запрет выставления оценки по чужому курсу и защиту от исполняемых/слишком больших файлов. Проверка требует доступа Maven к Central для загрузки Surefire/JUnit зависимостей.

## Структура проекта

```text
src/main/java/ru/campus/portal/
  controller/  REST API, безопасность и обработка ошибок
  model/       модели данных и пользователь сессии
  service/     бизнес-логика и SQL через JdbcTemplate
src/main/resources/
  db/migration/  версии Flyway
  static/        HTML, CSS, JavaScript
src/test/java/   unit tests
Dockerfile
docker-compose.yml
```

## Ограничения текущей версии

- Контракт хранит итоговую стоимость и внесённую сумму, но отдельного реестра платежей/графика платежей пока нет.
- Временные пароли выводятся администратору при создании аккаунта; студент может сбросить пароль по ссылке от администратора. Самостоятельная смена из профиля ещё не реализована.
- Регулярное расписание, переносы и отмены хранятся в БД; администратор может создавать шаблоны, переносить и отменять занятие через интерфейс. доступен экспорт недели в ICS. Синхронизация Google Calendar пока не подключена.
- Админский интерфейс умеет создавать студентов, преподавателей и группы, блокировать студентов и управлять базовыми событиями расписания. Для редактирования профилей, перевода между группами и редактирования/деактивации курсов есть API, но отдельные формы этих действий ещё нужно добавить в UI.
- Локальный прогон PostgreSQL и Playwright описан в docs/TEST_PLAN.md. Для запуска приложения требуется доступная база данных.
- AI подключение, WebSocket, платёжная интеграция и полноценная банковская история не входят в MVP.

## Кабинеты на синтетических данных

| Роль | Светлая тема | Тёмная тема |
|---|---|---|
| Студент | [Обзор](docs/screenshots/STUDENT-light.png) | [Обзор](docs/screenshots/STUDENT-dark.png) |
| Преподаватель | [Обзор](docs/screenshots/TEACHER-light.png) | [Обзор](docs/screenshots/TEACHER-dark.png) |
| Администратор | [Обзор](docs/screenshots/ADMIN-light.png) | [Обзор](docs/screenshots/ADMIN-dark.png) |

Учебные периоды описаны в [TERMS](docs/TERMS.md), экспорт в [ICS](docs/ICS.md), создание первого администратора в [BOOTSTRAP](docs/BOOTSTRAP.md). Вне demo загрузка, скачивание и создание заданий через multipart закрыты до проверки файлового хранилища. Перед развёртыванием прочтите [требования к БД](docs/DATABASE.md).

## Локальное демо Windows

Из корня репозитория выполните .\run-demo.ps1 -Background и откройте http://127.0.0.1:8080. Остановить через .\run-demo.ps1 -Stop. Для пересборки после остановки используйте -Build -Background. Скрипт рассчитан на локальные campus_portal_demo и campus_demo_local. При парольной аутентификации задайте CAMPUS_DEMO_DB_PASSWORD только для процесса. Перед применением миграций сохраните pg_dump и копию uploads/demo. См. [семестровый журнал](docs/OFFERINGS.md) и [конфликты расписания](docs/CONFLICTS.md).
