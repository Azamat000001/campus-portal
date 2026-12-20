#!/usr/bin/env bash
set -euo pipefail

# Only for the disposable CI PostgreSQL service on loopback.
export PGHOST=127.0.0.1 PGPORT="${PGPORT:-5432}" PGUSER=postgres
: "${PGPASSWORD:?Set PGPASSWORD for the disposable CI service}"
createdb campus_portal_ci_template
psql -X -v ON_ERROR_STOP=1 -d campus_portal_ci_template -f docs/schema.sql >/dev/null
psql -X -v ON_ERROR_STOP=1 -d campus_portal_ci_template <<'SQL'
INSERT INTO student_groups(group_name, admission_year, group_number) VALUES ('CI-GROUP', 26, 1);
INSERT INTO students(full_name, group_name, email, admission_year, group_number, student_number, student_group_id)
SELECT 'CI Student', group_name, 'student@example.invalid', admission_year, group_number, 1, id
FROM student_groups WHERE group_name='CI-GROUP';
INSERT INTO teachers(full_name, email) VALUES ('CI Teacher', 'teacher@example.invalid');
INSERT INTO courses(title, teacher_id) SELECT 'CI Course', id FROM teachers WHERE email='teacher@example.invalid';
INSERT INTO enrollments(student_id, course_id)
SELECT s.id, c.id FROM students s CROSS JOIN courses c
WHERE s.email='student@example.invalid' AND c.title='CI Course';
INSERT INTO user_accounts(username,password_hash,role,student_id)
SELECT 'ci-student','unused','STUDENT',id FROM students WHERE email='student@example.invalid';
INSERT INTO user_accounts(username,password_hash,role,teacher_id)
SELECT 'ci-teacher','unused','TEACHER',id FROM teachers WHERE email='teacher@example.invalid';
INSERT INTO user_accounts(username,password_hash,role) VALUES ('ci-admin','unused','ADMIN');
SQL
for name in core schedule academic account admin; do
  createdb --template=campus_portal_ci_template "campus_portal_${name}_test"
done
