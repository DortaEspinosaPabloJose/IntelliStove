package org.ull.esit.service;

/**
 * Raised when an appliance is registered with an identifier that is already in use.
 */
public final class ApplianceAlreadyExistsException extends RuntimeException {

    /**
     * Creates the exception for the conflicting appliance identifier.
     *
     * @param applianceId the identifier that already exists
     */
    public ApplianceAlreadyExistsException(String applianceId) {
        super("Appliance already exists: " + applianceId);
    }
}
