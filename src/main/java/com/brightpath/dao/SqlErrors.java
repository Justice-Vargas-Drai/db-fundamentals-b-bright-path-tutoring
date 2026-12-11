package com.brightpath.dao;

import java.sql.SQLException;

/** Turns raw SQL errors into messages a caller can act on, using the standard SQLSTATE codes. */
final class SqlErrors {

    static final String EXCLUSION_VIOLATION = "23P01";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String RESTRICT_VIOLATION = "23001";   // ON DELETE RESTRICT, as reported by PostgreSQL 18
    private static final String CHECK_VIOLATION = "23514";

    private SqlErrors() {
    }

    static DataAccessException translate(String action, SQLException e) {
        String state = e.getSQLState() == null ? "" : e.getSQLState();
        return switch (state) {
            case FOREIGN_KEY_VIOLATION, RESTRICT_VIOLATION -> new DataAccessException(
                    "Could not " + action + ": it refers to a record that does not exist, "
                            + "or other records still depend on it", e);
            case CHECK_VIOLATION -> new DataAccessException(
                    "Could not " + action + ": a business rule refused it", e);
            default -> new DataAccessException("Could not " + action, e);
        };
    }
}
