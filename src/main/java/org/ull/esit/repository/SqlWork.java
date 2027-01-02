package org.ull.esit.repository;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * JDBC work callback executed by {@link SqliteDatabase} while the shared connection lock is
 * held.
 *
 * @param <T> result type
 */
@FunctionalInterface
interface SqlWork<T> {

    /**
     * Executes JDBC operations using the supplied connection.
     *
     * @param connection the SQLite connection
     * @return the operation result
     * @throws SQLException if any JDBC statement fails
     */
    T run(Connection connection) throws SQLException;
}
