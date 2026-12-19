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
|P202|P1|ux-ui-designer|P201|Темы и контраст|DESIGN_SYSTEM.md, static|Проверены обе темы и фокус на формах|REVIEW|36 конфигураций Edge, полный аудит AA ожидает|
|P203|P0|qa-engineer|P202|Проверка тем|../scripts/browser-test.cjs, screenshots|3 роли × 2 темы × 6 ширин|DONE|Edge 36/36|
|B01|P0|security-engineer|F01|Первый администратор|AdminBootstrap.java, BOOTSTRAP.md|Атомарный одноразовый запуск|TESTING|JUnit, нужен интерактивный прогон|
|B02|P0|devops-engineer|F02|Прокси и HTTPS|DEPLOYMENT.md, application-prod.properties|Тест TLS и заголовков|BLOCKED|Нужен согласованный staging|
|B03|P0|database-engineer|F02|Разделение ролей|ProductionDatabaseGuard.java, runtime-grants.sql|Отказ superuser, штатный запуск runtime|TESTING|Отказ проверен, новая роль не создавалась|
|C01|P1|backend-developer|P202|Сводка преподавателя|DashboardService.java, DashboardController.java, app.js|Только свои курсы|DONE|JUnit и Edge|
|C02|P0|product-manager|F02|Контракт академической модели|PRODUCT_REQUIREMENTS.md, ACADEMIC_MODEL.md|Выделены зависимости и переход|REVIEW|План сверить с вузом|
|C03|P1|backend-developer|P203|Экспорт личной недели|CalendarExport*, app.js, ICS.md|Скачивание и запрет чужой роли|DONE|JUnit и Edge|
|C04|P0|database-engineer|C02|Занятия и посещаемость|V4/V5, Attendance*, app.js|Привязка, права, аудит|TESTING|7/7 привязаны, переносы требуют ретеста|
|C05|P1|backend-developer|C04|Список и создание периодов|Term*, components.js, TERMS.md|Даты в пределах года, ADMIN|DONE|MockMvc/сервис и Edge|
|C06|P0|backend-developer|C04,C05|Связать зачисления с проведениями|db, PortalService, ScheduleService, app.js|Два семестра, независимые списки, конфликты|TESTING|Проверены журнал и зачисления, ещё нужны связи расписания и заданий|
|C07|P0|security-engineer|C04|Конфликты шаблонов и исключений|ScheduleService, AdminManagementService, CONFLICTS.md|409 для преподавателя, группы, аудитории и переноса|DONE|JUnit и Edge|
|C08|P0|backend-developer|C06|Привязать занятия, задания и уведомления к проведению|ScheduleService, AssignmentService, AttendanceService, db|Изоляция преподавателей и семестров по всем маршрутам|TODO|Остаётся прежняя привязка к предмету|
|C09|P0|database-engineer|C06|Привязка программ и перенос истории|db, admin, static|Сверка старых записей без автоматического угадывания|TODO|Есть только схема справочников|
|C10|P0|backend-developer|C06|Категории оценок, история и GPA|DashboardService, OfferingService, static|Веса, пересдачи, два семестра, нулевой знаменатель|TODO|Предварительная политика в PRODUCT_REQUIREMENTS|
|C11|P1|product-manager|C08|Задания, карантин, финансы, FAQ и расширение администрирования|PRODUCT_REQUIREMENTS.md|Сценарии U07–U09 и регрессия|BACKLOG|До закрытия Phase 3|
