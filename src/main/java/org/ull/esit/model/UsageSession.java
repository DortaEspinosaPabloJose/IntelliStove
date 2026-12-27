package org.ull.esit.model;

import java.time.Instant;

/**
 * Immutable record of one usage-tracking session for an appliance.
 *
 * <p>A session is active while {@code endedAt} is {@code null}. Completed sessions keep
 * their final end instant so historical summaries remain stable.</p>
 *
 * @param id          unique session identifier
 * @param applianceId identifier of the tracked appliance
 * @param startedAt   instant at which tracking started
 * @param endedAt     instant at which tracking stopped, or {@code null} while active
 */
public record UsageSession(
        String id,
        String applianceId,
        Instant startedAt,
        Instant endedAt) {

    /**
     * Validates required fields and ensures an end instant is not before the start.
     */
    public UsageSession {
        Validation.requireText(id, "id");
        Validation.requireText(applianceId, "applianceId");
        if (startedAt == null) {
            throw new IllegalArgumentException("startedAt is required");
        }
        if (endedAt != null && endedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("endedAt must not be before startedAt");
        }
    }

    /**
     * Returns whether this session is still collecting readings.
     *
     * @return {@code true} when the session has not been stopped
     */
    public boolean active() {
        return endedAt == null;
    }

    /**
     * Returns a stopped copy of this session.
     *
     * @param at the stop instant
     * @return a new completed session
     * @throws IllegalArgumentException if {@code at} is missing or before {@code startedAt}
     */
    public UsageSession stop(Instant at) {
        if (at == null) {
            throw new IllegalArgumentException("endedAt is required");
        }
        return new UsageSession(id, applianceId, startedAt, at);
    }
}
