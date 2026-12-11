package com.brightpath.db;

import java.sql.Connection;
import java.sql.SQLException;

/** A piece of database work that runs on a connection supplied by {@link Database#inTransaction}. */
@FunctionalInterface
public interface SqlWork<T> {

    T run(Connection connection) throws SQLException;
}
