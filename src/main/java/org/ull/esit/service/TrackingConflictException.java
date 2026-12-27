package org.ull.esit.service;

/**
 * Raised when a tracking operation conflicts with the appliance's current tracking state.
 */
public final class TrackingConflictException extends RuntimeException {

    /**
     * Creates the exception with a human-readable conflict description.
     *
     * @param message description of the conflict
     */
    public TrackingConflictException(String message) {
        super(message);
    }
}
