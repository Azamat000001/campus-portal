-- Academic reference schema generated from Flyway migrations.
-- Apply manually to an empty PostgreSQL database only. Flyway manages application startup.
-- Snapshot of classpath:db/clean through V11. Flyway's history table is omitted.
-- One-to-many examples include faculties to departments and courses to offerings.
-- Students and offerings are linked through offering_enrollments.
--
-- PostgreSQL database dump
--


-- Dumped from database version 18.6
-- Dumped by pg_dump version 18.6

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: public; Type: SCHEMA; Schema: -; Owner: -
--

CREATE SCHEMA IF NOT EXISTS public;


--
-- Name: SCHEMA public; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON SCHEMA public IS 'standard public schema';


--
-- Name: revoke_disabled_sessions(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.revoke_disabled_sessions() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    NEW.session_version := OLD.session_version + 1;
    NEW.reset_digest := NULL;
    NEW.reset_expires_at := NULL;
    RETURN NEW;
END;
$$;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: academic_programs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.academic_programs (
    id bigint NOT NULL,
    department_id bigint NOT NULL,
    name character varying(160) NOT NULL,
    CONSTRAINT academic_programs_name_check CHECK ((btrim((name)::text) <> ''::text))
);


--
-- Name: academic_programs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.academic_programs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: academic_programs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.academic_programs_id_seq OWNED BY public.academic_programs.id;


--
-- Name: academic_years; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.academic_years (
    id bigint NOT NULL,
    name character varying(80) NOT NULL,
    starts_on date NOT NULL,
    ends_on date NOT NULL,
    CONSTRAINT academic_years_check CHECK ((starts_on < ends_on)),
    CONSTRAINT academic_years_name_check CHECK ((btrim((name)::text) <> ''::text))
);


--
-- Name: academic_years_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.academic_years_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: academic_years_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.academic_years_id_seq OWNED BY public.academic_years.id;


--
-- Name: assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignments (
    id bigint NOT NULL,
    course_id bigint NOT NULL,
    teacher_id bigint NOT NULL,
    title character varying(180) NOT NULL,
    description text DEFAULT ''::text NOT NULL,
    due_at timestamp with time zone NOT NULL,
    material_storage_key character varying(300),
    material_original_name character varying(255),
    material_mime_type character varying(120),
    material_size bigint,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    offering_id bigint,
    published boolean DEFAULT true NOT NULL,
    max_score numeric(5,2) DEFAULT 100 NOT NULL,
    allow_resubmission boolean DEFAULT true NOT NULL,
    CONSTRAINT assignments_material_size_check CHECK (((material_size IS NULL) OR ((material_size >= 1) AND (material_size <= 10485760)))),
    CONSTRAINT assignments_max_score_check CHECK (((max_score > (0)::numeric) AND (max_score <= (100)::numeric)))
);


--
-- Name: enrollments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.enrollments (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    course_id bigint NOT NULL,
    enrolled_at date DEFAULT CURRENT_DATE NOT NULL
);


--
-- Name: offering_enrollments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.offering_enrollments (
    id bigint NOT NULL,
    offering_id bigint NOT NULL,
    student_id bigint NOT NULL,
    enrolled_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: assignment_recipients; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.assignment_recipients AS
 SELECT a.id AS assignment_id,
    e.student_id
   FROM (public.assignments a
     JOIN public.enrollments e ON ((e.course_id = a.course_id)))
  WHERE (a.published AND (a.offering_id IS NULL))
UNION ALL
 SELECT a.id AS assignment_id,
    e.student_id
   FROM (public.assignments a
     JOIN public.offering_enrollments e ON ((e.offering_id = a.offering_id)))
  WHERE a.published;


--
-- Name: assignment_submissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment_submissions (
    id bigint NOT NULL,
    assignment_id bigint NOT NULL,
    student_id bigint NOT NULL,
    status character varying(16) NOT NULL,
    storage_key character varying(300) NOT NULL,
    original_filename character varying(255) NOT NULL,
    mime_type character varying(120) NOT NULL,
    file_size bigint NOT NULL,
    student_comment character varying(1000) DEFAULT ''::character varying NOT NULL,
    teacher_comment character varying(1000) DEFAULT ''::character varying NOT NULL,
    score numeric(5,2),
    submitted_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    graded_at timestamp with time zone,
    CONSTRAINT assignment_submissions_check CHECK (((((status)::text = 'GRADED'::text) AND (score IS NOT NULL)) OR ((status)::text <> 'GRADED'::text))),
    CONSTRAINT assignment_submissions_file_size_check CHECK (((file_size >= 1) AND (file_size <= 10485760))),
    CONSTRAINT assignment_submissions_score_check CHECK (((score IS NULL) OR ((score >= (0)::numeric) AND (score <= (100)::numeric)))),
    CONSTRAINT assignment_submissions_status_check CHECK (((status)::text = ANY ((ARRAY['SUBMITTED'::character varying, 'LATE'::character varying, 'GRADED'::character varying])::text[])))
);


--
-- Name: assignment_submissions_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.assignment_submissions_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: assignment_submissions_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.assignment_submissions_id_seq OWNED BY public.assignment_submissions.id;


--
-- Name: assignments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.assignments_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: assignments_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.assignments_id_seq OWNED BY public.assignments.id;


--
-- Name: attendance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendance (
    id bigint NOT NULL,
    schedule_id bigint NOT NULL,
    class_date date NOT NULL,
    student_id bigint NOT NULL,
    status character varying(20) NOT NULL,
    note character varying(500) DEFAULT ''::character varying NOT NULL,
    marked_by bigint NOT NULL,
    marked_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    lesson_session_id bigint,
    CONSTRAINT attendance_status_check CHECK (((status)::text = ANY ((ARRAY['PRESENT'::character varying, 'ABSENT'::character varying, 'LATE'::character varying, 'EXCUSED'::character varying])::text[])))
);


--
-- Name: attendance_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.attendance_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: attendance_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.attendance_id_seq OWNED BY public.attendance.id;


--
-- Name: audit_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.audit_log (
    id bigint NOT NULL,
    actor_account_id bigint,
    action character varying(80) NOT NULL,
    object_type character varying(60) NOT NULL,
    object_id bigint,
    old_value jsonb,
    new_value jsonb,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: audit_log_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.audit_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: audit_log_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.audit_log_id_seq OWNED BY public.audit_log.id;


--
-- Name: contract_payments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.contract_payments (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    receipt character varying(80) NOT NULL,
    amount numeric(12,2) NOT NULL,
    paid_on date NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    recorded_by bigint NOT NULL,
    CONSTRAINT contract_payments_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT contract_payments_receipt_check CHECK ((btrim((receipt)::text) <> ''::text))
);


--
-- Name: contract_payments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.contract_payments_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: contract_payments_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.contract_payments_id_seq OWNED BY public.contract_payments.id;


--
-- Name: course_offerings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.course_offerings (
    id bigint NOT NULL,
    course_id bigint NOT NULL,
    semester_id bigint NOT NULL,
    teacher_id bigint NOT NULL,
    student_group_id bigint NOT NULL,
    section_number integer NOT NULL,
    credits integer NOT NULL,
    capacity integer NOT NULL,
    CONSTRAINT course_offerings_capacity_check CHECK ((capacity > 0)),
    CONSTRAINT course_offerings_credits_check CHECK ((credits > 0)),
    CONSTRAINT course_offerings_section_number_check CHECK ((section_number > 0))
);


--
-- Name: course_offerings_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.course_offerings_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: course_offerings_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.course_offerings_id_seq OWNED BY public.course_offerings.id;


--
-- Name: courses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.courses (
    id bigint NOT NULL,
    title character varying(160) NOT NULL,
    teacher_id bigint,
    credits integer DEFAULT 3 NOT NULL,
    capacity integer DEFAULT 30 NOT NULL,
    description text DEFAULT ''::text,
    active boolean DEFAULT true NOT NULL
);


--
-- Name: courses_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.courses_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: courses_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.courses_id_seq OWNED BY public.courses.id;


--
-- Name: departments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.departments (
    id bigint NOT NULL,
    faculty_id bigint NOT NULL,
    name character varying(160) NOT NULL,
    CONSTRAINT departments_name_check CHECK ((btrim((name)::text) <> ''::text))
);


--
-- Name: departments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.departments_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: departments_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.departments_id_seq OWNED BY public.departments.id;


--
-- Name: enrollments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.enrollments_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: enrollments_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.enrollments_id_seq OWNED BY public.enrollments.id;


--
-- Name: faculties; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.faculties (
    id bigint NOT NULL,
    name character varying(160) NOT NULL,
    CONSTRAINT faculties_name_check CHECK ((btrim((name)::text) <> ''::text))
);


--
-- Name: faculties_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.faculties_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: faculties_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.faculties_id_seq OWNED BY public.faculties.id;


--
-- Name: grades; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.grades (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    course_id bigint NOT NULL,
    score numeric(4,1) NOT NULL,
    assessment character varying(120) NOT NULL,
    graded_at date DEFAULT CURRENT_DATE NOT NULL,
    CONSTRAINT grades_score_check CHECK (((score >= (0)::numeric) AND (score <= (100)::numeric)))
);


--
-- Name: grades_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.grades_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: grades_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.grades_id_seq OWNED BY public.grades.id;


--
-- Name: legacy_grade_mappings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.legacy_grade_mappings (
    grade_id bigint NOT NULL,
    offering_grade_id bigint NOT NULL,
    confirmed_by bigint NOT NULL,
    confirmed_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    original_score numeric(4,1) NOT NULL,
    original_assessment character varying(120) NOT NULL,
    original_graded_at date NOT NULL,
    CONSTRAINT legacy_grade_mappings_original_score_check CHECK (((original_score >= (0)::numeric) AND (original_score <= (100)::numeric)))
);


--
-- Name: lesson_sessions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lesson_sessions (
    id bigint NOT NULL,
    schedule_id bigint NOT NULL,
    class_date date NOT NULL,
    starts_at timestamp without time zone NOT NULL,
    ends_at timestamp without time zone NOT NULL,
    room character varying(40) NOT NULL,
    status character varying(16) NOT NULL,
    CONSTRAINT lesson_sessions_check CHECK ((starts_at < ends_at)),
    CONSTRAINT lesson_sessions_check1 CHECK ((((status)::text <> 'SCHEDULED'::text) OR ((starts_at)::date = class_date))),
    CONSTRAINT lesson_sessions_status_check CHECK (((status)::text = ANY ((ARRAY['SCHEDULED'::character varying, 'MOVED'::character varying, 'CANCELLED'::character varying])::text[])))
);


--
-- Name: lesson_sessions_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.lesson_sessions_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: lesson_sessions_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.lesson_sessions_id_seq OWNED BY public.lesson_sessions.id;


--
-- Name: notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notifications (
    id bigint NOT NULL,
    user_account_id bigint NOT NULL,
    type character varying(40) NOT NULL,
    title character varying(180) NOT NULL,
    message character varying(1000) NOT NULL,
    link character varying(300),
    related_type character varying(50),
    related_id bigint,
    created_by bigint,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    read_at timestamp with time zone,
    dedupe_key character varying(200)
);


--
-- Name: notifications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.notifications_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: notifications_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.notifications_id_seq OWNED BY public.notifications.id;


--
-- Name: offering_enrollments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.offering_enrollments_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: offering_enrollments_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.offering_enrollments_id_seq OWNED BY public.offering_enrollments.id;


--
-- Name: offering_grades; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.offering_grades (
    id bigint NOT NULL,
    enrollment_id bigint NOT NULL,
    assessment character varying(120) NOT NULL,
    score numeric(7,2) NOT NULL,
    graded_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    assignment_id bigint,
    max_score numeric(7,2) DEFAULT 100 NOT NULL,
    category character varying(16) DEFAULT 'ASSIGNMENT'::character varying NOT NULL,
    weight numeric(7,2) DEFAULT 1 NOT NULL,
    CONSTRAINT grade_category CHECK (((category)::text = ANY ((ARRAY['ASSIGNMENT'::character varying, 'MIDTERM'::character varying, 'EXAM'::character varying, 'FINAL'::character varying])::text[]))),
    CONSTRAINT grade_positive_weight CHECK ((weight > (0)::numeric)),
    CONSTRAINT grade_score_range CHECK (((max_score > (0)::numeric) AND ((score >= (0)::numeric) AND (score <= max_score)))),
    CONSTRAINT offering_grades_assessment_check CHECK ((btrim((assessment)::text) <> ''::text))
);


--
-- Name: offering_grades_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.offering_grades_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: offering_grades_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.offering_grades_id_seq OWNED BY public.offering_grades.id;


--
-- Name: schedule; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.schedule (
    id bigint NOT NULL,
    course_id bigint NOT NULL,
    day_of_week integer NOT NULL,
    starts_at time without time zone NOT NULL,
    ends_at time without time zone NOT NULL,
    room character varying(40) NOT NULL,
    group_name character varying(60),
    active boolean DEFAULT true NOT NULL,
    offering_id bigint,
    CONSTRAINT schedule_day_of_week_check CHECK (((day_of_week >= 1) AND (day_of_week <= 7)))
);


--
-- Name: schedule_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.schedule_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: schedule_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.schedule_id_seq OWNED BY public.schedule.id;


--
-- Name: schedule_overrides; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.schedule_overrides (
    id bigint NOT NULL,
    schedule_id bigint NOT NULL,
    class_date date NOT NULL,
    status character varying(16) NOT NULL,
    starts_at time without time zone,
    ends_at time without time zone,
    room character varying(40),
    reason character varying(500) DEFAULT ''::character varying NOT NULL,
    created_by bigint NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    target_date date,
    substitute_teacher_id bigint,
    CONSTRAINT ck_transfer_only_when_moved CHECK ((((status)::text = 'MOVED'::text) OR ((target_date IS NULL) AND (substitute_teacher_id IS NULL)))),
    CONSTRAINT schedule_overrides_check CHECK ((((status)::text = 'CANCELLED'::text) OR (((status)::text = 'MOVED'::text) AND (starts_at IS NOT NULL) AND (ends_at IS NOT NULL)))),
    CONSTRAINT schedule_overrides_status_check CHECK (((status)::text = ANY ((ARRAY['CANCELLED'::character varying, 'MOVED'::character varying])::text[])))
);


--
-- Name: schedule_overrides_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.schedule_overrides_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: schedule_overrides_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.schedule_overrides_id_seq OWNED BY public.schedule_overrides.id;


--
-- Name: semesters; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.semesters (
    id bigint NOT NULL,
    academic_year_id bigint NOT NULL,
    year_starts_on date NOT NULL,
    year_ends_on date NOT NULL,
    name character varying(80) NOT NULL,
    starts_on date NOT NULL,
    ends_on date NOT NULL,
    CONSTRAINT semesters_check CHECK (((year_starts_on <= starts_on) AND (starts_on < ends_on) AND (ends_on <= year_ends_on))),
    CONSTRAINT semesters_name_check CHECK ((btrim((name)::text) <> ''::text))
);


--
-- Name: semesters_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.semesters_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: semesters_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.semesters_id_seq OWNED BY public.semesters.id;


--
-- Name: student_groups; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.student_groups (
    id bigint NOT NULL,
    group_name character varying(60) NOT NULL,
    program_name character varying(120) DEFAULT ''::character varying NOT NULL,
    admission_year smallint NOT NULL,
    group_number smallint NOT NULL,
    required_credits integer DEFAULT 120 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    program_id bigint,
    CONSTRAINT student_groups_required_credits_check CHECK ((required_credits > 0))
);


--
-- Name: student_groups_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.student_groups_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: student_groups_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.student_groups_id_seq OWNED BY public.student_groups.id;


--
-- Name: students; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.students (
    id bigint NOT NULL,
    full_name character varying(160) NOT NULL,
    group_name character varying(60) NOT NULL,
    email character varying(160) NOT NULL,
    contract_total numeric(12,2) DEFAULT 0 NOT NULL,
    contract_paid numeric(12,2) DEFAULT 0 NOT NULL,
    admission_year smallint NOT NULL,
    group_number smallint NOT NULL,
    student_number smallint NOT NULL,
    student_group_id bigint NOT NULL
);


--
-- Name: students_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.students_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: students_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.students_id_seq OWNED BY public.students.id;


--
-- Name: teachers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.teachers (
    id bigint NOT NULL,
    full_name character varying(160) NOT NULL,
    email character varying(160) NOT NULL
);


--
-- Name: teachers_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.teachers_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: teachers_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.teachers_id_seq OWNED BY public.teachers.id;


--
-- Name: user_accounts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_accounts (
    id bigint NOT NULL,
    username character varying(80) NOT NULL,
    password_hash character varying(100) NOT NULL,
    role character varying(20) NOT NULL,
    student_id bigint,
    teacher_id bigint,
    enabled boolean DEFAULT true NOT NULL,
    reset_digest character varying(64),
    reset_expires_at timestamp with time zone,
    session_version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT user_accounts_check CHECK (((((role)::text = 'STUDENT'::text) AND (student_id IS NOT NULL) AND (teacher_id IS NULL)) OR (((role)::text = 'TEACHER'::text) AND (teacher_id IS NOT NULL) AND (student_id IS NULL)) OR (((role)::text = 'ADMIN'::text) AND (student_id IS NULL) AND (teacher_id IS NULL)))),
    CONSTRAINT user_accounts_role_check CHECK (((role)::text = ANY ((ARRAY['STUDENT'::character varying, 'TEACHER'::character varying, 'ADMIN'::character varying])::text[])))
);


--
-- Name: user_accounts_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.user_accounts_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: user_accounts_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.user_accounts_id_seq OWNED BY public.user_accounts.id;


--
-- Name: academic_programs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_programs ALTER COLUMN id SET DEFAULT nextval('public.academic_programs_id_seq'::regclass);


--
-- Name: academic_years id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_years ALTER COLUMN id SET DEFAULT nextval('public.academic_years_id_seq'::regclass);


--
-- Name: assignment_submissions id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submissions ALTER COLUMN id SET DEFAULT nextval('public.assignment_submissions_id_seq'::regclass);


--
-- Name: assignments id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments ALTER COLUMN id SET DEFAULT nextval('public.assignments_id_seq'::regclass);


--
-- Name: attendance id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance ALTER COLUMN id SET DEFAULT nextval('public.attendance_id_seq'::regclass);


--
-- Name: audit_log id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log ALTER COLUMN id SET DEFAULT nextval('public.audit_log_id_seq'::regclass);


--
-- Name: contract_payments id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_payments ALTER COLUMN id SET DEFAULT nextval('public.contract_payments_id_seq'::regclass);


--
-- Name: course_offerings id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings ALTER COLUMN id SET DEFAULT nextval('public.course_offerings_id_seq'::regclass);


--
-- Name: courses id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.courses ALTER COLUMN id SET DEFAULT nextval('public.courses_id_seq'::regclass);


--
-- Name: departments id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments ALTER COLUMN id SET DEFAULT nextval('public.departments_id_seq'::regclass);


--
-- Name: enrollments id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrollments ALTER COLUMN id SET DEFAULT nextval('public.enrollments_id_seq'::regclass);


--
-- Name: faculties id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.faculties ALTER COLUMN id SET DEFAULT nextval('public.faculties_id_seq'::regclass);


--
-- Name: grades id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grades ALTER COLUMN id SET DEFAULT nextval('public.grades_id_seq'::regclass);


--
-- Name: lesson_sessions id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lesson_sessions ALTER COLUMN id SET DEFAULT nextval('public.lesson_sessions_id_seq'::regclass);


--
-- Name: notifications id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications ALTER COLUMN id SET DEFAULT nextval('public.notifications_id_seq'::regclass);


--
-- Name: offering_enrollments id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_enrollments ALTER COLUMN id SET DEFAULT nextval('public.offering_enrollments_id_seq'::regclass);


--
-- Name: offering_grades id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_grades ALTER COLUMN id SET DEFAULT nextval('public.offering_grades_id_seq'::regclass);


--
-- Name: schedule id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule ALTER COLUMN id SET DEFAULT nextval('public.schedule_id_seq'::regclass);


--
-- Name: schedule_overrides id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_overrides ALTER COLUMN id SET DEFAULT nextval('public.schedule_overrides_id_seq'::regclass);


--
-- Name: semesters id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.semesters ALTER COLUMN id SET DEFAULT nextval('public.semesters_id_seq'::regclass);


--
-- Name: student_groups id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_groups ALTER COLUMN id SET DEFAULT nextval('public.student_groups_id_seq'::regclass);


--
-- Name: students id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students ALTER COLUMN id SET DEFAULT nextval('public.students_id_seq'::regclass);


--
-- Name: teachers id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teachers ALTER COLUMN id SET DEFAULT nextval('public.teachers_id_seq'::regclass);


--
-- Name: user_accounts id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts ALTER COLUMN id SET DEFAULT nextval('public.user_accounts_id_seq'::regclass);


--
-- Name: academic_programs academic_programs_department_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_programs
    ADD CONSTRAINT academic_programs_department_id_name_key UNIQUE (department_id, name);


--
-- Name: academic_programs academic_programs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_programs
    ADD CONSTRAINT academic_programs_pkey PRIMARY KEY (id);


--
-- Name: academic_years academic_years_id_starts_on_ends_on_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_years
    ADD CONSTRAINT academic_years_id_starts_on_ends_on_key UNIQUE (id, starts_on, ends_on);


--
-- Name: academic_years academic_years_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_years
    ADD CONSTRAINT academic_years_name_key UNIQUE (name);


--
-- Name: academic_years academic_years_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_years
    ADD CONSTRAINT academic_years_pkey PRIMARY KEY (id);


--
-- Name: assignment_submissions assignment_submissions_assignment_id_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submissions
    ADD CONSTRAINT assignment_submissions_assignment_id_student_id_key UNIQUE (assignment_id, student_id);


--
-- Name: assignment_submissions assignment_submissions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submissions
    ADD CONSTRAINT assignment_submissions_pkey PRIMARY KEY (id);


--
-- Name: assignments assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_pkey PRIMARY KEY (id);


--
-- Name: attendance attendance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance
    ADD CONSTRAINT attendance_pkey PRIMARY KEY (id);


--
-- Name: attendance attendance_schedule_id_class_date_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance
    ADD CONSTRAINT attendance_schedule_id_class_date_student_id_key UNIQUE (schedule_id, class_date, student_id);


--
-- Name: audit_log audit_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log
    ADD CONSTRAINT audit_log_pkey PRIMARY KEY (id);


--
-- Name: contract_payments contract_payments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_payments
    ADD CONSTRAINT contract_payments_pkey PRIMARY KEY (id);


--
-- Name: contract_payments contract_payments_receipt_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_payments
    ADD CONSTRAINT contract_payments_receipt_key UNIQUE (receipt);


--
-- Name: course_offerings course_offerings_course_id_semester_id_student_group_id_sec_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings
    ADD CONSTRAINT course_offerings_course_id_semester_id_student_group_id_sec_key UNIQUE (course_id, semester_id, student_group_id, section_number);


--
-- Name: course_offerings course_offerings_id_course_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings
    ADD CONSTRAINT course_offerings_id_course_id_key UNIQUE (id, course_id);


--
-- Name: course_offerings course_offerings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings
    ADD CONSTRAINT course_offerings_pkey PRIMARY KEY (id);


--
-- Name: courses courses_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.courses
    ADD CONSTRAINT courses_pkey PRIMARY KEY (id);


--
-- Name: departments departments_faculty_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_faculty_id_name_key UNIQUE (faculty_id, name);


--
-- Name: departments departments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_pkey PRIMARY KEY (id);


--
-- Name: enrollments enrollments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrollments
    ADD CONSTRAINT enrollments_pkey PRIMARY KEY (id);


--
-- Name: enrollments enrollments_student_id_course_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrollments
    ADD CONSTRAINT enrollments_student_id_course_id_key UNIQUE (student_id, course_id);


--
-- Name: faculties faculties_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.faculties
    ADD CONSTRAINT faculties_name_key UNIQUE (name);


--
-- Name: faculties faculties_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.faculties
    ADD CONSTRAINT faculties_pkey PRIMARY KEY (id);


--
-- Name: grades grades_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grades
    ADD CONSTRAINT grades_pkey PRIMARY KEY (id);


--
-- Name: grades grades_student_id_course_id_assessment_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grades
    ADD CONSTRAINT grades_student_id_course_id_assessment_key UNIQUE (student_id, course_id, assessment);


--
-- Name: legacy_grade_mappings legacy_grade_mappings_offering_grade_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legacy_grade_mappings
    ADD CONSTRAINT legacy_grade_mappings_offering_grade_id_key UNIQUE (offering_grade_id);


--
-- Name: legacy_grade_mappings legacy_grade_mappings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legacy_grade_mappings
    ADD CONSTRAINT legacy_grade_mappings_pkey PRIMARY KEY (grade_id);


--
-- Name: lesson_sessions lesson_sessions_id_schedule_id_class_date_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lesson_sessions
    ADD CONSTRAINT lesson_sessions_id_schedule_id_class_date_key UNIQUE (id, schedule_id, class_date);


--
-- Name: lesson_sessions lesson_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lesson_sessions
    ADD CONSTRAINT lesson_sessions_pkey PRIMARY KEY (id);


--
-- Name: lesson_sessions lesson_sessions_schedule_id_class_date_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lesson_sessions
    ADD CONSTRAINT lesson_sessions_schedule_id_class_date_key UNIQUE (schedule_id, class_date);


--
-- Name: notifications notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);


--
-- Name: offering_enrollments offering_enrollments_offering_id_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_enrollments
    ADD CONSTRAINT offering_enrollments_offering_id_student_id_key UNIQUE (offering_id, student_id);


--
-- Name: offering_enrollments offering_enrollments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_enrollments
    ADD CONSTRAINT offering_enrollments_pkey PRIMARY KEY (id);


--
-- Name: offering_grades offering_grades_enrollment_id_assessment_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_grades
    ADD CONSTRAINT offering_grades_enrollment_id_assessment_key UNIQUE (enrollment_id, assessment);


--
-- Name: offering_grades offering_grades_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_grades
    ADD CONSTRAINT offering_grades_pkey PRIMARY KEY (id);


--
-- Name: schedule_overrides schedule_overrides_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_overrides
    ADD CONSTRAINT schedule_overrides_pkey PRIMARY KEY (id);


--
-- Name: schedule_overrides schedule_overrides_schedule_id_class_date_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_overrides
    ADD CONSTRAINT schedule_overrides_schedule_id_class_date_key UNIQUE (schedule_id, class_date);


--
-- Name: schedule schedule_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule
    ADD CONSTRAINT schedule_pkey PRIMARY KEY (id);


--
-- Name: semesters semesters_academic_year_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.semesters
    ADD CONSTRAINT semesters_academic_year_id_name_key UNIQUE (academic_year_id, name);


--
-- Name: semesters semesters_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.semesters
    ADD CONSTRAINT semesters_pkey PRIMARY KEY (id);


--
-- Name: student_groups student_groups_admission_year_group_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_groups
    ADD CONSTRAINT student_groups_admission_year_group_number_key UNIQUE (admission_year, group_number);


--
-- Name: student_groups student_groups_group_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_groups
    ADD CONSTRAINT student_groups_group_name_key UNIQUE (group_name);


--
-- Name: student_groups student_groups_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_groups
    ADD CONSTRAINT student_groups_pkey PRIMARY KEY (id);


--
-- Name: students students_email_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_email_key UNIQUE (email);


--
-- Name: students students_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_pkey PRIMARY KEY (id);


--
-- Name: teachers teachers_email_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teachers
    ADD CONSTRAINT teachers_email_key UNIQUE (email);


--
-- Name: teachers teachers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teachers
    ADD CONSTRAINT teachers_pkey PRIMARY KEY (id);


--
-- Name: offering_grades uq_assignment_grade; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_grades
    ADD CONSTRAINT uq_assignment_grade UNIQUE (enrollment_id, assignment_id);


--
-- Name: user_accounts user_accounts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_pkey PRIMARY KEY (id);


--
-- Name: user_accounts user_accounts_reset_digest_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_reset_digest_key UNIQUE (reset_digest);


--
-- Name: user_accounts user_accounts_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_student_id_key UNIQUE (student_id);


--
-- Name: user_accounts user_accounts_teacher_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_teacher_id_key UNIQUE (teacher_id);


--
-- Name: user_accounts user_accounts_username_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_username_key UNIQUE (username);


--
-- Name: assignments_offering; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX assignments_offering ON public.assignments USING btree (offering_id) WHERE (offering_id IS NOT NULL);


--
-- Name: ix_assignments_course_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_assignments_course_due ON public.assignments USING btree (course_id, due_at);


--
-- Name: ix_attendance_schedule_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_attendance_schedule_date ON public.attendance USING btree (schedule_id, class_date DESC);


--
-- Name: ix_attendance_student_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_attendance_student_date ON public.attendance USING btree (student_id, class_date DESC);


--
-- Name: ix_audit_actor_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_audit_actor_created ON public.audit_log USING btree (actor_account_id, created_at DESC);


--
-- Name: ix_audit_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_audit_created ON public.audit_log USING btree (created_at DESC);


--
-- Name: ix_grade_history; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_grade_history ON public.audit_log USING btree (object_id, id DESC) WHERE ((object_type)::text = 'OFFERING_GRADE'::text);


--
-- Name: ix_groups_program; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_groups_program ON public.student_groups USING btree (program_id) WHERE (program_id IS NOT NULL);


--
-- Name: ix_legacy_grade_actor; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_legacy_grade_actor ON public.legacy_grade_mappings USING btree (confirmed_by);


--
-- Name: ix_lessons_start; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_lessons_start ON public.lesson_sessions USING btree (starts_at);


--
-- Name: ix_notifications_user_history; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_notifications_user_history ON public.notifications USING btree (user_account_id, created_at DESC);


--
-- Name: ix_notifications_user_unread; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_notifications_user_unread ON public.notifications USING btree (user_account_id, created_at DESC) WHERE (read_at IS NULL);


--
-- Name: ix_offering_enrollments_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_offering_enrollments_student ON public.offering_enrollments USING btree (student_id, offering_id);


--
-- Name: ix_offerings_group; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_offerings_group ON public.course_offerings USING btree (student_group_id, semester_id);


--
-- Name: ix_offerings_semester; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_offerings_semester ON public.course_offerings USING btree (semester_id);


--
-- Name: ix_offerings_teacher; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_offerings_teacher ON public.course_offerings USING btree (teacher_id, semester_id);


--
-- Name: ix_override_actual; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_override_actual ON public.schedule_overrides USING btree (COALESCE(target_date, class_date), schedule_id);


--
-- Name: ix_override_substitute; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_override_substitute ON public.schedule_overrides USING btree (substitute_teacher_id) WHERE (substitute_teacher_id IS NOT NULL);


--
-- Name: ix_payment_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_student ON public.contract_payments USING btree (student_id, paid_on DESC);


--
-- Name: ix_schedule_offering; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_schedule_offering ON public.schedule USING btree (offering_id) WHERE (offering_id IS NOT NULL);


--
-- Name: ix_students_group; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_students_group ON public.students USING btree (student_group_id);


--
-- Name: ix_submissions_assignment; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_submissions_assignment ON public.assignment_submissions USING btree (assignment_id, submitted_at DESC);


--
-- Name: ix_submissions_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_submissions_student ON public.assignment_submissions USING btree (student_id, submitted_at DESC);


--
-- Name: ux_attendance_lesson_student; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_attendance_lesson_student ON public.attendance USING btree (lesson_session_id, student_id) WHERE (lesson_session_id IS NOT NULL);


--
-- Name: ux_legacy_schedule_slot; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_legacy_schedule_slot ON public.schedule USING btree (course_id, group_name, day_of_week, starts_at) WHERE (active AND (group_name IS NOT NULL) AND (offering_id IS NULL));


--
-- Name: ux_notifications_dedupe; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_notifications_dedupe ON public.notifications USING btree (user_account_id, dedupe_key) WHERE (dedupe_key IS NOT NULL);


--
-- Name: ux_offering_schedule_slot; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_offering_schedule_slot ON public.schedule USING btree (offering_id, day_of_week, starts_at) WHERE (active AND (offering_id IS NOT NULL));


--
-- Name: ux_students_admission_group_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_students_admission_group_number ON public.students USING btree (admission_year, group_number, student_number);


--
-- Name: user_accounts revoke_disabled_sessions; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER revoke_disabled_sessions BEFORE UPDATE OF enabled ON public.user_accounts FOR EACH ROW WHEN ((old.enabled AND (NOT new.enabled))) EXECUTE FUNCTION public.revoke_disabled_sessions();


--
-- Name: academic_programs academic_programs_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_programs
    ADD CONSTRAINT academic_programs_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.departments(id);


--
-- Name: assignment_submissions assignment_submissions_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submissions
    ADD CONSTRAINT assignment_submissions_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES public.assignments(id) ON DELETE CASCADE;


--
-- Name: assignment_submissions assignment_submissions_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submissions
    ADD CONSTRAINT assignment_submissions_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: assignments assignments_course_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_course_id_fkey FOREIGN KEY (course_id) REFERENCES public.courses(id) ON DELETE CASCADE;


--
-- Name: assignments assignments_offering_fk; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_offering_fk FOREIGN KEY (offering_id, course_id) REFERENCES public.course_offerings(id, course_id);


--
-- Name: assignments assignments_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignments
    ADD CONSTRAINT assignments_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.teachers(id);


--
-- Name: attendance attendance_marked_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance
    ADD CONSTRAINT attendance_marked_by_fkey FOREIGN KEY (marked_by) REFERENCES public.user_accounts(id);


--
-- Name: attendance attendance_schedule_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance
    ADD CONSTRAINT attendance_schedule_id_fkey FOREIGN KEY (schedule_id) REFERENCES public.schedule(id) ON DELETE CASCADE;


--
-- Name: attendance attendance_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance
    ADD CONSTRAINT attendance_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: audit_log audit_log_actor_account_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log
    ADD CONSTRAINT audit_log_actor_account_id_fkey FOREIGN KEY (actor_account_id) REFERENCES public.user_accounts(id) ON DELETE SET NULL;


--
-- Name: contract_payments contract_payments_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_payments
    ADD CONSTRAINT contract_payments_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.user_accounts(id);


--
-- Name: contract_payments contract_payments_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.contract_payments
    ADD CONSTRAINT contract_payments_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: course_offerings course_offerings_course_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings
    ADD CONSTRAINT course_offerings_course_id_fkey FOREIGN KEY (course_id) REFERENCES public.courses(id);


--
-- Name: course_offerings course_offerings_semester_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings
    ADD CONSTRAINT course_offerings_semester_id_fkey FOREIGN KEY (semester_id) REFERENCES public.semesters(id);


--
-- Name: course_offerings course_offerings_student_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings
    ADD CONSTRAINT course_offerings_student_group_id_fkey FOREIGN KEY (student_group_id) REFERENCES public.student_groups(id);


--
-- Name: course_offerings course_offerings_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course_offerings
    ADD CONSTRAINT course_offerings_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.teachers(id);


--
-- Name: courses courses_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.courses
    ADD CONSTRAINT courses_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.teachers(id);


--
-- Name: departments departments_faculty_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.departments
    ADD CONSTRAINT departments_faculty_id_fkey FOREIGN KEY (faculty_id) REFERENCES public.faculties(id);


--
-- Name: enrollments enrollments_course_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrollments
    ADD CONSTRAINT enrollments_course_id_fkey FOREIGN KEY (course_id) REFERENCES public.courses(id) ON DELETE CASCADE;


--
-- Name: enrollments enrollments_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrollments
    ADD CONSTRAINT enrollments_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: attendance fk_attendance_lesson; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance
    ADD CONSTRAINT fk_attendance_lesson FOREIGN KEY (lesson_session_id, schedule_id, class_date) REFERENCES public.lesson_sessions(id, schedule_id, class_date);


--
-- Name: schedule fk_schedule_offering; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule
    ADD CONSTRAINT fk_schedule_offering FOREIGN KEY (offering_id, course_id) REFERENCES public.course_offerings(id, course_id);


--
-- Name: students fk_students_group; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT fk_students_group FOREIGN KEY (student_group_id) REFERENCES public.student_groups(id);


--
-- Name: grades grades_course_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grades
    ADD CONSTRAINT grades_course_id_fkey FOREIGN KEY (course_id) REFERENCES public.courses(id) ON DELETE CASCADE;


--
-- Name: grades grades_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grades
    ADD CONSTRAINT grades_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: legacy_grade_mappings legacy_grade_mappings_confirmed_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legacy_grade_mappings
    ADD CONSTRAINT legacy_grade_mappings_confirmed_by_fkey FOREIGN KEY (confirmed_by) REFERENCES public.user_accounts(id);


--
-- Name: legacy_grade_mappings legacy_grade_mappings_grade_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legacy_grade_mappings
    ADD CONSTRAINT legacy_grade_mappings_grade_id_fkey FOREIGN KEY (grade_id) REFERENCES public.grades(id);


--
-- Name: legacy_grade_mappings legacy_grade_mappings_offering_grade_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.legacy_grade_mappings
    ADD CONSTRAINT legacy_grade_mappings_offering_grade_id_fkey FOREIGN KEY (offering_grade_id) REFERENCES public.offering_grades(id);


--
-- Name: lesson_sessions lesson_sessions_schedule_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lesson_sessions
    ADD CONSTRAINT lesson_sessions_schedule_id_fkey FOREIGN KEY (schedule_id) REFERENCES public.schedule(id);


--
-- Name: notifications notifications_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.user_accounts(id);


--
-- Name: notifications notifications_user_account_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_user_account_id_fkey FOREIGN KEY (user_account_id) REFERENCES public.user_accounts(id) ON DELETE CASCADE;


--
-- Name: offering_enrollments offering_enrollments_offering_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_enrollments
    ADD CONSTRAINT offering_enrollments_offering_id_fkey FOREIGN KEY (offering_id) REFERENCES public.course_offerings(id);


--
-- Name: offering_enrollments offering_enrollments_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_enrollments
    ADD CONSTRAINT offering_enrollments_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: offering_grades offering_grades_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_grades
    ADD CONSTRAINT offering_grades_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES public.assignments(id);


--
-- Name: offering_grades offering_grades_enrollment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.offering_grades
    ADD CONSTRAINT offering_grades_enrollment_id_fkey FOREIGN KEY (enrollment_id) REFERENCES public.offering_enrollments(id);


--
-- Name: schedule schedule_course_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule
    ADD CONSTRAINT schedule_course_id_fkey FOREIGN KEY (course_id) REFERENCES public.courses(id) ON DELETE CASCADE;


--
-- Name: schedule_overrides schedule_overrides_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_overrides
    ADD CONSTRAINT schedule_overrides_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.user_accounts(id);


--
-- Name: schedule_overrides schedule_overrides_schedule_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_overrides
    ADD CONSTRAINT schedule_overrides_schedule_id_fkey FOREIGN KEY (schedule_id) REFERENCES public.schedule(id) ON DELETE CASCADE;


--
-- Name: schedule_overrides schedule_overrides_substitute_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.schedule_overrides
    ADD CONSTRAINT schedule_overrides_substitute_teacher_id_fkey FOREIGN KEY (substitute_teacher_id) REFERENCES public.teachers(id);


--
-- Name: semesters semesters_academic_year_id_year_starts_on_year_ends_on_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.semesters
    ADD CONSTRAINT semesters_academic_year_id_year_starts_on_year_ends_on_fkey FOREIGN KEY (academic_year_id, year_starts_on, year_ends_on) REFERENCES public.academic_years(id, starts_on, ends_on) ON UPDATE CASCADE;


--
-- Name: student_groups student_groups_program_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_groups
    ADD CONSTRAINT student_groups_program_id_fkey FOREIGN KEY (program_id) REFERENCES public.academic_programs(id);


--
-- Name: user_accounts user_accounts_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: user_accounts user_accounts_teacher_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_teacher_id_fkey FOREIGN KEY (teacher_id) REFERENCES public.teachers(id) ON DELETE CASCADE;


--
-- PostgreSQL database dump complete
--
