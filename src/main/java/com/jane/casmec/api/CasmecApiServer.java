package com.jane.casmec.api;

import com.jane.casmec.model.Role;
import com.jane.casmec.model.SessionUser;
import com.jane.casmec.service.CasmecService;
import com.jane.casmec.service.CasmecService.AdminSummary;
import com.jane.casmec.service.CasmecService.AppointmentRow;
import com.jane.casmec.service.CasmecService.DoctorPatientRow;
import com.jane.casmec.service.CasmecService.DoctorOption;
import com.jane.casmec.service.CasmecService.MedicalRecordRow;
import com.jane.casmec.service.CasmecService.PatientRow;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public final class CasmecApiServer {
    private static final Logger LOGGER = Logger.getLogger(CasmecApiServer.class.getName());
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final long SESSION_SECONDS = 8 * 60 * 60;

    private final CasmecService service;
    private final String host;
    private final int port;
    private final Set<String> allowedOrigins;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, AuthSession> sessions = new ConcurrentHashMap<>();
    private HttpServer server;

    public CasmecApiServer(CasmecService service, String host, int port) {
        this.service = service;
        this.host = host;
        this.port = port;
        String configuredOrigins = System.getenv().getOrDefault(
                "CASMEC_CORS_ORIGINS",
                "http://localhost:5173,http://127.0.0.1:5173");
        allowedOrigins = Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/api/casmec", this::handle);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "casmec-api");
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
        LOGGER.info("CASMEC API listening on " + host + ":" + port + "/api/casmec");
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();
        try {
            if ("GET".equals(method) && "/api/casmec/status".equals(path)) {
                sendJson(exchange, 200, "{\"status\":\"online\",\"database\":\"" + databaseStatus() + "\"}");
                return;
            }
            if ("POST".equals(method) && "/api/casmec/login".equals(path)) {
                login(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/casmec/logout".equals(path)) {
                logout(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/casmec/patients".equals(path)) {
                registerPatient(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/casmec/doctors".equals(path)) {
                createDoctor(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/casmec/visits".equals(path)) {
                recordVisit(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/casmec/change-password".equals(path)) {
                changePassword(exchange);
                return;
            }
            if ("GET".equals(method) && "/api/casmec/dashboard".equals(path)) {
                dashboard(exchange);
                return;
            }
            sendJson(exchange, 404, "{\"error\":\"Endpoint not found.\"}");
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, jsonError(exception.getMessage()));
        } catch (SecurityException exception) {
            sendJson(exchange, 403, jsonError(exception.getMessage()));
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "CASMEC API database operation failed (SQLState {0}, error code {1}).",
                    new Object[] {exception.getSQLState(), exception.getErrorCode()});
            sendJson(exchange, 503, "{\"error\":\"The CASMEC database is unavailable.\"}");
        } catch (Exception exception) {
            LOGGER.log(Level.SEVERE, "CASMEC API request failed.", exception);
            sendJson(exchange, 500, "{\"error\":\"The CASMEC API encountered an unexpected error.\"}");
        } finally {
            exchange.close();
        }
    }

    private String databaseStatus() throws SQLException {
        service.countUsers();
        return "connected";
    }

    private void login(HttpExchange exchange) throws IOException, SQLException {
        Map<String, String> body = parseObject(readBody(exchange));
        String username = body.get("username");
        String password = body.get("password");
        if (username == null || password == null) {
            throw new IllegalArgumentException("Username and password are required.");
        }

        SessionUser user = service.authenticate(username, password.toCharArray());

        byte[] tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        sessions.put(token, new AuthSession(user, Instant.now().plusSeconds(SESSION_SECONDS)));

        String json = """
                {"token":"%s","user":%s}
                """.formatted(token, userJson(user)).trim();
        sendJson(exchange, 200, json);
    }

    private void changePassword(HttpExchange exchange) throws IOException, SQLException {
        SessionUser actor = authenticatedUser(exchange);
        Map<String, String> body = parseObject(readBody(exchange));
        service.changePassword(actor, requiredValue(body, "newPassword").toCharArray());
        sendJson(exchange, 200, "{\"status\":\"password-changed\"}");
    }

    private void logout(HttpExchange exchange) throws IOException {
        String token = bearerToken(exchange);
        if (token != null) {
            sessions.remove(token);
        }
        sendJson(exchange, 200, "{\"status\":\"signed-out\"}");
    }

    private void dashboard(HttpExchange exchange) throws IOException, SQLException {
        SessionUser user = authenticatedUser(exchange);
        StringBuilder json = new StringBuilder();
        json.append("{\"user\":").append(userJson(user));
        String databaseOperation = "dashboard";
        try {
            if (user.role() == Role.ADMIN_FRONTDESK) {
                databaseOperation = "admin summary";
                AdminSummary summary = service.getAdminSummary(user);
                json.append(",\"summary\":{")
                        .append("\"patientCount\":").append(summary.patientCount()).append(',')
                        .append("\"doctorCount\":").append(summary.doctorCount()).append(',')
                        .append("\"requestedCount\":").append(summary.requestedCount()).append(',')
                        .append("\"todayCount\":").append(summary.todayCount()).append('}');
                databaseOperation = "front-desk appointments";
                json.append(",\"appointments\":").append(appointmentsJson(service.listAppointmentsForFrontdesk(user)));
                databaseOperation = "patient list";
                json.append(",\"patients\":").append(patientsJson(service.listPatients(user)));
                databaseOperation = "doctor list";
                json.append(",\"doctors\":").append(doctorsJson(service.listDoctors(user)));
            } else if (user.role() == Role.DOCTOR) {
                databaseOperation = "doctor appointments";
                json.append(",\"appointments\":").append(appointmentsJson(service.listAppointmentsForDoctor(user)));
                databaseOperation = "assigned patients";
                json.append(",\"patients\":").append(doctorPatientsJson(service.listPatientsForDoctor(user)));
                databaseOperation = "doctor medical records";
                json.append(",\"records\":").append(recordsJson(service.listMedicalRecordsForDoctor(user)));
            } else {
                databaseOperation = "patient appointments";
                json.append(",\"appointments\":").append(appointmentsJson(service.listAppointmentsForPatient(user)));
                databaseOperation = "patient medical records";
                json.append(",\"records\":").append(recordsJson(service.listMedicalRecordsForPatient(user)));
            }
        } catch (SQLException exception) {
            LOGGER.log(Level.SEVERE, "CASMEC dashboard database operation failed during " + databaseOperation
                    + " (SQLState " + exception.getSQLState() + ", error code " + exception.getErrorCode() + ")."
                    + ("42000".equals(exception.getSQLState()) && exception.getErrorCode() == 1064
                            ? " " + exception.getMessage() : ""));
            throw exception;
        }
        json.append('}');
        sendJson(exchange, 200, json.toString());
    }

    private void registerPatient(HttpExchange exchange) throws IOException, SQLException {
        SessionUser actor = authenticatedUser(exchange);
        Map<String, String> body = parseObject(readBody(exchange));
        String dateOfBirthValue = body.get("dateOfBirth");
        LocalDate dateOfBirth = dateOfBirthValue == null || dateOfBirthValue.isBlank()
                ? null : LocalDate.parse(dateOfBirthValue);
        long doctorId = Long.parseLong(requiredValue(body, "doctorId"));
        LocalDateTime scheduledAt = LocalDateTime.parse(requiredValue(body, "scheduledAt"));
        service.registerPatientWithAppointment(
                actor,
                requiredValue(body, "fullName"),
                requiredValue(body, "username"),
                requiredValue(body, "password").toCharArray(),
                dateOfBirth,
                body.get("phone"),
                doctorId,
                scheduledAt,
                requiredValue(body, "reason"));
        sendJson(exchange, 201, "{\"status\":\"patient-and-appointment-created\"}");
    }

    private void createDoctor(HttpExchange exchange) throws IOException, SQLException {
        SessionUser actor = authenticatedUser(exchange);
        Map<String, String> body = parseObject(readBody(exchange));
        service.createDoctor(
                actor,
                requiredValue(body, "fullName"),
                requiredValue(body, "username"),
                requiredValue(body, "password").toCharArray(),
                requiredValue(body, "specialization"));
        sendJson(exchange, 201, "{\"status\":\"doctor-created\"}");
    }

    private void recordVisit(HttpExchange exchange) throws IOException, SQLException {
        SessionUser actor = authenticatedUser(exchange);
        Map<String, String> body = parseObject(readBody(exchange));
        long appointmentId = Long.parseLong(requiredValue(body, "appointmentId"));
        service.recordWebVisit(
                actor,
                appointmentId,
                requiredValue(body, "diagnosis"),
                requiredValue(body, "findings"),
                body.get("notes"));
        sendJson(exchange, 200, "{\"status\":\"visit-recorded\"}");
    }

    private SessionUser authenticatedUser(HttpExchange exchange) throws IOException {
        String token = bearerToken(exchange);
        if (token == null) {
            throw new SecurityException("Sign in to access the CASMEC portal.");
        }
        AuthSession session = sessions.get(token);
        if (session == null || session.expiresAt().isBefore(Instant.now())) {
            sessions.remove(token);
            throw new SecurityException("Your CASMEC session has expired.");
        }
        return session.user();
    }

    private static String bearerToken(HttpExchange exchange) {
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        String token = authorization.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private static String userJson(SessionUser user) {
        return """
                {"id":%d,"username":%s,"displayName":%s,"role":%s,"mustChangePassword":%b}
                """.formatted(
                user.userId(),
                jsonString(user.username()),
                jsonString(user.displayName()),
                jsonString(user.role().name()),
                user.mustChangePassword()).trim();
    }

    private static String appointmentsJson(List<AppointmentRow> appointments) {
        StringBuilder json = new StringBuilder("[");
        for (int index = 0; index < appointments.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            AppointmentRow appointment = appointments.get(index);
            json.append("{")
                    .append("\"id\":").append(appointment.appointmentId()).append(',')
                    .append("\"patientName\":").append(jsonString(appointment.patientName())).append(',')
                    .append("\"doctorName\":").append(jsonString(appointment.doctorName())).append(',')
                    .append("\"specialization\":").append(jsonString(appointment.specialization())).append(',')
                    .append("\"requestType\":").append(jsonString(appointment.requestType())).append(',')
                    .append("\"scheduledAt\":").append(jsonString(format(appointment.scheduledAt()))).append(',')
                    .append("\"reason\":").append(jsonString(appointment.reason())).append(',')
                    .append("\"status\":").append(jsonString(appointment.status()))
                    .append('}');
        }
        return json.append(']').toString();
    }

    private static String patientsJson(List<PatientRow> patients) {
        StringBuilder json = new StringBuilder("[");
        for (int index = 0; index < patients.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            PatientRow patient = patients.get(index);
            json.append("{")
                    .append("\"id\":").append(patient.patientId()).append(',')
                    .append("\"fullName\":").append(jsonString(patient.fullName())).append(',')
                    .append("\"username\":").append(jsonString(patient.username())).append(',')
                    .append("\"dateOfBirth\":").append(jsonString(format(patient.dateOfBirth()))).append(',')
                    .append("\"phone\":").append(jsonString(patient.phone()))
                    .append('}');
        }
        return json.append(']').toString();
    }

    private static String doctorsJson(List<DoctorOption> doctors) {
        StringBuilder json = new StringBuilder("[");
        for (int index = 0; index < doctors.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            DoctorOption doctor = doctors.get(index);
            json.append("{")
                    .append("\"id\":").append(doctor.doctorId()).append(',')
                    .append("\"displayName\":").append(jsonString(doctor.displayName())).append(',')
                    .append("\"specialization\":").append(jsonString(doctor.specialization()))
                    .append('}');
        }
        return json.append(']').toString();
    }

    private static String doctorPatientsJson(List<DoctorPatientRow> patients) {
        StringBuilder json = new StringBuilder("[");
        for (int index = 0; index < patients.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            DoctorPatientRow patient = patients.get(index);
            json.append("{")
                    .append("\"id\":").append(patient.patientId()).append(',')
                    .append("\"fullName\":").append(jsonString(patient.fullName())).append(',')
                    .append("\"dateOfBirth\":").append(jsonString(format(patient.dateOfBirth()))).append(',')
                    .append("\"phone\":").append(jsonString(patient.phone())).append(',')
                    .append("\"appointmentCount\":").append(patient.appointmentCount()).append(',')
                    .append("\"lastAppointment\":").append(jsonString(format(patient.lastAppointment())))
                    .append('}');
        }
        return json.append(']').toString();
    }

    private static String recordsJson(List<MedicalRecordRow> records) {
        StringBuilder json = new StringBuilder("[");
        for (int index = 0; index < records.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            MedicalRecordRow record = records.get(index);
            json.append("{")
                    .append("\"id\":").append(jsonString(record.recordId())).append(',')
                    .append("\"visitDate\":").append(jsonString(format(record.visitDate()))).append(',')
                    .append("\"doctorName\":").append(jsonString(record.doctorName())).append(',')
                    .append("\"specialization\":").append(jsonString(record.specialization())).append(',')
                    .append("\"diagnosis\":").append(jsonString(record.diagnosis())).append(',')
                    .append("\"findings\":").append(jsonString(record.findings())).append(',')
                    .append("\"notes\":").append(jsonString(record.notes())).append(',')
                    .append("\"followUps\":").append(jsonString(record.followUps()))
                    .append('}');
        }
        return json.append(']').toString();
    }

    private static String format(LocalDateTime value) {
        return value == null ? "" : value.format(DATE_TIME_FORMAT);
    }

    private static String format(LocalDate value) {
        return value == null ? "" : value.toString();
    }

    private static String requiredValue(Map<String, String> values, String key) {
        String value = values.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("The " + key + " field is required.");
        }
        return value;
    }

    private static String jsonString(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder json = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\b' -> json.append("\\b");
                case '\f' -> json.append("\\f");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (character < 0x20) {
                        json.append(String.format("\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
                }
            }
        }
        return json.append('"').toString();
    }

    private static String jsonError(String message) {
        return "{\"error\":" + jsonString(message) + "}";
    }

    private void addCorsHeaders(HttpExchange exchange) {
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin != null && allowedOrigins.contains(origin)) {
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", origin);
        }
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Authorization, Content-Type");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("Vary", "Origin");
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.getResponseBody().close();
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseObject(String json) {
        Map<String, String> values = new HashMap<>();
        JsonReader reader = new JsonReader(json);
        reader.consume('{');
        reader.skipWhitespace();
        if (reader.consumeIf('}')) {
            return values;
        }
        while (true) {
            String key = reader.readString();
            reader.skipWhitespace();
            reader.consume(':');
            reader.skipWhitespace();
            String value = reader.readString();
            values.put(key, value);
            reader.skipWhitespace();
            if (reader.consumeIf('}')) {
                return values;
            }
            reader.consume(',');
            reader.skipWhitespace();
        }
    }

    private record AuthSession(SessionUser user, Instant expiresAt) {
    }

    private static final class JsonReader {
        private final String input;
        private int index;

        private JsonReader(String input) {
            this.input = input;
        }

        private void consume(char expected) {
            skipWhitespace();
            if (index >= input.length() || input.charAt(index) != expected) {
                throw new IllegalArgumentException("The request body is not valid JSON.");
            }
            index++;
        }

        private boolean consumeIf(char expected) {
            skipWhitespace();
            if (index < input.length() && input.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private String readString() {
            consume('"');
            StringBuilder value = new StringBuilder();
            while (index < input.length()) {
                char character = input.charAt(index++);
                if (character == '"') {
                    return value.toString();
                }
                if (character != '\\') {
                    value.append(character);
                    continue;
                }
                if (index >= input.length()) {
                    break;
                }
                char escaped = input.charAt(index++);
                switch (escaped) {
                    case '"' -> value.append('"');
                    case '\\' -> value.append('\\');
                    case '/' -> value.append('/');
                    case 'b' -> value.append('\b');
                    case 'f' -> value.append('\f');
                    case 'n' -> value.append('\n');
                    case 'r' -> value.append('\r');
                    case 't' -> value.append('\t');
                    case 'u' -> value.append(readUnicode());
                    default -> throw new IllegalArgumentException("The request body contains an invalid escape.");
                }
            }
            throw new IllegalArgumentException("The request body contains an unterminated string.");
        }

        private char readUnicode() {
            if (index + 4 > input.length()) {
                throw new IllegalArgumentException("The request body contains an invalid Unicode escape.");
            }
            try {
                char value = (char) Integer.parseInt(input.substring(index, index + 4), 16);
                index += 4;
                return value;
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("The request body contains an invalid Unicode escape.", exception);
            }
        }

        private void skipWhitespace() {
            while (index < input.length() && Character.isWhitespace(input.charAt(index))) {
                index++;
            }
        }
    }
}
