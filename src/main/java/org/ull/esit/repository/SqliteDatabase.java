package org.ull.esit.repository;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.function.Supplier;

/**
 * SQLite connection holder, schema initializer and transaction coordinator.
 *
 * <p>The server uses one shared JDBC connection for its local SQLite database. Access is
 * serialized on this object, which keeps transactions simple: nested transaction requests
 * on the same thread join the active transaction, while requests from other threads wait
 * until the current operation finishes. All repositories use the same instance so
 * multi-repository service operations remain atomic.</p>
 *
 * <p>Parent directories for file-backed databases are created automatically. The magic
 * path {@code :memory:} creates a private in-memory SQLite database, useful for isolated
 * tests.</p>
 */
public final class SqliteDatabase implements AutoCloseable, TransactionManager {

    private static final String SCHEMA_RESOURCE = "/schema.sql";

    private final Connection connection;
    private int transactionDepth;
    private boolean closed;

    /**
     * Opens or creates a SQLite database at the supplied path and applies the schema.
     *
     * @param databasePath file path for a persistent database, or {@code :memory:} for a
     *                     temporary in-memory database
     * @throws IllegalArgumentException if {@code databasePath} is {@code null}
     * @throws PersistenceException     if the database cannot be opened or initialized
     */
    public SqliteDatabase(Path databasePath) {
        if (databasePath == null) {
            throw new IllegalArgumentException("databasePath is required");
        }
        try {
            String jdbcPath = prepareJdbcPath(databasePath);
            this.connection = DriverManager.getConnection("jdbc:sqlite:" + jdbcPath);
            configureConnection();
            initializeSchema();
        } catch (SQLException | IOException exception) {
            throw new PersistenceException("Failed to initialize SQLite database: " + databasePath, exception);
        }
    }

    /**
     * Executes JDBC work under the shared connection lock without opening a transaction.
     *
     * @param work the JDBC operation; must not be {@code null}
     * @param <T>  result type
     * @return the value returned by {@code work}
     * @throws PersistenceException if the JDBC operation fails
     */
    synchronized <T> T query(SqlWork<T> work) {
        ensureOpen();
        try {
            return work.run(connection);
        } catch (SQLException exception) {
            throw new PersistenceException("Database query failed", exception);
        }
    }

    /**
     * Executes JDBC work inside a transaction, joining an already active transaction when
     * called reentrantly on the same thread.
     *
     * @param work the JDBC operation; must not be {@code null}
     * @param <T>  result type
     * @return the value returned by {@code work}
     * @throws PersistenceException if the JDBC operation fails or the transaction rolls back
     */
    synchronized <T> T transaction(SqlWork<T> work) {
        ensureOpen();
        if (transactionDepth > 0) {
            try {
                return work.run(connection);
            } catch (SQLException exception) {
                throw new PersistenceException("Transaction operation failed", exception);
            }
        }
        try {
            connection.setAutoCommit(false);
            transactionDepth = 1;
            T result = work.run(connection);
            connection.commit();
            return result;
        } catch (SQLException exception) {
            rollbackQuietly(exception);
            throw new PersistenceException("Transaction failed", exception);
        } catch (RuntimeException exception) {
            rollbackQuietly(exception);
            throw exception;
        } finally {
            transactionDepth = 0;
            restoreAutoCommit();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public synchronized void run(Runnable work) {
        if (work == null) {
            throw new IllegalArgumentException("work is required");
        }
        transaction(connection -> {
            work.run();
            return null;
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public synchronized <T> T call(Supplier<T> work) {
        if (work == null) {
            throw new IllegalArgumentException("work is required");
        }
        return transaction(connection -> work.get());
    }

    /**
     * Closes the underlying connection. Closing an already closed database is harmless.
     *
     * @throws PersistenceException if closing the connection fails
     */
    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            connection.close();
        } catch (SQLException exception) {
            throw new PersistenceException("Failed to close SQLite database", exception);
        }
    }

    private static String prepareJdbcPath(Path databasePath) throws IOException {
        if (databasePath.toString().equals(":memory:")) {
            return ":memory:";
        }
        Path absolutePath = databasePath.toAbsolutePath();
        Path parent = absolutePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        return absolutePath.toString();
    }

    private void configureConnection() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        }
    }

    private void initializeSchema() throws SQLException, IOException {
        String schema = readSchema();
        try (Statement statement = connection.createStatement()) {
            for (String rawStatement : schema.split(";")) {
                String sql = rawStatement.trim();
                if (!sql.isEmpty()) {
                    statement.execute(sql);
                }
            }
        }
    }

    private static String readSchema() throws IOException {
        try (InputStream stream = SqliteDatabase.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (stream == null) {
                throw new IOException("Missing database schema resource: " + SCHEMA_RESOURCE);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void ensureOpen() {
        if (closed) {
            throw new PersistenceException("SQLite database is closed", new IllegalStateException("closed"));
        }
    }

    private void rollbackQuietly(Exception cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private void restoreAutoCommit() {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException exception) {
            throw new PersistenceException("Failed to restore auto-commit mode", exception);
        }
    }
}
