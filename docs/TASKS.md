# Задачи
|ID|Приоритет|Роль|Зависит|Задача|Файлы от docs|Приёмка|Статус|Проверка|
|---|---|---|---|---|---|---|---|---|
|D01|P0|tech-lead|—|Интеграция и архитектура|ARCHITECTURE.md|Решения и риски зафиксированы|REVIEW|Сборка JAR|
|D02|P0|product-manager|—|Сценарии пользователей|PRODUCT_REQUIREMENTS.md|Истории связаны с ролями|REVIEW|Истории P0–P3|
|D03|P0|ux-ui-designer|D02|Доступность и навигация|DESIGN_SYSTEM.md|Есть требования для frontend|REVIEW|Статический аудит|
|D04|P0|frontend-developer|D02|HTML, CSS и JS|../src/main/resources/static|Нет демопаролей в HTML|REVIEW|node --check OK|
|D05|P0|backend-developer|D02|Spring MVC и JDBC|API.md|Маршруты сверены с контроллерами|REVIEW|Статический обзор|
|D06|P0|database-engineer|D02|PostgreSQL и Flyway|DATABASE.md|Описан переход без изменения V1/V2|REVIEW|Обзор SQL|
|D07|P0|security-engineer|D02|Контроль доступа|SECURITY_AUDIT.md|Риски ранжированы и есть сценарии ретеста|REVIEW|SEC-01–06|
|D08|P0|qa-engineer|D02|Регрессионное тестирование|TEST_PLAN.md|Есть воспроизводимый прогон|REVIEW|JUnit 11/11|
|D09|P0|devops-engineer|D02|CI и окружения|DEPLOYMENT.md|Compose валиден и требует пароль|REVIEW|config OK|
|F01|P0|backend-developer|D07|Изоляция demo|../src/**/DemoAccountSeeder*, MigrationGuard*, application*.properties|Только demo пишет учебные записи|DONE|Чистая схема пуста, demo заполняется|
|F02|P0|database-engineer|D06|Чистая схема|../src/main/resources/db/**|Пустой старт и восстановление без учебных строк|DONE|PostgreSQL 18.6, чистый старт и восстановление копии demo|
|F03|P0|security-engineer|D05|Лимит входа и отзыв сессий|../src/**/controller/**, ../src/test/**|429 и отказ после блокировки|DONE|Edge 429, 401 после повторной активации|
|F04|P0|backend-developer|D05|Валидация оценки|../src/**/AssignmentController.java, ../src/test/**|Пропуск балла даёт 400|DONE|MockMvc 400 и граничные значения|
|F05|P0|backend-developer|F03|Сброс пароля студента|../src/**/Recovery*, db, static|Срок и однократность|DONE|Edge 204, 400, вход|
|F06|P0|qa-engineer|F01–05|Локальная регрессия|../scripts/*|Роли, реестр, восстановление|DONE|Edge и PostgreSQL 18.6|
|P201|P1|frontend-developer|F06|Мобильный кабинет|../src/main/resources/static/*|Виден при ширине 390, навигация с клавиатуры|DONE|Edge 390×850|
|P202|P1|ux-ui-designer|P201|Темы и контраст|DESIGN_SYSTEM.md, static|Проверены обе темы и фокус на формах|TODO|Ожидает|
