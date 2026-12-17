-- Phase 3: additive only. No semester or offering is inferred from legacy rows.
CREATE TABLE academic_years (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(80) NOT NULL UNIQUE CHECK (btrim(name) <> ''),
    starts_on DATE NOT NULL,
    ends_on DATE NOT NULL,
    CHECK (starts_on < ends_on),
    UNIQUE (id, starts_on, ends_on)
);

-- Parent bounds are carried by a composite FK so even concurrent edits
-- cannot move a semester outside its year. Insert via SELECT from academic_years.
CREATE TABLE semesters (
    id BIGSERIAL PRIMARY KEY,
    academic_year_id BIGINT NOT NULL,
    year_starts_on DATE NOT NULL,
    year_ends_on DATE NOT NULL,
    name VARCHAR(80) NOT NULL CHECK (btrim(name) <> ''),
    starts_on DATE NOT NULL,
    ends_on DATE NOT NULL,
    FOREIGN KEY (academic_year_id, year_starts_on, year_ends_on)
        REFERENCES academic_years(id, starts_on, ends_on) ON UPDATE CASCADE,
    CHECK (year_starts_on <= starts_on AND starts_on < ends_on AND ends_on <= year_ends_on),
    UNIQUE (academic_year_id, name)
);

CREATE TABLE course_offerings (
    id BIGSERIAL PRIMARY KEY,
    course_id BIGINT NOT NULL REFERENCES courses(id),
    semester_id BIGINT NOT NULL REFERENCES semesters(id),
    teacher_id BIGINT NOT NULL REFERENCES teachers(id),
    student_group_id BIGINT NOT NULL REFERENCES student_groups(id),
    section_number INTEGER NOT NULL CHECK (section_number > 0),
    credits INTEGER NOT NULL CHECK (credits > 0),
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    UNIQUE (course_id, semester_id, student_group_id, section_number),
    UNIQUE (id, course_id)
);
CREATE INDEX ix_offerings_semester ON course_offerings(semester_id);
CREATE INDEX ix_offerings_teacher ON course_offerings(teacher_id, semester_id);
CREATE INDEX ix_offerings_group ON course_offerings(student_group_id, semester_id);

ALTER TABLE schedule ADD COLUMN offering_id BIGINT,
    ADD CONSTRAINT fk_schedule_offering FOREIGN KEY (offering_id, course_id)
        REFERENCES course_offerings(id, course_id);
CREATE INDEX ix_schedule_offering ON schedule(offering_id) WHERE offering_id IS NOT NULL;

-- class_date is the original date. Timestamps are local campus time.
CREATE TABLE lesson_sessions (
    id BIGSERIAL PRIMARY KEY,
    schedule_id BIGINT NOT NULL REFERENCES schedule(id),
    class_date DATE NOT NULL,
    starts_at TIMESTAMP NOT NULL,
    ends_at TIMESTAMP NOT NULL,
    room VARCHAR(40) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('SCHEDULED','MOVED','CANCELLED')),
    CHECK (starts_at < ends_at),
    CHECK (status <> 'SCHEDULED' OR starts_at::date = class_date),
    UNIQUE (schedule_id, class_date),
    UNIQUE (id, schedule_id, class_date)
);
CREATE INDEX ix_lessons_start ON lesson_sessions(starts_at);

ALTER TABLE attendance ADD COLUMN lesson_session_id BIGINT,
    ADD CONSTRAINT fk_attendance_lesson FOREIGN KEY (lesson_session_id, schedule_id, class_date)
        REFERENCES lesson_sessions(id, schedule_id, class_date);
CREATE UNIQUE INDEX ux_attendance_lesson_student ON attendance(lesson_session_id, student_id)
    WHERE lesson_session_id IS NOT NULL;
