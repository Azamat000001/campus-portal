CREATE TABLE student_groups (
  id BIGSERIAL PRIMARY KEY,
  group_name VARCHAR(60) NOT NULL UNIQUE,
  program_name VARCHAR(120) NOT NULL DEFAULT '',
  admission_year SMALLINT NOT NULL,
  group_number SMALLINT NOT NULL,
  required_credits INT NOT NULL DEFAULT 120 CHECK (required_credits > 0),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  UNIQUE(admission_year, group_number)
);
CREATE TABLE students (
  id BIGSERIAL PRIMARY KEY,
  full_name VARCHAR(160) NOT NULL,
  group_name VARCHAR(60) NOT NULL,
  email VARCHAR(160) UNIQUE NOT NULL,
  contract_total NUMERIC(12,2) NOT NULL DEFAULT 0,
  contract_paid NUMERIC(12,2) NOT NULL DEFAULT 0,
  admission_year SMALLINT NOT NULL,
  group_number SMALLINT NOT NULL,
  student_number SMALLINT NOT NULL
);
CREATE UNIQUE INDEX ux_students_admission_group_number ON students(admission_year,group_number,student_number);

CREATE TABLE teachers (id BIGSERIAL PRIMARY KEY, full_name VARCHAR(160) NOT NULL, email VARCHAR(160) UNIQUE NOT NULL);
CREATE TABLE courses (id BIGSERIAL PRIMARY KEY, title VARCHAR(160) NOT NULL, teacher_id BIGINT REFERENCES teachers(id), credits INT NOT NULL DEFAULT 3, capacity INT NOT NULL DEFAULT 30, description TEXT DEFAULT '');
CREATE TABLE enrollments (id BIGSERIAL PRIMARY KEY, student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE, course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE, enrolled_at DATE NOT NULL DEFAULT CURRENT_DATE, UNIQUE(student_id,course_id));
CREATE TABLE schedule (id BIGSERIAL PRIMARY KEY, course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE, day_of_week INT NOT NULL CHECK(day_of_week BETWEEN 1 AND 7), starts_at TIME NOT NULL, ends_at TIME NOT NULL, room VARCHAR(40) NOT NULL);
ALTER TABLE schedule ADD COLUMN group_name VARCHAR(60);
CREATE TABLE grades (id BIGSERIAL PRIMARY KEY, student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE, course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE, score NUMERIC(4,1) NOT NULL CHECK(score BETWEEN 0 AND 100), assessment VARCHAR(120) NOT NULL, graded_at DATE NOT NULL DEFAULT CURRENT_DATE, UNIQUE(student_id,course_id,assessment));
CREATE TABLE user_accounts (id BIGSERIAL PRIMARY KEY, username VARCHAR(80) UNIQUE NOT NULL, password_hash VARCHAR(100) NOT NULL, role VARCHAR(20) NOT NULL CHECK(role IN ('STUDENT','TEACHER','ADMIN')), student_id BIGINT UNIQUE REFERENCES students(id) ON DELETE CASCADE, teacher_id BIGINT UNIQUE REFERENCES teachers(id) ON DELETE CASCADE, enabled BOOLEAN NOT NULL DEFAULT TRUE, CHECK ((role='STUDENT' AND student_id IS NOT NULL AND teacher_id IS NULL) OR (role='TEACHER' AND teacher_id IS NOT NULL AND student_id IS NULL) OR (role='ADMIN' AND student_id IS NULL AND teacher_id IS NULL)));
ALTER TABLE schedule ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE courses ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE students ADD COLUMN student_group_id BIGINT NOT NULL;
ALTER TABLE students ADD CONSTRAINT fk_students_group FOREIGN KEY(student_group_id) REFERENCES student_groups(id);
CREATE INDEX ix_students_group ON students(student_group_id);
CREATE UNIQUE INDEX ux_schedule_group_week_slot
  ON schedule(course_id,group_name,day_of_week,starts_at) WHERE group_name IS NOT NULL AND active;
CREATE TABLE schedule_overrides (
  id BIGSERIAL PRIMARY KEY,
  schedule_id BIGINT NOT NULL REFERENCES schedule(id) ON DELETE CASCADE,
  class_date DATE NOT NULL,
  status VARCHAR(16) NOT NULL CHECK(status IN ('CANCELLED','MOVED')),
  starts_at TIME,
  ends_at TIME,
  room VARCHAR(40),
  reason VARCHAR(500) NOT NULL DEFAULT '',
  created_by BIGINT NOT NULL REFERENCES user_accounts(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE(schedule_id,class_date),
  CHECK ((status='CANCELLED') OR (status='MOVED' AND starts_at IS NOT NULL AND ends_at IS NOT NULL))
);

CREATE TABLE attendance (
  id BIGSERIAL PRIMARY KEY,
  schedule_id BIGINT NOT NULL REFERENCES schedule(id) ON DELETE CASCADE,
  class_date DATE NOT NULL,
  student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE,
  status VARCHAR(20) NOT NULL CHECK(status IN ('PRESENT','ABSENT','LATE','EXCUSED')),
  note VARCHAR(500) NOT NULL DEFAULT '',
  marked_by BIGINT NOT NULL REFERENCES user_accounts(id),
  marked_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE(schedule_id,class_date,student_id)
);
CREATE INDEX ix_attendance_student_date ON attendance(student_id,class_date DESC);
CREATE INDEX ix_attendance_schedule_date ON attendance(schedule_id,class_date DESC);

CREATE TABLE notifications (
  id BIGSERIAL PRIMARY KEY,
  user_account_id BIGINT NOT NULL REFERENCES user_accounts(id) ON DELETE CASCADE,
  type VARCHAR(40) NOT NULL,
  title VARCHAR(180) NOT NULL,
  message VARCHAR(1000) NOT NULL,
  link VARCHAR(300),
  related_type VARCHAR(50),
  related_id BIGINT,
  created_by BIGINT REFERENCES user_accounts(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  read_at TIMESTAMPTZ
);
CREATE INDEX ix_notifications_user_unread ON notifications(user_account_id,created_at DESC) WHERE read_at IS NULL;
CREATE INDEX ix_notifications_user_history ON notifications(user_account_id,created_at DESC);
ALTER TABLE notifications ADD COLUMN dedupe_key VARCHAR(200);
CREATE UNIQUE INDEX ux_notifications_dedupe ON notifications(user_account_id,dedupe_key) WHERE dedupe_key IS NOT NULL;

CREATE TABLE assignments (
  id BIGSERIAL PRIMARY KEY,
  course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
  teacher_id BIGINT NOT NULL REFERENCES teachers(id),
  title VARCHAR(180) NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  due_at TIMESTAMPTZ NOT NULL,
  material_storage_key VARCHAR(300),
  material_original_name VARCHAR(255),
  material_mime_type VARCHAR(120),
  material_size BIGINT CHECK(material_size IS NULL OR material_size BETWEEN 1 AND 10485760),
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_assignments_course_due ON assignments(course_id,due_at);

CREATE TABLE assignment_submissions (
  id BIGSERIAL PRIMARY KEY,
  assignment_id BIGINT NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
  student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE,
  status VARCHAR(16) NOT NULL CHECK(status IN ('SUBMITTED','LATE','GRADED')),
  storage_key VARCHAR(300) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  mime_type VARCHAR(120) NOT NULL,
  file_size BIGINT NOT NULL CHECK(file_size BETWEEN 1 AND 10485760),
  student_comment VARCHAR(1000) NOT NULL DEFAULT '',
  teacher_comment VARCHAR(1000) NOT NULL DEFAULT '',
  score NUMERIC(5,2) CHECK(score IS NULL OR score BETWEEN 0 AND 100),
  submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  graded_at TIMESTAMPTZ,
  UNIQUE(assignment_id,student_id),
  CHECK ((status='GRADED' AND score IS NOT NULL) OR status<>'GRADED')
);
CREATE INDEX ix_submissions_assignment ON assignment_submissions(assignment_id,submitted_at DESC);
CREATE INDEX ix_submissions_student ON assignment_submissions(student_id,submitted_at DESC);

CREATE TABLE audit_log (
  id BIGSERIAL PRIMARY KEY,
  actor_account_id BIGINT REFERENCES user_accounts(id) ON DELETE SET NULL,
  action VARCHAR(80) NOT NULL,
  object_type VARCHAR(60) NOT NULL,
  object_id BIGINT,
  old_value JSONB,
  new_value JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX ix_audit_created ON audit_log(created_at DESC);
CREATE INDEX ix_audit_actor_created ON audit_log(actor_account_id,created_at DESC);
