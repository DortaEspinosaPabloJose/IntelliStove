package org.ull.esit.service;

/**
 * Raised when a full data reset cannot proceed because active state would be destroyed.
 */
public final class FlushConflictException extends RuntimeException {

    /**
     * Creates the exception with a human-readable conflict description.
     *
     * @param message description of the conflict
     */
    public FlushConflictException(String message) {
        super(message);
    }
}
