package org.ull.esit.repository;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.OperatingState;
import org.ull.esit.model.SensorReading;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite-backed implementation of {@link ApplianceRepository}.
 *
 * <p>Sensors and capabilities are stored in ordered child tables so their registration
 * order is preserved across restarts. Latest telemetry readings are stored in their own
 * table with the server ingestion instant used for retention cleanup.</p>
 */
public final class SqliteApplianceRepository implements ApplianceRepository {

    private final SqliteDatabase database;

    /**
     * Creates a repository using the supplied shared database.
     *
     * @param database database connection and transaction coordinator; must not be
     *                 {@code null}
     * @throws IllegalArgumentException if {@code database} is {@code null}
     */
    public SqliteApplianceRepository(SqliteDatabase database) {
        if (database == null) {
            throw new IllegalArgumentException("database is required");
        }
        this.database = database;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean add(Appliance appliance) {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        return database.transaction(connection -> {
            try (PreparedStatement insert = connection.prepareStatement("""
                    INSERT OR IGNORE INTO appliances
                        (id, name, type, manufacturer, model, network_address)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """)) {
                insert.setString(1, appliance.id());
                insert.setString(2, appliance.name());
                insert.setString(3, appliance.type());
                setNullableString(insert, 4, appliance.manufacturer());
                setNullableString(insert, 5, appliance.model());
                setNullableString(insert, 6, appliance.networkAddress());
                if (insert.executeUpdate() == 0) {
                    return false;
                }
            }
            insertOrderedValues(connection, "appliance_sensors", "sensor", appliance.id(),
                    new ArrayList<>(appliance.sensors()));
            insertOrderedValues(connection, "appliance_capabilities", "capability", appliance.id(),
                    appliance.capabilities().stream().map(Enum::name).toList());
            return true;
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Appliance> findById(String applianceId) {
        return database.query(connection -> loadAppliance(connection, applianceId));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Appliance> findAll() {
        return database.query(connection -> {
            List<String> ids = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT id FROM appliances ORDER BY id");
                 ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(resultSet.getString(1));
                }
            }
            List<Appliance> appliances = new ArrayList<>();
            for (String id : ids) {
                loadAppliance(connection, id).ifPresent(appliances::add);
            }
            return List.copyOf(appliances);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void saveLatestReading(String applianceId, SensorReading reading, Instant ingestedAt) {
        if (applianceId == null || reading == null || ingestedAt == null) {
            throw new IllegalArgumentException("applianceId, reading and ingestedAt are required");
        }
        database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO latest_readings
                        (appliance_id, timestamp, temperature, power_usage, operating_state, ingested_at)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT(appliance_id) DO UPDATE SET
                        timestamp = excluded.timestamp,
                        temperature = excluded.temperature,
                        power_usage = excluded.power_usage,
                        operating_state = excluded.operating_state,
                        ingested_at = excluded.ingested_at
                    """)) {
                statement.setString(1, applianceId);
                statement.setString(2, Instants.encode(reading.timestamp()));
                setNullableDouble(statement, 3, reading.temperature());
                setNullableDouble(statement, 4, reading.powerUsage());
                setNullableString(statement, 5,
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
    public Optional<SensorReading> findLatestReading(String applianceId) {
        return database.query(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT appliance_id, timestamp, temperature, power_usage, operating_state
                    FROM latest_readings
                    WHERE appliance_id = ?
                    """)) {
                statement.setString(1, applianceId);
                try (ResultSet resultSet = statement.executeQuery()) {
                    if (!resultSet.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(readReading(resultSet));
                }
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteLatestReadingsBefore(Instant cutoff) {
        if (cutoff == null) {
            throw new IllegalArgumentException("cutoff is required");
        }
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM latest_readings WHERE ingested_at < ?")) {
                statement.setString(1, Instants.encode(cutoff));
                return statement.executeUpdate();
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteAllLatestReadings() {
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM latest_readings")) {
                return statement.executeUpdate();
            }
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int deleteAllAppliances() {
        return database.transaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM appliances")) {
                return statement.executeUpdate();
            }
        });
    }

    private Optional<Appliance> loadAppliance(Connection connection, String applianceId)
            throws SQLException {
        Appliance.Builder builder = new Appliance.Builder();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id, name, type, manufacturer, model, network_address
                FROM appliances
                WHERE id = ?
                """)) {
            statement.setString(1, applianceId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                builder.id(resultSet.getString("id"))
                        .name(resultSet.getString("name"))
                        .type(resultSet.getString("type"))
                        .manufacturer(resultSet.getString("manufacturer"))
                        .model(resultSet.getString("model"))
                        .networkAddress(resultSet.getString("network_address"));
            }
        }
        List<String> sensors = loadOrderedValues(
                connection, "appliance_sensors", "sensor", applianceId);
        sensors.forEach(builder::addSensor);
        List<String> capabilities = loadOrderedValues(
                connection, "appliance_capabilities", "capability", applianceId);
        for (String capability : capabilities) {
            builder.addCapability(ApplianceCapability.parse(capability));
        }
        return Optional.of(builder.build());
    }

    private void insertOrderedValues(
            Connection connection,
            String table,
            String valueColumn,
            String applianceId,
            List<String> values) throws SQLException {
        String sql = "INSERT INTO " + table + " (appliance_id, position, " + valueColumn
                + ") VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            int position = 0;
            for (String value : values) {
                position++;
                statement.setString(1, applianceId);
                statement.setInt(2, position);
                statement.setString(3, value);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private List<String> loadOrderedValues(
            Connection connection, String table, String valueColumn, String applianceId)
            throws SQLException {
        String sql = "SELECT " + valueColumn + " FROM " + table
                + " WHERE appliance_id = ? ORDER BY position";
        List<String> values = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, applianceId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    values.add(resultSet.getString(1));
                }
            }
        }
        return values;
    }

    private static SensorReading readReading(ResultSet resultSet) throws SQLException {
        SensorReading.Builder builder = new SensorReading.Builder()
                .applianceId(resultSet.getString("appliance_id"))
                .timestamp(Instants.decode(resultSet.getString("timestamp")));
        Double temperature = readNullableDouble(resultSet, "temperature");
        if (temperature != null) {
            builder.temperature(temperature);
        }
        Double powerUsage = readNullableDouble(resultSet, "power_usage");
        if (powerUsage != null) {
            builder.powerUsage(powerUsage);
        }
        String operatingState = resultSet.getString("operating_state");
        if (operatingState != null) {
            builder.operatingState(OperatingState.valueOf(operatingState));
        }
        return builder.build();
    }

    static Double readNullableDouble(ResultSet resultSet, String column) throws SQLException {
        double value = resultSet.getDouble(column);
        return resultSet.wasNull() ? null : value;
    }

    static void setNullableDouble(PreparedStatement statement, int index, Double value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.REAL);
        } else {
            statement.setDouble(index, value);
        }
    }

    static void setNullableInteger(PreparedStatement statement, int index, Integer value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.INTEGER);
        } else {
            statement.setInt(index, value);
        }
    }

    static void setNullableString(PreparedStatement statement, int index, String value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }
}
