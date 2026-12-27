package org.ull.esit.service;

/**
 * Raised when an operation references an appliance identifier that is not registered.
 */
public final class ApplianceNotFoundException extends RuntimeException {

    /**
     * Creates the exception for the missing appliance identifier.
     *
     * @param applianceId the identifier that was not found
     */
    public ApplianceNotFoundException(String applianceId) {
        super("Appliance not found: " + applianceId);
    }
}
