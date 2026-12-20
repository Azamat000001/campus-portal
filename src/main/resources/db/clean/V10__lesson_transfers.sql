ALTER TABLE schedule_overrides
    ADD COLUMN target_date DATE,
    ADD COLUMN substitute_teacher_id BIGINT REFERENCES teachers(id),
    ADD CONSTRAINT ck_transfer_only_when_moved CHECK (status='MOVED' OR (target_date IS NULL AND substitute_teacher_id IS NULL));
CREATE INDEX ix_override_actual ON schedule_overrides ((COALESCE(target_date,class_date)),schedule_id);
CREATE INDEX ix_override_substitute ON schedule_overrides(substitute_teacher_id) WHERE substitute_teacher_id IS NOT NULL;
