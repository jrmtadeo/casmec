USE casmec;

ALTER TABLE appointments
  ADD COLUMN visit_date DATE NULL,
  ADD COLUMN diagnosis VARCHAR(1000) NULL,
  ADD COLUMN findings TEXT NULL,
  ADD COLUMN visit_notes TEXT NULL,
  ADD COLUMN recorded_by_user_id BIGINT UNSIGNED NULL;

ALTER TABLE appointments
  ADD CONSTRAINT fk_appointments_recorded_by FOREIGN KEY (recorded_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE;
