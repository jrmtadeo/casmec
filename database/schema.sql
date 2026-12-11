SET SESSION sql_mode = CONCAT(@@SESSION.sql_mode, ',STRICT_TRANS_TABLES,NO_ENGINE_SUBSTITUTION');

CREATE DATABASE IF NOT EXISTS casmec
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE casmec;

CREATE TABLE IF NOT EXISTS users (
  user_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username VARCHAR(100) NOT NULL,
  display_name VARCHAR(160) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  role ENUM('ADMIN_FRONTDESK', 'DOCTOR', 'PATIENT') NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  UNIQUE KEY uq_users_username (username),
  KEY idx_users_role_active (role, is_active)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS doctors (
  doctor_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  specialization VARCHAR(120) NOT NULL,
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (doctor_id),
  UNIQUE KEY uq_doctors_user (user_id),
  KEY idx_doctors_specialization_active (specialization, is_active),
  CONSTRAINT fk_doctors_user FOREIGN KEY (user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_doctors_created_by FOREIGN KEY (created_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS patients (
  patient_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  date_of_birth DATE NULL,
  phone VARCHAR(40) NULL,
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (patient_id),
  UNIQUE KEY uq_patients_user (user_id),
  KEY idx_patients_active_created (is_active, created_at),
  CONSTRAINT fk_patients_user FOREIGN KEY (user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_patients_created_by FOREIGN KEY (created_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS appointments (
  appointment_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  patient_id BIGINT UNSIGNED NOT NULL,
  doctor_id BIGINT UNSIGNED NULL,
  request_type ENUM('GENERAL_DOCTOR', 'PREVIOUS_DOCTOR') NOT NULL,
  scheduled_at DATETIME NOT NULL,
  reason VARCHAR(600) NOT NULL,
  status ENUM('REQUESTED', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED', 'CANCELLED')
    NOT NULL DEFAULT 'REQUESTED',
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  checked_by_user_id BIGINT UNSIGNED NULL,
  frontdesk_note VARCHAR(600) NULL,
  visit_date DATE NULL,
  diagnosis VARCHAR(1000) NULL,
  findings TEXT NULL,
  visit_notes TEXT NULL,
  recorded_by_user_id BIGINT UNSIGNED NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (appointment_id),
  KEY idx_appointments_patient_date (patient_id, scheduled_at),
  KEY idx_appointments_doctor_status_date (doctor_id, status, scheduled_at),
  KEY idx_appointments_status_date (status, scheduled_at),
  CONSTRAINT fk_appointments_patient FOREIGN KEY (patient_id)
    REFERENCES patients (patient_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_appointments_doctor FOREIGN KEY (doctor_id)
    REFERENCES doctors (doctor_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_appointments_created_by FOREIGN KEY (created_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_appointments_checked_by FOREIGN KEY (checked_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_appointments_recorded_by FOREIGN KEY (recorded_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS medical_records (
  record_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  patient_id BIGINT UNSIGNED NOT NULL,
  doctor_id BIGINT UNSIGNED NOT NULL,
  appointment_id BIGINT UNSIGNED NOT NULL,
  visit_date DATE NOT NULL,
  diagnosis VARCHAR(1000) NOT NULL,
  findings TEXT NOT NULL,
  notes TEXT NOT NULL,
  recorded_by_user_id BIGINT UNSIGNED NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (record_id),
  UNIQUE KEY uq_medical_records_appointment (appointment_id),
  KEY idx_medical_records_patient_date (patient_id, visit_date),
  KEY idx_medical_records_doctor_date (doctor_id, visit_date),
  CONSTRAINT fk_records_patient FOREIGN KEY (patient_id)
    REFERENCES patients (patient_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_records_doctor FOREIGN KEY (doctor_id)
    REFERENCES doctors (doctor_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_records_appointment FOREIGN KEY (appointment_id)
    REFERENCES appointments (appointment_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_records_recorded_by FOREIGN KEY (recorded_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS follow_up_schedules (
  follow_up_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  record_id BIGINT UNSIGNED NOT NULL,
  patient_id BIGINT UNSIGNED NOT NULL,
  doctor_id BIGINT UNSIGNED NOT NULL,
  scheduled_at DATETIME NOT NULL,
  notes VARCHAR(600) NOT NULL,
  status ENUM('SCHEDULED', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'SCHEDULED',
  created_by_user_id BIGINT UNSIGNED NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (follow_up_id),
  KEY idx_followups_patient_date (patient_id, scheduled_at, status),
  KEY idx_followups_doctor_date (doctor_id, scheduled_at, status),
  CONSTRAINT fk_followups_record FOREIGN KEY (record_id)
    REFERENCES medical_records (record_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_followups_patient FOREIGN KEY (patient_id)
    REFERENCES patients (patient_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_followups_doctor FOREIGN KEY (doctor_id)
    REFERENCES doctors (doctor_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT fk_followups_created_by FOREIGN KEY (created_by_user_id)
    REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB;
