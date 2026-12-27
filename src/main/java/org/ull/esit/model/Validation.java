package org.ull.esit.model;

/**
 * Shared validation helpers for domain model builders.
 */
final class Validation {

    private Validation() {
    }

    /**
     * Requires a non-null, non-blank string value.
     *
     * @param value the value to validate
     * @param field the field name reported in error messages
     * @return the original value when valid
     * @throws IllegalArgumentException if the value is {@code null} or blank
     */
    static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    /**
     * Allows {@code null} but rejects blank strings when a value is provided.
     *
     * @param value the optional value to validate
     * @param field the field name reported in error messages
     * @return the original value, which may be {@code null}
     * @throws IllegalArgumentException if the value is non-null and blank
     */
    static String requireOptionalText(String value, String field) {
        if (value != null && value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank when provided");
        }
        return value;
    }

    /**
     * Requires a finite floating-point value, rejecting NaN and infinities.
     *
     * @param value the value to validate
     * @param field the field name reported in error messages
     * @return the original value when finite
     * @throws IllegalArgumentException if the value is NaN or infinite
     */
    static double requireFinite(double value, String field) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(field + " must be a finite number");
        }
        return value;
    }
}
