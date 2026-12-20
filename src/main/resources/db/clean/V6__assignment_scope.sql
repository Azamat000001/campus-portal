ALTER TABLE assignments
    ADD COLUMN offering_id BIGINT,
    ADD COLUMN published BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN max_score NUMERIC(5,2) NOT NULL DEFAULT 100 CHECK (max_score > 0 AND max_score <= 100),
    ADD COLUMN allow_resubmission BOOLEAN NOT NULL DEFAULT TRUE,
    ADD CONSTRAINT assignments_offering_fk FOREIGN KEY(offering_id,course_id)
        REFERENCES course_offerings(id,course_id);
CREATE INDEX assignments_offering ON assignments(offering_id) WHERE offering_id IS NOT NULL;

CREATE VIEW assignment_recipients AS
    SELECT a.id AS assignment_id,e.student_id
    FROM assignments a JOIN enrollments e ON e.course_id=a.course_id
    WHERE a.published AND a.offering_id IS NULL
    UNION ALL
    SELECT a.id,e.student_id
    FROM assignments a JOIN offering_enrollments e ON e.offering_id=a.offering_id
    WHERE a.published;
ALTER TABLE offering_grades ADD COLUMN assignment_id BIGINT REFERENCES assignments(id),
    ADD CONSTRAINT uq_assignment_grade UNIQUE (enrollment_id,assignment_id);
