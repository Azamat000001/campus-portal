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
|F01|P0|backend-developer|D07|Изоляция demo|../src/**/DemoAccountSeeder*, MigrationGuard*, application*.properties|Только demo пишет учебные записи|TESTING|Контекст проверен, SQL ожидает|
|F02|P0|database-engineer|D06|Чистая схема|../src/main/resources/db/**|Пустой старт и восстановление без учебных строк|BLOCKED|Нет Docker Engine|
|F03|P0|security-engineer|D05|Лимит входа и отзыв сессий|../src/**/controller/**, ../src/test/**|429 и отказ после блокировки|TODO|SEC-03/04|
|F04|P0|backend-developer|D05|Валидация оценки|../src/**/AssignmentController.java, ../src/test/**|Пропуск балла даёт 400|TODO|Статический риск|
