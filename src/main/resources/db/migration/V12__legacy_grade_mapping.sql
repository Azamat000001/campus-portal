-- Only explicit, administrator-reviewed mappings. No automated legacy data changes.
CREATE TABLE legacy_grade_mappings (
    grade_id BIGINT PRIMARY KEY REFERENCES grades(id),
    offering_grade_id BIGINT NOT NULL UNIQUE REFERENCES offering_grades(id),
    confirmed_by BIGINT NOT NULL REFERENCES user_accounts(id),
    confirmed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    original_score NUMERIC(4,1) NOT NULL CHECK (original_score BETWEEN 0 AND 100),
    original_assessment VARCHAR(120) NOT NULL,
    original_graded_at DATE NOT NULL
);
CREATE INDEX ix_legacy_grade_actor ON legacy_grade_mappings(confirmed_by);
