# Campus Portal REST API

Карта маршрутов по исходникам контроллеров. Префикс `/api`, формат JSON, кроме загрузки и скачивания файлов. Права проверяют Spring Security, контроллеры и сервисы. Проверка на работающем сервере ещё требуется.

## Сессия

1. Получите `GET /auth/csrf`, сохраните cookie и передавайте значение `token` в заголовке с именем из `headerName` для всех POST, PUT, PATCH и DELETE, включая вход.
2. Отправьте `POST /auth/login` с полями `username` и `password`. При успехе сохраните обновлённую cookie сессии. Ответ содержит `username`, `fullName`, `role`, `personId`, `groupName`. Неверные данные или блокировка дают 401.
3. Проверяйте сессию через `GET /auth/me` (200 или 401). Для выхода вызовите `POST /auth/logout` (204). Отсутствующий CSRF-токен может привести к 403 до вызова контроллера.

## Учёба

| Метод и путь | Назначение |
|---|---|
| GET /dashboard/student | Сводка студента |
| GET /students/{id} | Собственный профиль или доступ администратора. Для курсов, расписания и оценок добавьте /courses, /schedule или /grades |
| GET /courses | Каталог |
| POST /students/{studentId}/courses/{courseId} | Запись себя или запись администратором, 201 |
| GET /teacher/courses/{courseId}/students | Список для преподавателя |
| GET /grades | Преподаватель видит оценки своих курсов, администратор видит все |
| POST /grades | Поля studentId, courseId, score (0–100), assessment (1–120 символов), 201. Проверяется запись на курс и принадлежность курса преподавателю |
| GET /schedule/week?from=2026-12-14 | Неделя. Необязательный фильтр group |
| GET /attendance/teacher/courses, GET /attendance/roster | Курсы и журнал |
| PUT /attendance/batch | Пакетное сохранение посещаемости |
| GET /attendance/students/{studentId}/summary, GET /attendance/students/{studentId}/history | Сводка и история |

## Задания

Список доступен через `GET /assignments`. Оба POST принимают multipart/form-data и возвращают 201 с полем id. Лимит сервера 10 МБ на файл и 12 МБ на запрос.

- POST /assignments принимает courseId, title, dueAt (ISO 8601 со смещением), опционально description и material.
- POST /assignments/{id}/submit принимает file и необязательный comment.
- GET /assignments/{id}/material скачивает материал, GET /assignments/{id}/submissions перечисляет работы.
- GET /assignments/submissions/{id}/file скачивает работу. PUT /assignments/submissions/{id}/grade принимает score и comment. Здесь id обозначает работу.

## Управление

Администратору доступны GET /students и /teachers, POST /courses и /schedule, PUT и DELETE /schedule/{id}, POST /schedule/{id}/overrides. Под префиксом `/admin` действуют следующие маршруты.

| Метод | Пути |
|---|---|
| GET | /summary, /finance, /attendance/summary, /groups, /courses/{id}/students |
| POST | /students, /teachers, /groups, /announcements |
| PUT | /students/{id}, /teachers/{id}, /groups/{id}, /courses/{id} |
| PATCH | /students/{id}/enabled, /teachers/{id}/enabled, /students/{id}/group |
| DELETE | /courses/{id} |

## Уведомления и помощь

GET /notifications и /notifications/unread-count возвращают список и число непрочитанных. PATCH /notifications/{id}/read и /notifications/read-all отмечают прочтение. Журнал доступен отдельным запросом GET /notifications/audit. Для локального FAQ предусмотрен POST /support/chat.

## Восстановление студента
POST /api/admin/students/{id}/recovery требует ADMIN и CSRF. Возвращает token с Cache-Control no-store. После проверки личности передать ссылку /#reset=<token> лично, не писать в журнал. Новая ссылка заменяет старую. POST /api/auth/recovery принимает JSON с token и password (от 12 символов до 72 байт UTF-8), требует CSRF. Успех 204, ошибка 400. Срок 15 минут. Хранится только SHA-256 токена. При ограничении входа POST /api/auth/login возвращает 429.
