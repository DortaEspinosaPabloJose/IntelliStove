package org.ull.esit.repository;

/**
 * Unchecked wrapper for lower-level database failures.
 *
 * <p>JDBC methods throw checked {@link java.sql.SQLException}; repository interfaces use
 * unchecked application exceptions so service and HTTP layers do not depend on JDBC.</p>
 */
public final class PersistenceException extends RuntimeException {

    /**
     * Creates a persistence exception with a message and causal exception.
     *
     * @param message description of the failed operation
     * @param cause   underlying database failure
     */
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
