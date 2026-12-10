package com.jane.casmec.db;

import java.io.IOException;
import java.io.InputStream;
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
        String username = setting("casmec.db.username", "CASMEC_DB_USER", "db.username", "casmec_app");
        String password = setting("casmec.db.password", "CASMEC_DB_PASSWORD", "db.password", "");

        return DriverManager.getConnection(url, username, password);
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
}
