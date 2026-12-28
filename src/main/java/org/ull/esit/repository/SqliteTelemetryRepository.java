package org.ull.esit.repository;

import org.ull.esit.model.OperatingState;
import org.ull.esit.model.SensorReading;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite-backed implementation of {@link TelemetryRepository}.
 *
 * <p>Readings are inserted with an auto-incrementing sequence so ingestion order is stable
 * even when multiple readings share the same device timestamp. Retention comparisons use
 * the server ingestion instant, independent of the appliance clock.</p>
 */
public final class SqliteTelemetryRepository implements TelemetryRepository {

    private final SqliteDatabase database;

    /**
     * Creates a repository using the supplied shared database.
     *
     * @param database database connection and transaction coordinator; must not be
     *                 {@code null}
     * @throws IllegalArgumentException if {@code database} is {@code null}
     */
    public SqliteTelemetryRepository(SqliteDatabase database) {
        if (database == null) {
            throw new IllegalArgumentException("database is required");
        }
        this.database = database;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void append(String applianceId, SensorReading reading, Instant ingestedAt) {
        if (applianceId == null || reading == null || ingestedAt == null) {
            throw new IllegalArgumentException("applianceId, reading and ingestedAt are required");
        }
        database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO telemetry_readings
                        (appliance_id, timestamp, temperature, power_usage, operating_state, ingested_at)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """)) {
                statement.setString(1, applianceId);
                statement.setString(2, Instants.encode(reading.timestamp()));
                SqliteApplianceRepository.setNullableDouble(statement, 3, reading.temperature());
                SqliteApplianceRepository.setNullableDouble(statement, 4, reading.powerUsage());
                SqliteApplianceRepository.setNullableString(statement, 5,
                        reading.operatingState() == null ? null : reading.operatingState().name());
                statement.setString(6, Instants.encode(ingestedAt));
                statement.executeUpdate();
            }
            return null;
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<SensorReading> findByAppliance(String applianceId) {
        return database.query(connection -> {
            List<SensorReading> readings = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT appliance_id, timestamp, temperature, power_usage, operating_state
                    FROM telemetry_readings
                    WHERE appliance_id = ?
                    ORDER BY id
                    """)) {
                statement.setString(1, applianceId);
                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        readings.add(readReading(resultSet));
                    }
                }
            }
            return List.copyOf(readings);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteOlderThan(Instant cutoff) {
        if (cutoff == null) {
            throw new IllegalArgumentException("cutoff is required");
        }
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM telemetry_readings WHERE ingested_at < ?")) {
                statement.setString(1, Instants.encode(cutoff));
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
                    "DELETE FROM telemetry_readings")) {
                return statement.executeUpdate();
            }
        });
    }

    private static SensorReading readReading(ResultSet resultSet) throws SQLException {
        SensorReading.Builder builder = new SensorReading.Builder()
                .applianceId(resultSet.getString("appliance_id"))
                .timestamp(Instants.decode(resultSet.getString("timestamp")));
        Double temperature = SqliteApplianceRepository.readNullableDouble(resultSet, "temperature");
        if (temperature != null) {
            builder.temperature(temperature);
        }
        Double powerUsage = SqliteApplianceRepository.readNullableDouble(resultSet, "power_usage");
        if (powerUsage != null) {
            builder.powerUsage(powerUsage);
        }
        String operatingState = resultSet.getString("operating_state");
        if (operatingState != null) {
            builder.operatingState(OperatingState.valueOf(operatingState));
        }
        return builder.build();
    }
}
