package org.ull.esit.repository;

import org.ull.esit.model.ApplianceTask;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite-backed implementation of {@link TaskRepository}.
 *
 * <p>New tasks receive a monotonically increasing queue sequence that is preserved across
 * updates. Task listings are ordered by that sequence to provide a stable per-appliance
 * FIFO queue even when creation timestamps are equal.</p>
 */
public final class SqliteTaskRepository implements TaskRepository {

    private static final String TERMINAL_STATUS_LIST =
            "('COMPLETED', 'FAILED', 'CANCELLED')";

    private final SqliteDatabase database;

    /**
     * Creates a repository using the supplied shared database.
     *
     * @param database database connection and transaction coordinator; must not be
     *                 {@code null}
     * @throws IllegalArgumentException if {@code database} is {@code null}
     */
    public SqliteTaskRepository(SqliteDatabase database) {
        if (database == null) {
            throw new IllegalArgumentException("database is required");
        }
        this.database = database;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void save(ApplianceTask task) {
        if (task == null) {
            throw new IllegalArgumentException("task is required");
        }
        database.transaction(connection -> {
            if (exists(connection, task.id())) {
                update(connection, task);
            } else {
                insert(connection, task);
            }
            return null;
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<ApplianceTask> findById(String taskId) {
        if (taskId == null) {
            return Optional.empty();
        }
        return database.query(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT id, appliance_id, type, duration_minutes, level, target_temperature,
                           program, delay_minutes, status, created_at, started_at, completed_at,
                           error_message
                    FROM tasks
                    WHERE id = ?
                    """)) {
                statement.setString(1, taskId);
                try (ResultSet resultSet = statement.executeQuery()) {
                    return resultSet.next()
                            ? Optional.of(readTask(resultSet))
                            : Optional.empty();
                }
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<ApplianceTask> findByAppliance(String applianceId) {
        return database.query(connection -> {
            List<ApplianceTask> tasks = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT id, appliance_id, type, duration_minutes, level, target_temperature,
                           program, delay_minutes, status, created_at, started_at, completed_at,
                           error_message
                    FROM tasks
                    WHERE appliance_id = ?
                    ORDER BY queue_sequence
                    """)) {
                statement.setString(1, applianceId);
                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        tasks.add(readTask(resultSet));
                    }
                }
            }
            return List.copyOf(tasks);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteFinishedBefore(Instant cutoff) {
        if (cutoff == null) {
            throw new IllegalArgumentException("cutoff is required");
        }
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM tasks WHERE status IN " + TERMINAL_STATUS_LIST
                            + " AND completed_at IS NOT NULL AND completed_at < ?")) {
                statement.setString(1, Instants.encode(cutoff));
                return statement.executeUpdate();
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteFinished() {
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM tasks WHERE status IN " + TERMINAL_STATUS_LIST)) {
                return statement.executeUpdate();
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteAll() {
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM tasks")) {
                return statement.executeUpdate();
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean hasActiveTasks() {
        return database.query(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT EXISTS(SELECT 1 FROM tasks WHERE status IN ('SCHEDULED', 'RUNNING'))");
                 ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() && resultSet.getInt(1) != 0;
            }
        });
    }

    private static boolean exists(Connection connection, String taskId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM tasks WHERE id = ?")) {
            statement.setString(1, taskId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static void insert(Connection connection, ApplianceTask task) throws SQLException {
        long sequence = nextQueueSequence(connection);
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO tasks
                    (id, queue_sequence, appliance_id, type, duration_minutes, level,
                     target_temperature, program, delay_minutes, status, created_at, started_at,
                     completed_at, error_message)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            statement.setString(1, task.id());
            statement.setLong(2, sequence);
            statement.setString(3, task.applianceId());
            bindTaskColumns(statement, task, 4);
            statement.executeUpdate();
        }
    }

    private static void update(Connection connection, ApplianceTask task) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE tasks SET
                    type = ?,
                    duration_minutes = ?,
                    level = ?,
                    target_temperature = ?,
                    program = ?,
                    delay_minutes = ?,
                    status = ?,
                    created_at = ?,
                    started_at = ?,
                    completed_at = ?,
                    error_message = ?
                WHERE id = ? AND appliance_id = ?
                """)) {
            bindTaskColumns(statement, task, 1);
            statement.setString(12, task.id());
            statement.setString(13, task.applianceId());
            statement.executeUpdate();
        }
    }

    /**
     * Binds the eleven mutable task columns starting at the supplied one-based parameter
     * index: type, duration, level, target temperature, program, delay, status, created,
     * started, completed and error message.
     */
    private static void bindTaskColumns(
            PreparedStatement statement, ApplianceTask task, int offset) throws SQLException {
        TaskParameters parameters = task.parameters();
        statement.setString(offset, task.type().name());
        SqliteApplianceRepository.setNullableInteger(
                statement, offset + 1, parameters.durationMinutes());
        SqliteApplianceRepository.setNullableInteger(
                statement, offset + 2, parameters.level());
        SqliteApplianceRepository.setNullableDouble(
                statement, offset + 3, parameters.targetTemperature());
        SqliteApplianceRepository.setNullableString(
                statement, offset + 4, parameters.program());
        SqliteApplianceRepository.setNullableInteger(
                statement, offset + 5, parameters.delayMinutes());
        statement.setString(offset + 6, task.status().name());
        statement.setString(offset + 7, Instants.encode(task.createdAt()));
        statement.setString(offset + 8, task.startedAt() == null
                ? null
                : Instants.encode(task.startedAt()));
        statement.setString(offset + 9, task.completedAt() == null
                ? null
                : Instants.encode(task.completedAt()));
        SqliteApplianceRepository.setNullableString(
                statement, offset + 10, task.errorMessage());
    }

    private static long nextQueueSequence(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COALESCE(MAX(queue_sequence), 0) + 1 FROM tasks");
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }

    private static ApplianceTask readTask(ResultSet resultSet) throws SQLException {
        TaskParameters parameters = new TaskParameters(
                nullableInt(resultSet, "duration_minutes"),
                nullableInt(resultSet, "level"),
                SqliteApplianceRepository.readNullableDouble(resultSet, "target_temperature"),
                resultSet.getString("program"),
                nullableInt(resultSet, "delay_minutes"));
        return new ApplianceTask(
                resultSet.getString("id"),
                resultSet.getString("appliance_id"),
                TaskType.parse(resultSet.getString("type")),
                parameters,
                TaskStatus.parse(resultSet.getString("status")),
                Instants.decode(resultSet.getString("created_at")),
                Instants.decode(resultSet.getString("started_at")),
                Instants.decode(resultSet.getString("completed_at")),
                resultSet.getString("error_message"));
    }

    private static Integer nullableInt(ResultSet resultSet, String column) throws SQLException {
        int value = resultSet.getInt(column);
        return resultSet.wasNull() ? null : value;
    }
}
