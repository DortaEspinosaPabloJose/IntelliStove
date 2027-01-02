package org.ull.esit.repository;

import org.ull.esit.model.SensorReading;

import java.time.Instant;
import java.util.List;

/**
 * Persistence contract for telemetry history used by queries and usage tracking.
 */
public interface TelemetryRepository {

    /**
     * Appends a telemetry reading to an appliance's history.
     *
     * @param applianceId the appliance identifier
     * @param reading     the reading to store
     * @param ingestedAt  server ingestion instant used for retention
     */
    void append(String applianceId, SensorReading reading, Instant ingestedAt);

    /**
     * Returns the readings stored for an appliance in ingestion order.
     *
     * @param applianceId the appliance identifier
     * @return an immutable list of readings, oldest first
     */
    List<SensorReading> findByAppliance(String applianceId);

    /**
     * Deletes telemetry readings ingested before the supplied instant.
     *
     * @param cutoff exclusive upper bound for ingestion instants
     * @return number of readings deleted
     */
    int deleteOlderThan(Instant cutoff);

    /**
     * Deletes all stored telemetry readings.
     *
     * @return number of readings deleted
     */
    int deleteAll();
}
