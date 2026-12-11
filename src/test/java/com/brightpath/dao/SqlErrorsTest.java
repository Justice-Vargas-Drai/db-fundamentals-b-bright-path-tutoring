package com.brightpath.dao;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class SqlErrorsTest {

    @Test
    void explainsForeignKeyViolation() {
        SQLException cause = new SQLException("violates foreign key constraint", "23503");

        DataAccessException e = SqlErrors.translate("delete student 1", cause);

        assertEquals("Could not delete student 1: it refers to a record that does not exist, "
                + "or other records still depend on it", e.getMessage());
        assertSame(cause, e.getCause());
    }
    @Test
    void explainsRestrictViolationLikeForeignKeyViolation() {
        SQLException cause = new SQLException("violates RESTRICT setting of foreign key constraint", "23001");

        DataAccessException e = SqlErrors.translate("delete student 1", cause);

        assertEquals("Could not delete student 1: it refers to a record that does not exist, "
                + "or other records still depend on it", e.getMessage());
        assertSame(cause, e.getCause());
    }

    @Test
    void explainsBusinessRuleViolation() {
        SQLException cause = new SQLException("Session 39 is full: it takes 1 student(s)", "23514");

        DataAccessException e = SqlErrors.translate("add participant", cause);

        assertEquals("Could not add participant: a business rule refused it", e.getMessage());
        assertSame(cause, e.getCause());
    }

    @Test
    void keepsCauseForAnyOtherError() {
        SQLException cause = new SQLException("connection refused", "08001");

        DataAccessException e = SqlErrors.translate("list students", cause);

        assertEquals("Could not list students", e.getMessage());
        assertSame(cause, e.getCause());
    }

    @Test
    void handlesErrorWithoutSqlState() {
        SQLException cause = new SQLException("unknown");

        DataAccessException e = SqlErrors.translate("read session 5", cause);

        assertEquals("Could not read session 5", e.getMessage());
        assertSame(cause, e.getCause());
    }
}
