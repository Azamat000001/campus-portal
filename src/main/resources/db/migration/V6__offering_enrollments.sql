-- Legacy course-level rows remain independent until reviewed mappings exist.
CREATE TABLE faculties (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(160) NOT NULL UNIQUE CHECK (btrim(name) <> '')
);

CREATE TABLE departments (
    id BIGSERIAL PRIMARY KEY,
    faculty_id BIGINT NOT NULL REFERENCES faculties(id),
    name VARCHAR(160) NOT NULL CHECK (btrim(name) <> ''),
    UNIQUE (faculty_id, name)
);

CREATE TABLE academic_programs (
    id BIGSERIAL PRIMARY KEY,
    department_id BIGINT NOT NULL REFERENCES departments(id),
    name VARCHAR(160) NOT NULL CHECK (btrim(name) <> ''),
    UNIQUE (department_id, name)
);

ALTER TABLE student_groups ADD COLUMN program_id BIGINT REFERENCES academic_programs(id);
CREATE INDEX ix_groups_program ON student_groups(program_id) WHERE program_id IS NOT NULL;

CREATE TABLE offering_enrollments (
    id BIGSERIAL PRIMARY KEY,
    offering_id BIGINT NOT NULL REFERENCES course_offerings(id),
    student_id BIGINT NOT NULL REFERENCES students(id),
    enrolled_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (offering_id, student_id)
);
CREATE INDEX ix_offering_enrollments_student ON offering_enrollments(student_id, offering_id);

CREATE TABLE offering_grades (
    id BIGSERIAL PRIMARY KEY,
    enrollment_id BIGINT NOT NULL REFERENCES offering_enrollments(id),
    assessment VARCHAR(120) NOT NULL CHECK (btrim(assessment) <> ''),
    score NUMERIC(5,2) NOT NULL CHECK (score BETWEEN 0 AND 100),
    graded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (enrollment_id, assessment)
);
