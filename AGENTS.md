# Campus Portal
В начале сессии прочти docs/ROADMAP.md, TASKS.md и PROGRESS.md из docs. Выбери ID, согласуй владельцев файлов и зависимости до параллельных правок. Роли описаны в docs/agents. Руководитель интегрирует после ревью и обновляет журнал этапа.
Сохраняй Java 17, Spring Boot, JdbcTemplate, PostgreSQL и обычный JS. Проверяй роль и объект на сервере, параметризуй SQL, экранируй вывод. Не меняй опубликованные миграции.
Запускай mvn verify, node --check src/main/resources/static/app.js и docker compose config --quiet с тестовым DB_PASSWORD. Проверяй PostgreSQL, роли, ошибки и мобильный интерфейс перед DONE. Фиксируй пропуски. Conventional Commits. Публикация, staging, платные сервисы, реальные данные и разрушительные операции требуют согласия владельца.
