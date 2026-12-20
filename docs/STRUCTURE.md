# Структура университета

Только ADMIN. GET /api/admin/structure возвращает faculties, departments, programs и активные groups. У каждой строки есть id и name, связи представлены полями facultyId, departmentId и programId.

POST на /api/admin/structure/faculties, /departments и /programs относительно общего префикса /api/admin/structure создаёт запись с name (1–160 символов, для программ до 120 из-за длины program_name в demo). Для кафедры передайте facultyId, для программы departmentId. Ответ 201 содержит id.

PUT /api/admin/structure/groups/{id} с полем programId связывает активную группу с программой и синхронизирует program_name. При замене связь меняется для всей группы. Повторная установка той же связи не создаёт аудит. Изменения и аудит выполняются одной транзакцией. Отсутствующий родитель даёт 404, дубликат в пределах подразделения 409.
