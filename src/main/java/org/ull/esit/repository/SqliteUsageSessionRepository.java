package org.ull.esit.repository;

import org.ull.esit.model.UsageSession;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite-backed implementation of {@link UsageSessionRepository}.
 *
 * <p>Accumulated reading and temperature statistics are stored alongside each session so
 * they survive telemetry retention cleanup and data flushes.</p>
 */
public final class SqliteUsageSessionRepository implements UsageSessionRepository {

    private final SqliteDatabase database;

    /**
     * Creates a repository using the supplied shared database.
     *
     * @param database database connection and transaction coordinator; must not be
     *                 {@code null}
     * @throws IllegalArgumentException if {@code database} is {@code null}
     */
    public SqliteUsageSessionRepository(SqliteDatabase database) {
        if (database == null) {
            throw new IllegalArgumentException("database is required");
        }
        this.database = database;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void save(UsageSession session) {
        if (session == null) {
            throw new IllegalArgumentException("session is required");
        }
        database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO usage_sessions
                        (id, appliance_id, started_at, ended_at, reading_count, temperature_count,
                         current_temperature, minimum_temperature, maximum_temperature, temperature_sum)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(id) DO UPDATE SET
                        appliance_id = excluded.appliance_id,
                        started_at = excluded.started_at,
                        ended_at = excluded.ended_at,
                        reading_count = excluded.reading_count,
                        temperature_count = excluded.temperature_count,
                        current_temperature = excluded.current_temperature,
                        minimum_temperature = excluded.minimum_temperature,
                        maximum_temperature = excluded.maximum_temperature,
                        temperature_sum = excluded.temperature_sum
                    """)) {
                statement.setString(1, session.id());
                statement.setString(2, session.applianceId());
                statement.setString(3, Instants.encode(session.startedAt()));
                statement.setString(4, session.endedAt() == null
                        ? null
                        : Instants.encode(session.endedAt()));
                statement.setInt(5, session.readingCount());
                statement.setInt(6, session.temperatureCount());
                SqliteApplianceRepository.setNullableDouble(
                        statement, 7, session.currentTemperature());
                SqliteApplianceRepository.setNullableDouble(
                        statement, 8, session.minimumTemperature());
                SqliteApplianceRepository.setNullableDouble(
                        statement, 9, session.maximumTemperature());
                statement.setDouble(10, session.temperatureSum());
                statement.executeUpdate();
            }
            return null;
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<UsageSession> findByAppliance(String applianceId) {
        return database.query(connection -> {
            List<UsageSession> sessions = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT id, appliance_id, started_at, ended_at, reading_count, temperature_count,
                           current_temperature, minimum_temperature, maximum_temperature, temperature_sum
                    FROM usage_sessions
                    WHERE appliance_id = ?
                    ORDER BY started_at, id
                    """)) {
                statement.setString(1, applianceId);
                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        sessions.add(readSession(resultSet));
                    }
                }
            }
            return List.copyOf(sessions);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<UsageSession> findActiveByAppliance(String applianceId) {
        return database.query(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT id, appliance_id, started_at, ended_at, reading_count, temperature_count,
                           current_temperature, minimum_temperature, maximum_temperature, temperature_sum
                    FROM usage_sessions
                    WHERE appliance_id = ? AND ended_at IS NULL
                    ORDER BY started_at DESC, id DESC
                    LIMIT 1
                    """)) {
                statement.setString(1, applianceId);
                try (ResultSet resultSet = statement.executeQuery()) {
                    return resultSet.next()
                            ? Optional.of(readSession(resultSet))
                            : Optional.empty();
                }
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean deleteById(String sessionId) {
        if (sessionId == null) {
            throw new IllegalArgumentException("sessionId is required");
        }
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM usage_sessions WHERE id = ?")) {
                statement.setString(1, sessionId);
                return statement.executeUpdate() > 0;
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteCompleted() {
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM usage_sessions WHERE ended_at IS NOT NULL")) {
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
                    "DELETE FROM usage_sessions")) {
                return statement.executeUpdate();
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean hasActiveSessions() {
        return database.query(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT EXISTS(SELECT 1 FROM usage_sessions WHERE ended_at IS NULL)");
                 ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() && resultSet.getInt(1) != 0;
            }
        });
    }

    private static UsageSession readSession(ResultSet resultSet) throws SQLException {
        return new UsageSession(
                resultSet.getString("id"),
                resultSet.getString("appliance_id"),
                Instants.decode(resultSet.getString("started_at")),
                Instants.decode(resultSet.getString("ended_at")),
                resultSet.getInt("reading_count"),
                resultSet.getInt("temperature_count"),
                SqliteApplianceRepository.readNullableDouble(resultSet, "current_temperature"),
                SqliteApplianceRepository.readNullableDouble(resultSet, "minimum_temperature"),
                SqliteApplianceRepository.readNullableDouble(resultSet, "maximum_temperature"),
                resultSet.getDouble("temperature_sum"));
    }
}
