package com.jane.casmec.db;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public final class Database {
    private static final Properties LOCAL_PROPERTIES = loadProperties();

    private Database() {
    }

    public static Connection connect() throws SQLException {
        String url = setting("casmec.db.url", "CASMEC_DB_URL", "db.url",
                "jdbc:mysql://localhost:3306/casmec?serverTimezone=UTC&sslMode=DISABLED&allowPublicKeyRetrieval=true");
        String username = setting("casmec.db.username", "CASMEC_DB_USER", "db.username", null);
        String password = setting("casmec.db.password", "CASMEC_DB_PASSWORD", "db.password", null);

        if (url.regionMatches(true, 0, "mysql://", 0, "mysql://".length())) {
            ConnectionSettings settings = parseMysqlUri(url);
            url = settings.jdbcUrl();
            if (username == null) {
                username = settings.username();
            }
            if (password == null) {
                password = settings.password();
            }
        } else if (!url.regionMatches(true, 0, "jdbc:mysql://", 0, "jdbc:mysql://".length())) {
            throw new SQLException("CASMEC_DB_URL must use mysql:// or jdbc:mysql://.");
        }

        return DriverManager.getConnection(url,
                username == null ? "casmec_app" : username,
                password == null ? "" : password);
    }

    static ConnectionSettings parseMysqlUri(String url) throws SQLException {
        try {
            URI uri = URI.create(url);
            String authority = uri.getRawAuthority();
            if (!"mysql".equalsIgnoreCase(uri.getScheme())
                    || authority == null
                    || uri.getHost() == null
                    || uri.getRawPath() == null
                    || !uri.getRawPath().startsWith("/")) {
                throw new IllegalArgumentException();
            }

            String username = null;
            String password = null;
            int userInfoEnd = authority.lastIndexOf('@');
            if (userInfoEnd >= 0) {
                String[] credentials = authority.substring(0, userInfoEnd).split(":", 2);
                username = decodeUriComponent(credentials[0]);
                if (credentials.length == 2) {
                    password = decodeUriComponent(credentials[1]);
                }
                authority = authority.substring(userInfoEnd + 1);
            }

            String jdbcUrl = "jdbc:mysql://" + authority + uri.getRawPath();
            if (uri.getRawQuery() != null) {
                jdbcUrl += "?" + uri.getRawQuery();
            }
            return new ConnectionSettings(jdbcUrl, username, password);
        } catch (IllegalArgumentException exception) {
            throw new SQLException("CASMEC_DB_URL must be a valid mysql:// connection URI.");
        }
    }

    private static String decodeUriComponent(String value) {
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    private static String setting(String systemProperty, String environmentVariable,
                                  String propertyFileKey, String defaultValue) {
        String value = System.getProperty(systemProperty);
        if (value == null || value.isBlank()) {
            value = System.getenv(environmentVariable);
        }
        if (value == null || value.isBlank()) {
            value = LOCAL_PROPERTIES.getProperty(propertyFileKey);
        }
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private static Properties loadProperties() {
        Properties properties = new Properties();
        Path config = Path.of("casmec.properties");
        if (Files.exists(config)) {
            try (InputStream input = Files.newInputStream(config)) {
                properties.load(input);
            } catch (IOException exception) {
                throw new ExceptionInInitializerError(exception);
            }
        }
        return properties;
    }

    record ConnectionSettings(String jdbcUrl, String username, String password) {
    }
}
