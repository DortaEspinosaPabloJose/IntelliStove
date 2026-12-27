package org.ull.esit.appliances;

import org.ull.esit.model.OperatingState;

import java.time.Instant;

/**
 * Immutable telemetry sample produced by a simulated appliance.
 *
 * @param applianceId    identifier of the simulated appliance
 * @param timestamp      instant at which the reading was generated
 * @param temperature    simulated temperature value
 * @param powerUsage     simulated power usage value
 * @param operatingState simulated operating state
 */
public record SimulatedReading(
        String applianceId,
        Instant timestamp,
        Double temperature,
        Double powerUsage,
        OperatingState operatingState) {
}
