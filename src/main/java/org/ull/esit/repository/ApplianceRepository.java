package org.ull.esit.repository;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.SensorReading;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for registered appliances and their latest telemetry readings.
 */
public interface ApplianceRepository {

    /**
     * Stores an appliance if no appliance with the same identifier exists.
     *
     * @param appliance the appliance to store; must not be {@code null}
     * @return {@code true} if the appliance was inserted, {@code false} if the identifier
     *         already existed
     * @throws IllegalArgumentException if {@code appliance} is {@code null}
     */
    boolean add(Appliance appliance);

    /**
     * Finds an appliance by its identifier.
     *
     * @param applianceId the appliance identifier
     * @return the matching appliance, or an empty optional when not registered
     */
    Optional<Appliance> findById(String applianceId);

    /**
     * Returns all registered appliances sorted by identifier.
     *
     * @return an immutable list of appliances ordered by {@link Appliance#id()}
     */
    List<Appliance> findAll();

    /**
     * Stores the latest telemetry reading for an appliance together with its server
     * ingestion instant.
     *
     * @param applianceId the appliance identifier
     * @param reading     the latest reading
     * @param ingestedAt  server ingestion instant used for retention
     */
    void saveLatestReading(String applianceId, SensorReading reading, Instant ingestedAt);

    /**
     * Finds the latest reading stored for an appliance.
     *
     * @param applianceId the appliance identifier
     * @return the latest reading, or an empty optional when none has been stored
     */
    Optional<SensorReading> findLatestReading(String applianceId);

    /**
     * Deletes latest readings ingested before the supplied instant.
     *
     * @param cutoff exclusive upper bound for ingestion instants
     * @return number of latest readings deleted
     */
    int deleteLatestReadingsBefore(Instant cutoff);

    /**
     * Deletes all stored latest readings.
     *
     * @return number of latest readings deleted
     */
    int deleteAllLatestReadings();

    /**
     * Deletes all registered appliances and their dependent records.
     *
     * @return number of appliances deleted
     */
    int deleteAllAppliances();
}
