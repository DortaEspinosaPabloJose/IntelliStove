package org.ull.esit.model;

import java.util.Arrays;
import java.util.Locale;

/**
 * Optional capabilities an appliance controller can advertise and execute.
 *
 * <p>The server uses capabilities to hide unsupported operations and to reject requests
 * for actions an appliance cannot perform. Capability names are serialized in JSON using
 * their enum constant names.</p>
 */
public enum ApplianceCapability {

    /** Allows the dashboard to start and stop usage-tracking sessions for the appliance. */
    USAGE_TRACKING,

    /** Runs the appliance at a selected power level for a duration. */
    START_AT_LEVEL,

    /** Heats the appliance to a target temperature and holds it for a duration. */
    BAKE_AT_TEMPERATURE,

    /** Runs a named appliance program for a duration. */
    START_PROGRAM,

    /** Runs an intensive cooling cycle for a duration. */
    SUPER_COOL,

    /** Holds the appliance at a warm target temperature for a duration. */
    KEEP_WARM,

    /** Heats the appliance to a target temperature. */
    PREHEAT,

    /** Starts the appliance after an initial delay and runs it for a duration. */
    DELAYED_START,

    /** Turns the appliance off after a duration. */
    AUTO_SHUTOFF,

    /** Runs a defrost cycle for a duration. */
    DEFROST,

    /** Runs the appliance in a reduced-power mode for a duration. */
    ECO_MODE;

    /**
     * Parses a capability name case-insensitively.
     *
     * @param value the capability name
     * @return the matching capability
     * @throws IllegalArgumentException if the value is missing, blank or unknown
     */
    public static ApplianceCapability parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("capability must not be blank");
        }
        try {
            return ApplianceCapability.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "capability must be one of " + Arrays.toString(ApplianceCapability.values()), exception);
        }
    }
}
