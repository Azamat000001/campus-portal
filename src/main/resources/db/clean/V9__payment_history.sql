-- Never infer the dates of amounts already paid.
CREATE TABLE contract_payments (
  id BIGSERIAL PRIMARY KEY,
  student_id BIGINT NOT NULL REFERENCES students(id),
  receipt VARCHAR(80) NOT NULL UNIQUE CHECK (btrim(receipt) <> ''),
  amount NUMERIC(12,2) NOT NULL CHECK(amount > 0),
  paid_on DATE NOT NULL,
  recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  recorded_by BIGINT NOT NULL REFERENCES user_accounts(id)
);
CREATE INDEX ix_payment_student ON contract_payments(student_id,paid_on DESC);
