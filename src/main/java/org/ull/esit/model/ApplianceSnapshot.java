package org.ull.esit.model;

/**
 * Read model combining an appliance registration with its most recent telemetry reading.
 *
 * @param appliance     the registered appliance; must not be {@code null}
 * @param latestReading the most recently ingested reading, or {@code null} if the
 *                      appliance has not reported telemetry yet
 */
public record ApplianceSnapshot(Appliance appliance, SensorReading latestReading) {

    /**
     * Validates the snapshot components.
     *
     * @throws IllegalArgumentException if {@code appliance} is {@code null}
     */
    public ApplianceSnapshot {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
    }
}
