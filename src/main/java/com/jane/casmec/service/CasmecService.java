package com.jane.casmec.service;

import com.jane.casmec.db.Database;
import com.jane.casmec.model.Role;
import com.jane.casmec.model.SessionUser;
import com.jane.casmec.security.PasswordUtil;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class CasmecService {
    public record DoctorOption(Long doctorId, String displayName, String specialization) {
        @Override
        public String toString() {
            if (doctorId == null) {
                return displayName;
            }
            return displayName + " · " + specialization;
        }
    }

    public record PatientRow(long patientId, String fullName, String username, LocalDate dateOfBirth, String phone) {
    }

    public record DoctorPatientRow(
            long patientId,
            String fullName,
            LocalDate dateOfBirth,
            String phone,
            long appointmentCount,
            LocalDateTime lastAppointment
    ) {
    }

    public record AppointmentRow(
            long appointmentId,
            long patientId,
            String patientName,
            Long doctorId,
            String doctorName,
            String specialization,
            String requestType,
            LocalDateTime scheduledAt,
            String reason,
            String status
    ) {
    }

    public record MedicalRecordRow(
            String recordId,
            LocalDate visitDate,
            String doctorName,
            String specialization,
            String diagnosis,
            String findings,
            String notes,
            String followUps
    ) {
    }

    public record AdminSummary(long patientCount, long doctorCount, long requestedCount, long todayCount) {
    }

    public int countUsers() throws SQLException {
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM users");
             ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getInt(1);
        }
    }

    public void createInitialAdmin(String fullName, String username, char[] password) throws SQLException {
        validateIdentity(fullName, username);
        validatePassword(password);

        try (Connection connection = Database.connect()) {
            acquireBootstrapLock(connection);
            try {
                connection.setAutoCommit(false);
                try {
                    if (countUsers(connection) != 0) {
                        throw new IllegalStateException("Initial setup is already complete.");
                    }
                    insertUser(connection, username, fullName, password, Role.ADMIN_FRONTDESK, false);
                    connection.commit();
                } catch (SQLException | RuntimeException exception) {
                    connection.rollback();
                    throw exception;
                }
            } finally {
                releaseBootstrapLock(connection);
            }
        }
    }

    public SessionUser authenticate(String username, char[] password) throws SQLException {
        if (username == null || username.isBlank() || password == null || password.length == 0) {
            throw new IllegalArgumentException("Enter your username and password.");
        }

        String sql = """
                SELECT u.user_id, u.username, u.display_name, u.password_hash, u.role,
                       u.is_active, u.must_change_password, d.doctor_id, p.patient_id
                FROM users u
                LEFT JOIN doctors d ON d.user_id = u.user_id AND d.is_active = TRUE
                LEFT JOIN patients p ON p.user_id = u.user_id AND p.is_active = TRUE
                WHERE u.username = ?
                """;
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username.trim());
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()
                        || !result.getBoolean("is_active")
                        || !PasswordUtil.verify(password, result.getString("password_hash"))) {
                    throw new IllegalArgumentException("Username or password is incorrect.");
                }

                Role role = Role.fromDatabase(result.getString("role"));
                long doctorIdValue = result.getLong("doctor_id");
                Long doctorId = result.wasNull() ? null : doctorIdValue;
                long patientIdValue = result.getLong("patient_id");
                Long patientId = result.wasNull() ? null : patientIdValue;

                if ((role == Role.DOCTOR && doctorId == null)
                        || (role == Role.PATIENT && patientId == null)) {
                    throw new SQLException("The account is missing its required doctor or patient profile.");
                }
                return new SessionUser(
                        result.getLong("user_id"),
                        result.getString("username"),
                        result.getString("display_name"),
                        role,
                        doctorId,
                        patientId,
                        result.getBoolean("must_change_password"));
            }
        }
    }

    public void changePassword(SessionUser actor, char[] newPassword) throws SQLException {
        validatePassword(newPassword);
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE users SET password_hash = ?, must_change_password = FALSE WHERE user_id = ? AND is_active = TRUE")) {
            statement.setString(1, PasswordUtil.hash(newPassword));
            statement.setLong(2, actor.userId());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("The account could not be updated. Sign in again and retry.");
            }
        }
    }

    public void registerPatient(SessionUser actor, String fullName, String username, char[] temporaryPassword,
                                LocalDate dateOfBirth, String phone) throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        validateIdentity(fullName, username);
        validatePassword(temporaryPassword);
        validatePatientDateOfBirth(dateOfBirth);
        validatePhone(phone);

        try (Connection connection = Database.connect()) {
            connection.setAutoCommit(false);
            try {
                long userId = insertUser(connection, username, fullName, temporaryPassword, Role.PATIENT, true);
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO patients (user_id, date_of_birth, phone, created_by_user_id) VALUES (?, ?, ?, ?)")) {
                    statement.setLong(1, userId);
                    if (dateOfBirth == null) {
                        statement.setNull(2, java.sql.Types.DATE);
                    } else {
                        statement.setDate(2, Date.valueOf(dateOfBirth));
                    }
                    statement.setString(3, blankToNull(phone));
                    statement.setLong(4, actor.userId());
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    public void registerPatientWithAppointment(SessionUser actor, String fullName, String username,
                                               char[] temporaryPassword, LocalDate dateOfBirth, String phone,
                                               long doctorId, LocalDateTime scheduledAt, String reason)
            throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        validateIdentity(fullName, username);
        validatePassword(temporaryPassword);
        validatePatientDateOfBirth(dateOfBirth);
        validatePhone(phone);
        validateAppointmentDetails(scheduledAt, reason);
        if (doctorId <= 0) {
            throw new IllegalArgumentException("Choose an active doctor for the first appointment.");
        }

        try (Connection connection = Database.connect()) {
            connection.setAutoCommit(false);
            try {
                if (!isActiveDoctor(connection, doctorId)) {
                    throw new IllegalArgumentException("Choose an active doctor.");
                }
                long userId = insertUser(connection, username, fullName, temporaryPassword, Role.PATIENT, true);
                long patientId;
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO patients (user_id, date_of_birth, phone, created_by_user_id) VALUES (?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, userId);
                    if (dateOfBirth == null) {
                        statement.setNull(2, java.sql.Types.DATE);
                    } else {
                        statement.setDate(2, Date.valueOf(dateOfBirth));
                    }
                    statement.setString(3, blankToNull(phone));
                    statement.setLong(4, actor.userId());
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("The patient profile was not created.");
                        }
                        patientId = keys.getLong(1);
                    }
                }
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO appointments
                          (patient_id, doctor_id, request_type, scheduled_at, reason, status, created_by_user_id)
                        VALUES (?, ?, 'GENERAL_DOCTOR', ?, ?, 'CONFIRMED', ?)
                        """)) {
                    statement.setLong(1, patientId);
                    statement.setLong(2, doctorId);
                    statement.setTimestamp(3, Timestamp.valueOf(scheduledAt));
                    statement.setString(4, reason.trim());
                    statement.setLong(5, actor.userId());
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    public void createDoctor(SessionUser actor, String fullName, String username, char[] temporaryPassword,
                             String specialization) throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        validateIdentity(fullName, username);
        validatePassword(temporaryPassword);
        if (specialization == null || specialization.isBlank()) {
            throw new IllegalArgumentException("Enter the doctor's specialization.");
        }
        if (specialization.trim().length() > 120) {
            throw new IllegalArgumentException("Specialization must be 120 characters or fewer.");
        }

        try (Connection connection = Database.connect()) {
            connection.setAutoCommit(false);
            try {
                long userId = insertUser(connection, username, fullName, temporaryPassword, Role.DOCTOR, true);
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO doctors (user_id, specialization, created_by_user_id) VALUES (?, ?, ?)")) {
                    statement.setLong(1, userId);
                    statement.setString(2, specialization.trim());
                    statement.setLong(3, actor.userId());
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    public List<PatientRow> listPatients(SessionUser actor) throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        String sql = """
                SELECT p.patient_id, u.display_name, u.username, p.date_of_birth, p.phone
                FROM patients p
                JOIN users u ON u.user_id = p.user_id
                WHERE p.is_active = TRUE AND u.is_active = TRUE
                ORDER BY u.display_name
                """;
        List<PatientRow> patients = new ArrayList<>();
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Date date = result.getDate("date_of_birth");
                patients.add(new PatientRow(
                        result.getLong("patient_id"),
                        result.getString("display_name"),
                        result.getString("username"),
                        date == null ? null : date.toLocalDate(),
                        result.getString("phone")));
            }
        }
        return patients;
    }

    public List<DoctorPatientRow> listPatientsForDoctor(SessionUser actor) throws SQLException {
        requireRole(actor, Role.DOCTOR);
        String sql = """
                SELECT p.patient_id, u.display_name, p.date_of_birth, p.phone,
                       COUNT(DISTINCT a.appointment_id) AS appointment_count,
                       MAX(a.scheduled_at) AS last_appointment
                FROM appointments a
                JOIN patients p ON p.patient_id = a.patient_id AND p.is_active = TRUE
                JOIN users u ON u.user_id = p.user_id AND u.is_active = TRUE
                WHERE a.doctor_id = ? AND a.status <> 'CANCELLED'
                GROUP BY p.patient_id, u.display_name, p.date_of_birth, p.phone
                ORDER BY u.display_name
                """;
        List<DoctorPatientRow> patients = new ArrayList<>();
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, actor.doctorId());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    Date date = result.getDate("date_of_birth");
                    Timestamp lastAppointment = result.getTimestamp("last_appointment");
                    patients.add(new DoctorPatientRow(
                            result.getLong("patient_id"),
                            result.getString("display_name"),
                            date == null ? null : date.toLocalDate(),
                            result.getString("phone"),
                            result.getLong("appointment_count"),
                            lastAppointment == null ? null : lastAppointment.toLocalDateTime()));
                }
            }
        }
        return patients;
    }

    public List<DoctorOption> listDoctors(SessionUser actor) throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        return queryDoctors("WHERE d.is_active = TRUE AND u.is_active = TRUE", new Object[0]);
    }

    public List<DoctorOption> listPreviousDoctors(SessionUser actor) throws SQLException {
        requireRole(actor, Role.PATIENT);
        String sql = """
                SELECT DISTINCT d.doctor_id, u.display_name, d.specialization
                FROM medical_records r
                JOIN doctors d ON d.doctor_id = r.doctor_id AND d.is_active = TRUE
                JOIN users u ON u.user_id = d.user_id AND u.is_active = TRUE
                WHERE r.patient_id = ?
                ORDER BY u.display_name
                """;
        List<DoctorOption> doctors = new ArrayList<>();
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, actor.patientId());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    doctors.add(new DoctorOption(
                            result.getLong("doctor_id"),
                            result.getString("display_name"),
                            result.getString("specialization")));
                }
            }
        }
        return doctors;
    }

    public List<AppointmentRow> listAppointmentsForFrontdesk(SessionUser actor) throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        return queryAppointments("""
                FROM appointments a
                JOIN patients p ON p.patient_id = a.patient_id
                JOIN users pu ON pu.user_id = p.user_id
                LEFT JOIN doctors d ON d.doctor_id = a.doctor_id
                LEFT JOIN users du ON du.user_id = d.user_id
                ORDER BY a.scheduled_at DESC
                """, new Object[0]);
    }

    public List<AppointmentRow> listAppointmentsForDoctor(SessionUser actor) throws SQLException {
        requireRole(actor, Role.DOCTOR);
        return queryAppointments("""
                FROM appointments a
                JOIN patients p ON p.patient_id = a.patient_id
                JOIN users pu ON pu.user_id = p.user_id
                LEFT JOIN doctors d ON d.doctor_id = a.doctor_id
                LEFT JOIN users du ON du.user_id = d.user_id
                WHERE a.doctor_id = ? AND a.status <> 'CANCELLED'
                ORDER BY a.scheduled_at
                """, new Object[]{actor.doctorId()});
    }

    public List<AppointmentRow> listAppointmentsForPatient(SessionUser actor) throws SQLException {
        requireRole(actor, Role.PATIENT);
        return queryAppointments("""
                FROM appointments a
                JOIN patients p ON p.patient_id = a.patient_id
                JOIN users pu ON pu.user_id = p.user_id
                LEFT JOIN doctors d ON d.doctor_id = a.doctor_id
                LEFT JOIN users du ON du.user_id = d.user_id
                WHERE a.patient_id = ?
                ORDER BY a.scheduled_at DESC
                """, new Object[]{actor.patientId()});
    }

    public List<MedicalRecordRow> listMedicalRecordsForPatient(SessionUser actor) throws SQLException {
        requireRole(actor, Role.PATIENT);
        return queryMedicalRecords("r.patient_id = ?", actor.patientId(), "a.patient_id = ?", actor.patientId());
    }

    public List<MedicalRecordRow> listMedicalRecordsForDoctor(SessionUser actor) throws SQLException {
        requireRole(actor, Role.DOCTOR);
        String assignedPatient = """
                patient_id IN (
                    SELECT assigned.patient_id
                    FROM appointments assigned
                    WHERE assigned.doctor_id = ? AND assigned.status <> 'CANCELLED'
                )
                """;
        return queryMedicalRecords(
                "r." + assignedPatient,
                actor.doctorId(),
                "a." + assignedPatient,
                actor.doctorId());
    }

    private List<MedicalRecordRow> queryMedicalRecords(String recordFilter, long recordFilterId,
                                                       String appointmentFilter, long appointmentFilterId)
            throws SQLException {
        String sql = """
                SELECT r.record_id, r.visit_date, du.display_name AS doctor_name, d.specialization,
                       r.diagnosis, r.findings, r.notes,
                       COALESCE((
                           SELECT GROUP_CONCAT(
                               CONCAT(DATE_FORMAT(f.scheduled_at, '%Y-%m-%d %H:%i'), ' — ', f.notes)
                               ORDER BY f.scheduled_at SEPARATOR '\\n')
                           FROM follow_up_schedules f
                           WHERE f.record_id = r.record_id AND f.status = 'SCHEDULED'
                       ), '') AS follow_ups
                FROM medical_records r
                JOIN doctors d ON d.doctor_id = r.doctor_id
                JOIN users du ON du.user_id = d.user_id
                WHERE""" + " " + recordFilter + "\n" + """
                UNION ALL
                SELECT CONCAT('appointment:', a.appointment_id) AS record_id,
                       a.visit_date, du.display_name AS doctor_name, d.specialization,
                       a.diagnosis, a.findings, COALESCE(a.visit_notes, '') AS notes,
                       '' AS follow_ups
                FROM appointments a
                JOIN doctors d ON d.doctor_id = a.doctor_id
                JOIN users du ON du.user_id = d.user_id
                WHERE""" + " " + appointmentFilter + "\n" + """
                  AND a.visit_date IS NOT NULL
                  AND NOT EXISTS (
                      SELECT 1 FROM medical_records r
                      WHERE r.appointment_id = a.appointment_id
                  )
                ORDER BY visit_date DESC, record_id DESC
                """;
        List<MedicalRecordRow> records = new ArrayList<>();
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, recordFilterId);
            statement.setLong(2, appointmentFilterId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    records.add(new MedicalRecordRow(
                            result.getString("record_id"),
                            result.getDate("visit_date").toLocalDate(),
                            result.getString("doctor_name"),
                            result.getString("specialization"),
                            result.getString("diagnosis"),
                            result.getString("findings"),
                            result.getString("notes"),
                            result.getString("follow_ups")));
                }
            }
        }
        return records;
    }

    public void recordWebVisit(SessionUser actor, long appointmentId, String diagnosis, String findings,
                               String notes) throws SQLException {
        requireRole(actor, Role.DOCTOR);
        if (diagnosis == null || diagnosis.isBlank() || findings == null || findings.isBlank()) {
            throw new IllegalArgumentException("Diagnosis and findings are required to save a visit.");
        }

        String sql = """
                UPDATE appointments
                SET status = 'COMPLETED', visit_date = CURRENT_DATE, diagnosis = ?,
                    findings = ?, visit_notes = ?, recorded_by_user_id = ?
                WHERE appointment_id = ? AND doctor_id = ?
                  AND status IN ('CONFIRMED', 'CHECKED_IN') AND recorded_by_user_id IS NULL
                """;
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, diagnosis.trim());
            statement.setString(2, findings.trim());
            statement.setString(3, notes == null ? "" : notes.trim());
            statement.setLong(4, actor.userId());
            statement.setLong(5, appointmentId);
            statement.setLong(6, actor.doctorId());
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException(
                        "This appointment is not assigned to you, is not ready for a visit, or already has a visit record.");
            }
        }
    }

    public AdminSummary getAdminSummary(SessionUser actor) throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        String sql = """
                SELECT
                  (SELECT COUNT(*) FROM patients WHERE is_active = TRUE) AS patients,
                  (SELECT COUNT(*) FROM doctors WHERE is_active = TRUE) AS doctors,
                  (SELECT COUNT(*) FROM appointments WHERE status = 'REQUESTED') AS requested,
                  (SELECT COUNT(*) FROM appointments WHERE DATE(scheduled_at) = CURRENT_DATE
                    AND status IN ('CONFIRMED', 'CHECKED_IN')) AS today_count
                """;
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            result.next();
            return new AdminSummary(
                    result.getLong("patients"),
                    result.getLong("doctors"),
                    result.getLong("requested"),
                    result.getLong("today_count"));
        }
    }

    public void requestAppointment(SessionUser actor, Long doctorId, String requestType,
                                  LocalDateTime scheduledAt, String reason) throws SQLException {
        requireRole(actor, Role.PATIENT);
        if (scheduledAt == null || !scheduledAt.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Choose a future appointment date and time.");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Add a short reason for the appointment request.");
        }
        if ("GENERAL_DOCTOR".equals(requestType)) {
            if (doctorId != null) {
                throw new IllegalArgumentException("A general-doctor request is assigned by the front desk.");
            }
        } else if ("PREVIOUS_DOCTOR".equals(requestType)) {
            if (doctorId == null || !isPreviousDoctor(actor.patientId(), doctorId)) {
                throw new IllegalArgumentException("Choose a doctor from your previous records or request a general doctor.");
            }
        } else {
            throw new IllegalArgumentException("Choose a valid doctor request type.");
        }

        String sql = """
                INSERT INTO appointments
                  (patient_id, doctor_id, request_type, scheduled_at, reason, created_by_user_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, actor.patientId());
            if (doctorId == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, doctorId);
            }
            statement.setString(3, requestType);
            statement.setTimestamp(4, Timestamp.valueOf(scheduledAt));
            statement.setString(5, reason.trim());
            statement.setLong(6, actor.userId());
            statement.executeUpdate();
        }
    }

    public void updateAppointment(SessionUser actor, AppointmentRow appointment, String nextStatus,
                                  Long assignedDoctorId, String frontdeskNote) throws SQLException {
        requireRole(actor, Role.ADMIN_FRONTDESK);
        if (!isAllowedTransition(appointment.status(), nextStatus)) {
            throw new IllegalArgumentException("That appointment status change is not allowed.");
        }
        if (("CONFIRMED".equals(nextStatus) || "CHECKED_IN".equals(nextStatus))
                && assignedDoctorId == null) {
            throw new IllegalArgumentException("Assign a doctor before confirming or checking in the appointment.");
        }
        if (assignedDoctorId != null && !isActiveDoctor(assignedDoctorId)) {
            throw new IllegalArgumentException("Choose an active doctor.");
        }

        String sql = """
                UPDATE appointments
                SET status = ?, doctor_id = ?,
                    checked_by_user_id = CASE WHEN ? = 'CHECKED_IN' THEN ? ELSE checked_by_user_id END,
                    frontdesk_note = ?
                WHERE appointment_id = ? AND status = ?
                """;
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, nextStatus);
            if (assignedDoctorId == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, assignedDoctorId);
            }
            statement.setString(3, nextStatus);
            statement.setLong(4, actor.userId());
            statement.setString(5, blankToNull(frontdeskNote));
            statement.setLong(6, appointment.appointmentId());
            statement.setString(7, appointment.status());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("The appointment changed while you were reviewing it. Refresh and retry.");
            }
        }
    }

    public void recordVisit(SessionUser actor, long appointmentId, String diagnosis, String findings,
                           String notes, LocalDateTime followUpAt, String followUpNotes) throws SQLException {
        requireRole(actor, Role.DOCTOR);
        if (diagnosis == null || diagnosis.isBlank() || findings == null || findings.isBlank()) {
            throw new IllegalArgumentException("Diagnosis and findings are required to save a visit.");
        }
        if (followUpAt != null && !followUpAt.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("The follow-up date and time must be in the future.");
        }

        try (Connection connection = Database.connect()) {
            connection.setAutoCommit(false);
            try {
                long patientId;
                String appointmentStatus;
                try (PreparedStatement statement = connection.prepareStatement("""
                        SELECT patient_id, status FROM appointments
                        WHERE appointment_id = ? AND doctor_id = ?
                        FOR UPDATE
                        """)) {
                    statement.setLong(1, appointmentId);
                    statement.setLong(2, actor.doctorId());
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new IllegalArgumentException("This appointment is not assigned to your doctor account.");
                        }
                        patientId = result.getLong("patient_id");
                        appointmentStatus = result.getString("status");
                    }
                }
                if (!"CONFIRMED".equals(appointmentStatus) && !"CHECKED_IN".equals(appointmentStatus)) {
                    throw new IllegalArgumentException("Only confirmed or checked-in appointments can be recorded.");
                }

                long recordId;
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO medical_records
                          (patient_id, doctor_id, appointment_id, visit_date, diagnosis, findings, notes, recorded_by_user_id)
                        VALUES (?, ?, ?, CURRENT_DATE, ?, ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, patientId);
                    statement.setLong(2, actor.doctorId());
                    statement.setLong(3, appointmentId);
                    statement.setString(4, diagnosis.trim());
                    statement.setString(5, findings.trim());
                    statement.setString(6, notes == null ? "" : notes.trim());
                    statement.setLong(7, actor.userId());
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("The visit record was not created.");
                        }
                        recordId = keys.getLong(1);
                    }
                }

                if (followUpAt != null) {
                    try (PreparedStatement statement = connection.prepareStatement("""
                            INSERT INTO follow_up_schedules
                              (record_id, patient_id, doctor_id, scheduled_at, notes, created_by_user_id)
                            VALUES (?, ?, ?, ?, ?, ?)
                            """)) {
                        statement.setLong(1, recordId);
                        statement.setLong(2, patientId);
                        statement.setLong(3, actor.doctorId());
                        statement.setTimestamp(4, Timestamp.valueOf(followUpAt));
                        statement.setString(5, followUpNotes == null ? "" : followUpNotes.trim());
                        statement.setLong(6, actor.userId());
                        statement.executeUpdate();
                    }
                }

                try (PreparedStatement statement = connection.prepareStatement("""
                        UPDATE appointments SET status = 'COMPLETED'
                        WHERE appointment_id = ? AND doctor_id = ? AND status IN ('CONFIRMED', 'CHECKED_IN')
                        """)) {
                    statement.setLong(1, appointmentId);
                    statement.setLong(2, actor.doctorId());
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("The appointment could not be marked complete.");
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private List<AppointmentRow> queryAppointments(String joins, Object[] parameters) throws SQLException {
        String sql = """
                SELECT a.appointment_id, a.patient_id, pu.display_name AS patient_name,
                       a.doctor_id, COALESCE(du.display_name, 'General doctor — unassigned') AS doctor_name,
                       COALESCE(d.specialization, 'Needs assignment') AS specialization,
                       a.request_type, a.scheduled_at, a.reason, a.status
                """ + joins;
        List<AppointmentRow> appointments = new ArrayList<>();
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    long doctorIdValue = result.getLong("doctor_id");
                    Long doctorId = result.wasNull() ? null : doctorIdValue;
                    appointments.add(new AppointmentRow(
                            result.getLong("appointment_id"),
                            result.getLong("patient_id"),
                            result.getString("patient_name"),
                            doctorId,
                            result.getString("doctor_name"),
                            result.getString("specialization"),
                            result.getString("request_type"),
                            result.getTimestamp("scheduled_at").toLocalDateTime(),
                            result.getString("reason"),
                            result.getString("status")));
                }
            }
        }
        return appointments;
    }

    private List<DoctorOption> queryDoctors(String clause, Object[] parameters) throws SQLException {
        String sql = """
                SELECT d.doctor_id, u.display_name, d.specialization
                FROM doctors d JOIN users u ON u.user_id = d.user_id
                """ + clause + " ORDER BY u.display_name";
        List<DoctorOption> doctors = new ArrayList<>();
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    doctors.add(new DoctorOption(
                            result.getLong("doctor_id"),
                            result.getString("display_name"),
                            result.getString("specialization")));
                }
            }
        }
        return doctors;
    }

    private boolean isPreviousDoctor(long patientId, long doctorId) throws SQLException {
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT COUNT(*) FROM medical_records r
                     JOIN doctors d ON d.doctor_id = r.doctor_id AND d.is_active = TRUE
                     JOIN users u ON u.user_id = d.user_id AND u.is_active = TRUE
                     WHERE r.patient_id = ? AND r.doctor_id = ?
                     """)) {
            statement.setLong(1, patientId);
            statement.setLong(2, doctorId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1) > 0;
            }
        }
    }

    private boolean isActiveDoctor(long doctorId) throws SQLException {
        try (Connection connection = Database.connect();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT COUNT(*) FROM doctors d
                     JOIN users u ON u.user_id = d.user_id
                     WHERE d.doctor_id = ? AND d.is_active = TRUE AND u.is_active = TRUE
                     """)) {
            statement.setLong(1, doctorId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1) == 1;
            }
        }
    }

    private static boolean isActiveDoctor(Connection connection, long doctorId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT COUNT(*) FROM doctors d
                JOIN users u ON u.user_id = d.user_id
                WHERE d.doctor_id = ? AND d.is_active = TRUE AND u.is_active = TRUE
                """)) {
            statement.setLong(1, doctorId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1) == 1;
            }
        }
    }

    private static void acquireBootstrapLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT GET_LOCK('casmec_first_admin', 10)");
             ResultSet result = statement.executeQuery()) {
            if (!result.next() || result.getInt(1) != 1) {
                throw new SQLException("Could not acquire the initial setup lock. Retry setup.");
            }
        }
    }

    private static void releaseBootstrapLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT RELEASE_LOCK('casmec_first_admin')")) {
            statement.executeQuery().close();
        }
    }

    private static int countUsers(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM users");
             ResultSet result = statement.executeQuery()) {
            result.next();
            return result.getInt(1);
        }
    }

    private static long insertUser(Connection connection, String username, String displayName, char[] password,
                                   Role role, boolean mustChangePassword) throws SQLException {
        String sql = """
                INSERT INTO users (username, display_name, password_hash, role, must_change_password)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, username.trim());
            statement.setString(2, displayName.trim());
            statement.setString(3, PasswordUtil.hash(password));
            statement.setString(4, role.name());
            statement.setBoolean(5, mustChangePassword);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("The user account was not created.");
                }
                return keys.getLong(1);
            }
        }
    }

    private static boolean isAllowedTransition(String current, String next) {
        return switch (current) {
            case "REQUESTED" -> "REQUESTED".equals(next) || "CONFIRMED".equals(next) || "CANCELLED".equals(next);
            case "CONFIRMED" -> "CONFIRMED".equals(next) || "CHECKED_IN".equals(next) || "CANCELLED".equals(next);
            case "CHECKED_IN" -> "CHECKED_IN".equals(next) || "CANCELLED".equals(next);
            default -> false;
        };
    }

    private static void validateIdentity(String fullName, String username) {
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Enter the person's full name.");
        }
        if (fullName.trim().length() > 160) {
            throw new IllegalArgumentException("Name must be 160 characters or fewer.");
        }
        if (username == null || username.isBlank() || username.trim().length() > 100) {
            throw new IllegalArgumentException("Enter a username of 1–100 characters.");
        }
    }

    private static void validatePatientDateOfBirth(LocalDate dateOfBirth) {
        if (dateOfBirth != null && dateOfBirth.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Date of birth cannot be in the future.");
        }
    }

    private static void validatePhone(String phone) {
        if (phone != null && phone.trim().length() > 40) {
            throw new IllegalArgumentException("Phone number must be 40 characters or fewer.");
        }
    }

    private static void validateAppointmentDetails(LocalDateTime scheduledAt, String reason) {
        if (scheduledAt == null || !scheduledAt.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Choose a future appointment date and time.");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 600) {
            throw new IllegalArgumentException("Enter an appointment reason of 1–600 characters.");
        }
    }

    private static void validatePassword(char[] password) {
        if (password == null || password.length < 12) {
            throw new IllegalArgumentException("Password must be at least 12 characters.");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void requireRole(SessionUser actor, Role expected) {
        if (actor == null || actor.role() != expected) {
            throw new SecurityException("This account is not permitted to perform that action.");
        }
    }
}
