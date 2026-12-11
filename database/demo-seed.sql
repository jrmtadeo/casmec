-- Apply once after schema.sql to a new, isolated demo database only.
-- All people and health information below are fictional sample data.
-- These public passwords are for this demo only; only PBKDF2 hashes are stored.

INSERT INTO users (username, display_name, password_hash, role, is_active, must_change_password)
VALUES
  ('demo_frontdesk', 'Taylor Front Desk (Demo)',
   'pbkdf2_sha256$210000$c5m2jQxegL6u7L4DZxZTBg$cAzmWwTrByh0hPX7dmswezuMtiyMsuWCvaKaDTLJ-k0',
   'ADMIN_FRONTDESK', TRUE, FALSE),
  ('demo_doctor', 'Jordan Lee, MD (Demo)',
   'pbkdf2_sha256$210000$Fd1rAqcpG4ItW_jheczhpw$l7Aa_Qn2DWnNDr1m9y4QeMnWRF-QmZSi-_eszJUrJ_g',
   'DOCTOR', TRUE, FALSE),
  ('demo_patient', 'Alex Sample (Demo)',
   'pbkdf2_sha256$210000$oDuef0A0YoD2ORPW3Eccbg$U4JF6uLtre0RmMu7QjS8ZhBwWA8ibYQ6UK2_eOil4No',
   'PATIENT', TRUE, FALSE);

SET @demo_frontdesk_id = (SELECT user_id FROM users WHERE username = 'demo_frontdesk');
SET @demo_doctor_user_id = (SELECT user_id FROM users WHERE username = 'demo_doctor');
SET @demo_patient_user_id = (SELECT user_id FROM users WHERE username = 'demo_patient');

INSERT INTO doctors (user_id, specialization, created_by_user_id)
VALUES (@demo_doctor_user_id, 'General Practice', @demo_frontdesk_id);
SET @demo_doctor_id = LAST_INSERT_ID();

INSERT INTO patients (user_id, date_of_birth, phone, created_by_user_id)
VALUES (@demo_patient_user_id, '1990-01-01', '555-0101', @demo_frontdesk_id);
SET @demo_patient_id = LAST_INSERT_ID();

INSERT INTO appointments
  (patient_id, doctor_id, request_type, scheduled_at, reason, status, created_by_user_id)
VALUES
  (@demo_patient_id, @demo_doctor_id, 'PREVIOUS_DOCTOR',
   CURRENT_TIMESTAMP - INTERVAL 3 DAY,
   'Fictional portfolio demonstration appointment.',
   'COMPLETED', @demo_patient_user_id);
SET @demo_completed_appointment_id = LAST_INSERT_ID();

INSERT INTO medical_records
  (patient_id, doctor_id, appointment_id, visit_date, diagnosis, findings, notes, recorded_by_user_id)
VALUES
  (@demo_patient_id, @demo_doctor_id, @demo_completed_appointment_id,
   CURRENT_DATE - INTERVAL 3 DAY,
   'Sample consultation (fictional)',
   'Synthetic demonstration record; not clinical guidance.',
   'Example-only notes for the public portfolio demo.',
   @demo_doctor_user_id);

INSERT INTO appointments
  (patient_id, doctor_id, request_type, scheduled_at, reason, status, created_by_user_id)
VALUES
  (@demo_patient_id, @demo_doctor_id, 'PREVIOUS_DOCTOR',
   CURRENT_TIMESTAMP + INTERVAL 1 DAY,
   'Fictional follow-up demonstration appointment.',
   'CONFIRMED', @demo_patient_user_id);
