ALTER TABLE offering_grades
    DROP CONSTRAINT offering_grades_score_check,
    ALTER COLUMN score TYPE NUMERIC(7,2),
    ADD COLUMN max_score NUMERIC(7,2) NOT NULL DEFAULT 100,
    ADD COLUMN category VARCHAR(16) NOT NULL DEFAULT 'ASSIGNMENT',
    ADD COLUMN weight NUMERIC(7,2) NOT NULL DEFAULT 1,
    ADD CONSTRAINT grade_score_range CHECK (max_score > 0 AND score BETWEEN 0 AND max_score),
    ADD CONSTRAINT grade_positive_weight CHECK (weight > 0),
    ADD CONSTRAINT grade_category CHECK (category IN ('ASSIGNMENT','MIDTERM','EXAM','FINAL'));
CREATE INDEX ix_grade_history ON audit_log(object_id, id DESC) WHERE object_type='OFFERING_GRADE';
