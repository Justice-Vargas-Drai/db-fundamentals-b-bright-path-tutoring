package com.brightpath.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/** Opens connections using settings from the environment, so no credentials live in the repository. */
public final class Database {

    private Database() {
    }

    /** The caller owns the connection and must close it (use try-with-resources). */
    public static Connection open() throws SQLException {
        return DriverManager.getConnection(require("DB_URL"), require("DB_USER"), require("DB_PASSWORD"));
    }

    /**
     * Runs the work in one transaction on behalf of a staff member. The audit triggers read the staff id
     * from a transaction-local setting, so every change is logged with who made it. Any failure rolls back.
     */
    public static <T> T inTransaction(long staffId, SqlWork<T> work) throws SQLException {
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement =
                             connection.prepareStatement("SELECT set_config('app.staff_id', ?, true)")) {
                    statement.setString(1, Long.toString(staffId));
                    statement.execute();
                }
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            }
        }
    }

    private static String require(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Environment variable " + name + " is not set");
        }
        return value;
    }
}
