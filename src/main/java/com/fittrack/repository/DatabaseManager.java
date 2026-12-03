package com.fittrack.repository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.*;

public final class DatabaseManager {
    private final String url;

    public DatabaseManager(Path path) {
        url = "jdbc:sqlite:" + path.toAbsolutePath();
    }

    public Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        } catch (SQLException failure) {
            try { connection.close(); }
            catch (SQLException closeFailure) { failure.addSuppressed(closeFailure); }
            throw failure;
        }
        return connection;
    }

    public void initialize() throws SQLException, IOException {
        try (var resource = DatabaseManager.class.getResourceAsStream("/com/fittrack/schema.sql")) {
            if (resource == null) throw new IOException("Database schema resource is missing.");
            String schema = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
            transaction(connection -> {
                try (Statement statement = connection.createStatement()) {
                    for (String command : schema.split(";")) {
                        if (!command.isBlank()) statement.execute(command);
                    }
                }
                return null;
            });
        }
    }

    <T> T transaction(SqlOperation<T> operation) throws SQLException {
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                T result = operation.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                try { connection.rollback(); }
                catch (SQLException rollbackFailure) { failure.addSuppressed(rollbackFailure); }
                throw failure;
            }
        }
    }

    @FunctionalInterface
    interface SqlOperation<T> {
        T run(Connection connection) throws SQLException;
    }
}
