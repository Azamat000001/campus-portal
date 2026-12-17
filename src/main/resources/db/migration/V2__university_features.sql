-- Add normalized group records without replacing existing students or group names.
ALTER TABLE students ADD COLUMN IF NOT EXISTS admission_year SMALLINT;
ALTER TABLE students ADD COLUMN IF NOT EXISTS group_number SMALLINT;
ALTER TABLE students ADD COLUMN IF NOT EXISTS student_number SMALLINT;
UPDATE students SET group_name='ИС-26',admission_year=26,group_number=12,student_number=1 WHERE email='alina@example.edu';
UPDATE students SET group_name='ИС-26',admission_year=26,group_number=12,student_number=2 WHERE email='timur@example.edu';
UPDATE students SET group_name='ПИ-26',admission_year=26,group_number=13,student_number=1 WHERE email='daria@example.edu';
WITH numbered AS (
  SELECT s.id,row_number() OVER(PARTITION BY s.group_name ORDER BY s.id)
         + COALESCE((SELECT max(e.student_number) FROM students e WHERE e.group_name=s.group_name AND e.student_number IS NOT NULL),0) AS row_no
  FROM students s WHERE s.admission_year IS NULL OR s.group_number IS NULL OR s.student_number IS NULL
)
UPDATE students s SET admission_year=COALESCE(s.admission_year,26),
  group_number=COALESCE(s.group_number,CASE WHEN s.group_name LIKE 'ПИ%' THEN 13 ELSE 12 END),
  student_number=COALESCE(s.student_number,n.row_no)
FROM numbered n WHERE n.id=s.id;
ALTER TABLE students ALTER COLUMN admission_year SET NOT NULL;
ALTER TABLE students ALTER COLUMN group_number SET NOT NULL;
ALTER TABLE students ALTER COLUMN student_number SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_students_admission_group_number ON students(admission_year,group_number,student_number);

ALTER TABLE schedule ADD COLUMN IF NOT EXISTS group_name VARCHAR(60);
ALTER TABLE schedule ADD COLUMN IF NOT EXISTS active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE courses ADD COLUMN IF NOT EXISTS active BOOLEAN NOT NULL DEFAULT TRUE;
CREATE TABLE IF NOT EXISTS user_accounts (
  id BIGSERIAL PRIMARY KEY, username VARCHAR(80) UNIQUE NOT NULL, password_hash VARCHAR(100) NOT NULL,
  role VARCHAR(20) NOT NULL CHECK(role IN ('STUDENT','TEACHER','ADMIN')),
  student_id BIGINT UNIQUE REFERENCES students(id) ON DELETE CASCADE,
  teacher_id BIGINT UNIQUE REFERENCES teachers(id) ON DELETE CASCADE,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  CHECK ((role='STUDENT' AND student_id IS NOT NULL AND teacher_id IS NULL)
      OR (role='TEACHER' AND teacher_id IS NOT NULL AND student_id IS NULL)
      OR (role='ADMIN' AND student_id IS NULL AND teacher_id IS NULL))
);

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
INSERT INTO student_groups(group_name,program_name,admission_year,group_number)
SELECT DISTINCT group_name,
       CASE WHEN group_name LIKE 'ИС%' THEN 'Информационные системы'
            WHEN group_name LIKE 'ПИ%' THEN 'Программная инженерия' ELSE 'Другая программа' END,
       admission_year,group_number
FROM students ON CONFLICT(group_name) DO NOTHING;
ALTER TABLE students ADD COLUMN student_group_id BIGINT;
UPDATE students s SET student_group_id=g.id FROM student_groups g
WHERE s.group_name=g.group_name AND s.student_group_id IS NULL;
ALTER TABLE students ALTER COLUMN student_group_id SET NOT NULL;
ALTER TABLE students ADD CONSTRAINT fk_students_group FOREIGN KEY(student_group_id) REFERENCES student_groups(id);
CREATE INDEX ix_students_group ON students(student_group_id);

-- Keep the development dataset available when baselining a database created by the older app.
INSERT INTO students(full_name,group_name,email,contract_total,contract_paid,admission_year,group_number,student_number,student_group_id)
SELECT v.full_name,v.group_name,v.email,v.contract_total,v.contract_paid,v.admission_year,v.group_number,v.student_number,g.id
FROM (VALUES
 ('Мадина Осмонова','ИС-26','madina@example.edu',120000::numeric,40000::numeric,26,12,3),
 ('Азат Токтосунов','ИС-26','azat@example.edu',120000::numeric,90000::numeric,26,12,4),
 ('Бекзат Касымов','ИС-26','bekzat@example.edu',120000::numeric,60000::numeric,26,12,5),
 ('Айгерим Султанова','ИС-26','aigerim@example.edu',120000::numeric,120000::numeric,26,12,6),
 ('Нурсултан Жээнбеков','ИС-26','nursultan@example.edu',120000::numeric,30000::numeric,26,12,7),
 ('София Петрова','ПИ-26','sofia@example.edu',115000::numeric,80000::numeric,26,13,2),
 ('Арсен Маматов','ПИ-26','arsen@example.edu',115000::numeric,50000::numeric,26,13,3),
 ('Диана Алиева','ПИ-26','diana@example.edu',115000::numeric,115000::numeric,26,13,4),
 ('Эмир Кадыров','ПИ-26','emir@example.edu',115000::numeric,65000::numeric,26,13,5),
 ('Камила Нурова','ПИ-26','kamila@example.edu',115000::numeric,25000::numeric,26,13,6)
) AS v(full_name,group_name,email,contract_total,contract_paid,admission_year,group_number,student_number)
JOIN student_groups g ON g.group_name=v.group_name ON CONFLICT(email) DO NOTHING;
INSERT INTO teachers(full_name,email) VALUES
 ('Нурия Ибраева','nuria@example.edu'),('Марат Садыков','marat@example.edu'),('Аида Жумабекова','aida@example.edu'),
 ('Ольга Смирнова','olga@example.edu'),('Бакыт Кенжебаев','bakyt@example.edu'),('Нурбек Алиев','nurbek@example.edu'),
 ('Айсулуу Токтогулова','aisuluu@example.edu') ON CONFLICT(email) DO NOTHING;
INSERT INTO courses(title,teacher_id,credits,capacity,description)
SELECT v.title,t.id,v.credits,30,v.description FROM (VALUES
 ('Алгоритмы и структуры данных','nurbek@example.edu',4,'Алгоритмы, структуры данных и оценка сложности'),
 ('Веб-разработка','aida@example.edu',4,'HTML, CSS, JavaScript и основы клиентской разработки'),
 ('Дискретная математика','marat@example.edu',3,'Логика, множества, графы и комбинаторика'),
 ('Английский язык','olga@example.edu',2,'Академический английский для IT'),
 ('Операционные системы','bakyt@example.edu',4,'Процессы, память, файлы и основы Linux'),
 ('UX/UI-дизайн','aisuluu@example.edu',3,'Основы пользовательских интерфейсов и прототипирования'),
 ('Командный проект','ruslan@example.edu',3,'Практика командной разработки программного продукта')
) AS v(title,teacher_email,credits,description) JOIN teachers t ON t.email=v.teacher_email
WHERE NOT EXISTS(SELECT 1 FROM courses c WHERE c.title=v.title);
UPDATE schedule s SET group_name='ИС-26' FROM courses c WHERE s.course_id=c.id AND s.group_name IS NULL AND c.title IN ('Базы данных','Java и Spring');
UPDATE schedule s SET day_of_week=2,starts_at='09:00',ends_at='10:30',room='Лаб. 301' FROM courses c WHERE s.course_id=c.id AND s.group_name='ИС-26' AND s.day_of_week=3 AND c.title='Java и Spring';
INSERT INTO schedule(course_id,day_of_week,starts_at,ends_at,room,group_name)
SELECT c.id,v.day_no,v.starts_at::time,v.ends_at::time,v.room,v.group_name FROM (VALUES
 ('Базы данных','ИС-26',1,'09:00','10:30','Ауд. 204'),('Алгоритмы и структуры данных','ИС-26',1,'11:00','12:30','Ауд. 205'),('Java и Spring','ИС-26',2,'09:00','10:30','Лаб. 301'),
 ('Дискретная математика','ИС-26',2,'11:00','12:30','Ауд. 110'),('Веб-разработка','ИС-26',3,'09:00','10:30','Лаб. 303'),('Английский язык','ИС-26',3,'11:00','12:30','Ауд. 214'),
 ('Операционные системы','ИС-26',4,'10:00','11:30','Лаб. 302'),('Командный проект','ИС-26',5,'09:00','10:30','Ауд. 401'),('UX/UI-дизайн','ИС-26',5,'11:00','12:30','Студия 2'),
 ('Java и Spring','ПИ-26',1,'09:00','10:30','Лаб. 301'),('Веб-разработка','ПИ-26',1,'11:00','12:30','Лаб. 303'),('Базы данных','ПИ-26',2,'09:00','10:30','Ауд. 204'),
 ('Английский язык','ПИ-26',2,'11:00','12:30','Ауд. 214'),('Алгоритмы и структуры данных','ПИ-26',3,'09:00','10:30','Ауд. 205'),('Операционные системы','ПИ-26',3,'11:00','12:30','Лаб. 302'),
 ('Дискретная математика','ПИ-26',4,'09:00','10:30','Ауд. 110'),('Командный проект','ПИ-26',4,'11:00','12:30','Ауд. 401'),('UX/UI-дизайн','ПИ-26',5,'10:00','11:30','Студия 2')
) AS v(title,group_name,day_no,starts_at,ends_at,room) JOIN courses c ON c.title=v.title
WHERE NOT EXISTS(SELECT 1 FROM schedule s WHERE s.course_id=c.id AND s.group_name=v.group_name AND s.day_of_week=v.day_no AND s.starts_at=v.starts_at::time);
INSERT INTO enrollments(student_id,course_id) SELECT s.id,c.id FROM students s CROSS JOIN courses c WHERE c.active ON CONFLICT(student_id,course_id) DO NOTHING;
INSERT INTO grades(student_id,course_id,score,assessment) SELECT e.student_id,e.course_id,(68+((e.student_id*7+e.course_id*11)%33))::numeric(4,1),'Практическая работа №1' FROM enrollments e ON CONFLICT(student_id,course_id,assessment) DO NOTHING;
INSERT INTO grades(student_id,course_id,score,assessment) SELECT e.student_id,e.course_id,(65+((e.student_id*13+e.course_id*5)%36))::numeric(4,1),'Рубежный контроль' FROM enrollments e ON CONFLICT(student_id,course_id,assessment) DO NOTHING;

-- Weekly pattern remains in schedule; dated exceptions represent cancelled or moved sessions.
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
