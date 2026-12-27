package org.ull.esit.service;

import org.ull.esit.model.ApplianceCapability;

/**
 * Raised when an appliance is asked to perform an operation it does not advertise.
 */
public final class UnsupportedCapabilityException extends RuntimeException {

    /**
     * Creates the exception for the unsupported appliance capability.
     *
     * @param applianceId the target appliance identifier
     * @param capability  the capability that was required but not advertised
     */
    public UnsupportedCapabilityException(String applianceId, ApplianceCapability capability) {
        super("Appliance " + applianceId + " does not support capability " + capability);
    }
}
