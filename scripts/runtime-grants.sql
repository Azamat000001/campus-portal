-- psql -X -v runtime=campus_runtime -v tenant=portal -f scripts/runtime-grants.sql
-- Run as migration owner after Flyway on a dedicated schema with a fresh LOGIN.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL search_path TO :"tenant", pg_catalog;
GRANT USAGE ON SCHEMA :"tenant" TO :"runtime";
GRANT SELECT, INSERT ON student_groups, students, teachers, courses, enrollments,
    schedule, grades, user_accounts, schedule_overrides, attendance, notifications,
    assignments, assignment_submissions, audit_log TO :"runtime";
GRANT UPDATE (username, enabled, password_hash, reset_digest, reset_expires_at) ON user_accounts TO :"runtime";
GRANT UPDATE ON student_groups, students, teachers, courses, schedule, grades,
    schedule_overrides, attendance, notifications, assignment_submissions TO :"runtime";
GRANT USAGE ON SEQUENCE student_groups_id_seq, students_id_seq, teachers_id_seq,
    courses_id_seq, enrollments_id_seq, schedule_id_seq, grades_id_seq,
    user_accounts_id_seq, schedule_overrides_id_seq, attendance_id_seq,
    notifications_id_seq, assignments_id_seq, assignment_submissions_id_seq,
    audit_log_id_seq TO :"runtime";
-- PostgreSQL requires UPDATE privilege on a column for SELECT FOR SHARE.
GRANT UPDATE (student_id) ON enrollments TO :"runtime";
GRANT SELECT, INSERT ON course_offerings TO :"runtime";
GRANT SELECT, INSERT ON academic_years, semesters TO :"runtime";
GRANT USAGE ON SEQUENCE academic_years_id_seq, semesters_id_seq TO :"runtime";
GRANT SELECT, INSERT, UPDATE ON lesson_sessions TO :"runtime";
GRANT USAGE ON SEQUENCE lesson_sessions_id_seq TO :"runtime";
-- Allow SELECT FOR UPDATE when reserving the last seat in a section.
GRANT UPDATE (capacity) ON course_offerings TO :"runtime";
GRANT SELECT, INSERT ON faculties, departments, academic_programs,
    offering_enrollments, offering_grades TO :"runtime";
GRANT UPDATE (score, graded_at, category, weight, max_score) ON offering_grades TO :"runtime";
GRANT USAGE ON SEQUENCE course_offerings_id_seq, faculties_id_seq, departments_id_seq,
    academic_programs_id_seq, offering_enrollments_id_seq, offering_grades_id_seq TO :"runtime";
GRANT SELECT ON assignment_recipients TO :"runtime";
GRANT UPDATE ON assignments TO :"runtime";
GRANT SELECT, INSERT ON contract_payments TO :"runtime";
GRANT USAGE ON SEQUENCE contract_payments_id_seq TO :"runtime";
GRANT UPDATE (name) ON faculties TO :"runtime";
GRANT UPDATE (name, faculty_id) ON departments TO :"runtime";
GRANT UPDATE (name, department_id) ON academic_programs TO :"runtime";
GRANT SELECT, INSERT ON legacy_grade_mappings TO :"runtime";
COMMIT;
