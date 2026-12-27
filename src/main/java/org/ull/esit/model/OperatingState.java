package org.ull.esit.model;

/**
 * Operating state reported by an appliance in a telemetry reading.
 */
public enum OperatingState {
    /** The appliance is actively operating. */
    ON,
    /** The appliance is switched off. */
    OFF,
    /** The appliance is in a low-power standby mode. */
    STANDBY,
    /** The appliance reports a fault condition. */
    ERROR
}
