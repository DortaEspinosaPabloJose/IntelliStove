package org.ull.esit.observer;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.SensorReading;

/**
 * Immutable notification payload published when an appliance reports telemetry.
 *
 * @param appliance the appliance associated with the reading; must not be {@code null}
 * @param reading   the ingested telemetry reading; must not be {@code null}
 */
public record ApplianceEvent(Appliance appliance, SensorReading reading) {

    /**
     * Validates the event components.
     *
     * @throws IllegalArgumentException if {@code appliance} or {@code reading} is
     *                                  {@code null}
     */
    public ApplianceEvent {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        if (reading == null) {
            throw new IllegalArgumentException("reading is required");
        }
    }
}
