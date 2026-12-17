-- psql -X -v runtime=campus_runtime -v tenant=portal -f scripts/runtime-grants.sql
-- Run as migration owner after Flyway on a dedicated schema with a fresh LOGIN.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL search_path TO :"tenant", pg_catalog;
GRANT USAGE ON SCHEMA :"tenant" TO :"runtime";
GRANT SELECT, INSERT ON student_groups, students, teachers, courses, enrollments,
    schedule, grades, user_accounts, schedule_overrides, attendance, notifications,
    assignments, assignment_submissions, audit_log TO :"runtime";
GRANT UPDATE ON student_groups, students, teachers, courses, schedule, grades,
    user_accounts, schedule_overrides, attendance, notifications, assignment_submissions TO :"runtime";
GRANT USAGE ON SEQUENCE student_groups_id_seq, students_id_seq, teachers_id_seq,
    courses_id_seq, enrollments_id_seq, schedule_id_seq, grades_id_seq,
    user_accounts_id_seq, schedule_overrides_id_seq, attendance_id_seq,
    notifications_id_seq, assignments_id_seq, assignment_submissions_id_seq,
    audit_log_id_seq TO :"runtime";
-- PostgreSQL requires UPDATE privilege on a column for SELECT FOR SHARE.
GRANT UPDATE (student_id) ON enrollments TO :"runtime";
GRANT SELECT ON course_offerings TO :"runtime";
GRANT SELECT, INSERT ON academic_years, semesters TO :"runtime";
GRANT USAGE ON SEQUENCE academic_years_id_seq, semesters_id_seq TO :"runtime";
GRANT SELECT, INSERT, UPDATE ON lesson_sessions TO :"runtime";
GRANT USAGE ON SEQUENCE lesson_sessions_id_seq TO :"runtime";
COMMIT;
