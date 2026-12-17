CREATE TABLE IF NOT EXISTS students (
  id BIGSERIAL PRIMARY KEY,
  full_name VARCHAR(160) NOT NULL,
  group_name VARCHAR(60) NOT NULL,
  email VARCHAR(160) UNIQUE NOT NULL,
  contract_total NUMERIC(12,2) NOT NULL DEFAULT 0,
  contract_paid NUMERIC(12,2) NOT NULL DEFAULT 0,
  admission_year SMALLINT,
  group_number SMALLINT,
  student_number SMALLINT
);
ALTER TABLE students ADD COLUMN IF NOT EXISTS admission_year SMALLINT;
ALTER TABLE students ADD COLUMN IF NOT EXISTS group_number SMALLINT;
ALTER TABLE students ADD COLUMN IF NOT EXISTS student_number SMALLINT;

UPDATE students SET group_name='ИС-26', admission_year=26, group_number=12, student_number=1 WHERE email='alina@example.edu';
UPDATE students SET group_name='ИС-26', admission_year=26, group_number=12, student_number=2 WHERE email='timur@example.edu';
UPDATE students SET group_name='ПИ-26', admission_year=26, group_number=13, student_number=1 WHERE email='daria@example.edu';
WITH numbered AS (
  SELECT s.id, row_number() OVER (PARTITION BY s.group_name ORDER BY s.id)
         + COALESCE((SELECT max(e.student_number) FROM students e WHERE e.group_name=s.group_name AND e.student_number IS NOT NULL),0) AS row_no
  FROM students s WHERE s.admission_year IS NULL OR s.group_number IS NULL OR s.student_number IS NULL
)
UPDATE students s SET admission_year=COALESCE(s.admission_year,26),
  group_number=COALESCE(s.group_number, CASE WHEN s.group_name LIKE 'ПИ%' THEN 13 ELSE 12 END),
  student_number=COALESCE(s.student_number,n.row_no)
FROM numbered n WHERE n.id=s.id;
ALTER TABLE students ALTER COLUMN admission_year SET NOT NULL;
ALTER TABLE students ALTER COLUMN group_number SET NOT NULL;
ALTER TABLE students ALTER COLUMN student_number SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_students_admission_group_number ON students(admission_year,group_number,student_number);

CREATE TABLE IF NOT EXISTS teachers (id BIGSERIAL PRIMARY KEY, full_name VARCHAR(160) NOT NULL, email VARCHAR(160) UNIQUE NOT NULL);
CREATE TABLE IF NOT EXISTS courses (id BIGSERIAL PRIMARY KEY, title VARCHAR(160) NOT NULL, teacher_id BIGINT REFERENCES teachers(id), credits INT NOT NULL DEFAULT 3, capacity INT NOT NULL DEFAULT 30, description TEXT DEFAULT '');
CREATE TABLE IF NOT EXISTS enrollments (id BIGSERIAL PRIMARY KEY, student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE, course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE, enrolled_at DATE NOT NULL DEFAULT CURRENT_DATE, UNIQUE(student_id,course_id));
CREATE TABLE IF NOT EXISTS schedule (id BIGSERIAL PRIMARY KEY, course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE, day_of_week INT NOT NULL CHECK(day_of_week BETWEEN 1 AND 7), starts_at TIME NOT NULL, ends_at TIME NOT NULL, room VARCHAR(40) NOT NULL);
ALTER TABLE schedule ADD COLUMN IF NOT EXISTS group_name VARCHAR(60);
CREATE TABLE IF NOT EXISTS grades (id BIGSERIAL PRIMARY KEY, student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE, course_id BIGINT NOT NULL REFERENCES courses(id) ON DELETE CASCADE, score NUMERIC(4,1) NOT NULL CHECK(score BETWEEN 0 AND 100), assessment VARCHAR(120) NOT NULL, graded_at DATE NOT NULL DEFAULT CURRENT_DATE, UNIQUE(student_id,course_id,assessment));
CREATE TABLE IF NOT EXISTS user_accounts (id BIGSERIAL PRIMARY KEY, username VARCHAR(80) UNIQUE NOT NULL, password_hash VARCHAR(100) NOT NULL, role VARCHAR(20) NOT NULL CHECK(role IN ('STUDENT','TEACHER','ADMIN')), student_id BIGINT UNIQUE REFERENCES students(id) ON DELETE CASCADE, teacher_id BIGINT UNIQUE REFERENCES teachers(id) ON DELETE CASCADE, enabled BOOLEAN NOT NULL DEFAULT TRUE, CHECK ((role='STUDENT' AND student_id IS NOT NULL AND teacher_id IS NULL) OR (role='TEACHER' AND teacher_id IS NOT NULL AND student_id IS NULL) OR (role='ADMIN' AND student_id IS NULL AND teacher_id IS NULL)));

INSERT INTO students(full_name,group_name,email,contract_total,contract_paid,admission_year,group_number,student_number) VALUES
 ('Алина Садыкова','ИС-26','alina@example.edu',120000,85000,26,12,1),
 ('Тимур Абдрахманов','ИС-26','timur@example.edu',120000,60000,26,12,2),
 ('Дарья Иванова','ПИ-26','daria@example.edu',115000,115000,26,13,1),
 ('Мадина Осмонова','ИС-26','madina@example.edu',120000,40000,26,12,3),
 ('Азат Токтосунов','ИС-26','azat@example.edu',120000,90000,26,12,4),
 ('Бекзат Касымов','ИС-26','bekzat@example.edu',120000,60000,26,12,5),
 ('Айгерим Султанова','ИС-26','aigerim@example.edu',120000,120000,26,12,6),
 ('Нурсултан Жээнбеков','ИС-26','nursultan@example.edu',120000,30000,26,12,7),
 ('София Петрова','ПИ-26','sofia@example.edu',115000,80000,26,13,2),
 ('Арсен Маматов','ПИ-26','arsen@example.edu',115000,50000,26,13,3),
 ('Диана Алиева','ПИ-26','diana@example.edu',115000,115000,26,13,4),
 ('Эмир Кадыров','ПИ-26','emir@example.edu',115000,65000,26,13,5),
 ('Камила Нурова','ПИ-26','kamila@example.edu',115000,25000,26,13,6)
ON CONFLICT(email) DO NOTHING;

INSERT INTO teachers(full_name,email) VALUES
 ('Елена Петрова','elena@example.edu'),('Руслан Асанов','ruslan@example.edu'),
 ('Нурия Ибраева','nuria@example.edu'),('Марат Садыков','marat@example.edu'),
 ('Аида Жумабекова','aida@example.edu'),('Ольга Смирнова','olga@example.edu'),
 ('Бакыт Кенжебаев','bakyt@example.edu'),('Нурбек Алиев','nurbek@example.edu'),
 ('Айсулуу Токтогулова','aisuluu@example.edu')
ON CONFLICT(email) DO NOTHING;

INSERT INTO courses(title,teacher_id,credits,capacity,description)
SELECT v.title,t.id,v.credits,30,v.description FROM (VALUES
 ('Базы данных','elena@example.edu',4,'Проектирование реляционных БД и SQL'),
 ('Java и Spring','ruslan@example.edu',5,'Создание серверных приложений на Java'),
 ('Алгоритмы и структуры данных','nurbek@example.edu',4,'Алгоритмы, структуры данных и оценка сложности'),
 ('Веб-разработка','aida@example.edu',4,'HTML, CSS, JavaScript и основы клиентской разработки'),
 ('Дискретная математика','marat@example.edu',3,'Логика, множества, графы и комбинаторика'),
 ('Английский язык','olga@example.edu',2,'Академический английский для IT'),
 ('Операционные системы','bakyt@example.edu',4,'Процессы, память, файлы и основы Linux'),
 ('UX/UI-дизайн','aisuluu@example.edu',3,'Основы пользовательских интерфейсов и прототипирования'),
 ('Командный проект','ruslan@example.edu',3,'Практика командной разработки программного продукта')
) AS v(title,teacher_email,credits,description) JOIN teachers t ON t.email=v.teacher_email
WHERE NOT EXISTS (SELECT 1 FROM courses c WHERE c.title=v.title);

UPDATE schedule sc SET group_name='ИС-26' FROM courses c
WHERE c.id=sc.course_id AND sc.group_name IS NULL AND c.title IN ('Базы данных','Java и Spring');
UPDATE schedule sc SET day_of_week=2,starts_at='09:00',ends_at='10:30',room='Лаб. 301' FROM courses c
WHERE c.id=sc.course_id AND c.title='Java и Spring' AND sc.group_name='ИС-26' AND sc.day_of_week=3;
INSERT INTO schedule(course_id,day_of_week,starts_at,ends_at,room,group_name)
SELECT c.id,v.day_no,v.starts_at::time,v.ends_at::time,v.room,v.group_name
FROM (VALUES
 ('Базы данных','ИС-26',1,'09:00','10:30','Ауд. 204'),('Алгоритмы и структуры данных','ИС-26',1,'11:00','12:30','Ауд. 205'),
 ('Java и Spring','ИС-26',2,'09:00','10:30','Лаб. 301'),('Дискретная математика','ИС-26',2,'11:00','12:30','Ауд. 110'),
 ('Веб-разработка','ИС-26',3,'09:00','10:30','Лаб. 303'),('Английский язык','ИС-26',3,'11:00','12:30','Ауд. 214'),
 ('Операционные системы','ИС-26',4,'10:00','11:30','Лаб. 302'),('Командный проект','ИС-26',5,'09:00','10:30','Ауд. 401'),
 ('UX/UI-дизайн','ИС-26',5,'11:00','12:30','Студия 2'),
 ('Java и Spring','ПИ-26',1,'09:00','10:30','Лаб. 301'),('Веб-разработка','ПИ-26',1,'11:00','12:30','Лаб. 303'),
 ('Базы данных','ПИ-26',2,'09:00','10:30','Ауд. 204'),('Английский язык','ПИ-26',2,'11:00','12:30','Ауд. 214'),
 ('Алгоритмы и структуры данных','ПИ-26',3,'09:00','10:30','Ауд. 205'),('Операционные системы','ПИ-26',3,'11:00','12:30','Лаб. 302'),
 ('Дискретная математика','ПИ-26',4,'09:00','10:30','Ауд. 110'),('Командный проект','ПИ-26',4,'11:00','12:30','Ауд. 401'),
 ('UX/UI-дизайн','ПИ-26',5,'10:00','11:30','Студия 2')
) AS v(title,group_name,day_no,starts_at,ends_at,room) JOIN courses c ON c.title=v.title
WHERE NOT EXISTS (SELECT 1 FROM schedule s WHERE s.course_id=c.id AND s.group_name=v.group_name AND s.day_of_week=v.day_no AND s.starts_at=v.starts_at::time);

INSERT INTO enrollments(student_id,course_id)
SELECT s.id,c.id FROM students s CROSS JOIN courses c
WHERE c.title IN ('Базы данных','Java и Spring','Алгоритмы и структуры данных','Веб-разработка','Дискретная математика','Английский язык','Операционные системы','UX/UI-дизайн','Командный проект')
ON CONFLICT(student_id,course_id) DO NOTHING;
INSERT INTO grades(student_id,course_id,score,assessment)
SELECT e.student_id,e.course_id,(68+((e.student_id*7+e.course_id*11)%33))::numeric(4,1),'Практическая работа №1'
FROM enrollments e ON CONFLICT(student_id,course_id,assessment) DO NOTHING;
INSERT INTO grades(student_id,course_id,score,assessment)
SELECT e.student_id,e.course_id,(65+((e.student_id*13+e.course_id*5)%36))::numeric(4,1),'Рубежный контроль'
FROM enrollments e ON CONFLICT(student_id,course_id,assessment) DO NOTHING;
