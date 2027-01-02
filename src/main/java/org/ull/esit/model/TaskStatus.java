package org.ull.esit.model;

import java.util.Arrays;
import java.util.Locale;

/**
 * Lifecycle states of an automatic appliance task.
 */
public enum TaskStatus {

    /** Created by the dashboard and queued for later execution by the appliance controller. */
    SCHEDULED,

    /** Claimed by the appliance controller and currently executing. */
    RUNNING,

    /** Finished successfully. */
    COMPLETED,

    /** Finished unsuccessfully and reported an error. */
    FAILED,

    /** Cancelled by the dashboard before completion. */
    CANCELLED;

    /**
     * Returns whether this status is terminal and no further transitions are allowed.
     *
     * @return {@code true} for {@link #COMPLETED}, {@link #FAILED} and {@link #CANCELLED}
     */
    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED || this == CANCELLED;
    }

    /**
     * Returns whether this status represents an unfinished task.
     *
     * @return {@code true} for {@link #SCHEDULED} and {@link #RUNNING}
     */
    public boolean isActive() {
        return this == SCHEDULED || this == RUNNING;
    }

    /**
     * Parses a task status name case-insensitively.
     *
     * @param value the status name
     * @return the matching status
     * @throws IllegalArgumentException if the value is missing, blank or unknown
     */
    public static TaskStatus parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("status is required");
        }
        try {
            return TaskStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "status must be one of " + Arrays.toString(TaskStatus.values()), exception);
        }
    }
}
