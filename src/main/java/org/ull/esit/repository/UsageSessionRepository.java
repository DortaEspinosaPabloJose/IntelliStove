package org.ull.esit.repository;

import org.ull.esit.model.UsageSession;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for usage-tracking sessions and their accumulated statistics.
 */
public interface UsageSessionRepository {

    /**
     * Inserts or updates a usage session snapshot.
     *
     * @param session the session snapshot to store; must not be {@code null}
     * @throws IllegalArgumentException if {@code session} is {@code null}
     */
    void save(UsageSession session);

    /**
     * Returns all sessions recorded for one appliance.
     *
     * @param applianceId the appliance identifier
     * @return an immutable list of session snapshots
     */
    List<UsageSession> findByAppliance(String applianceId);

    /**
     * Finds the active tracking session for an appliance, if one exists.
     *
     * @param applianceId the appliance identifier
     * @return the active session, or an empty optional when tracking is stopped
     */
    Optional<UsageSession> findActiveByAppliance(String applianceId);

    /**
     * Deletes one session by identifier.
     *
     * @param sessionId the session identifier
     * @return {@code true} if a session was deleted
     */
    boolean deleteById(String sessionId);

    /**
     * Deletes all completed sessions, preserving active sessions.
     *
     * @return number of sessions deleted
     */
    int deleteCompleted();

    /**
     * Deletes every session.
     *
     * @return number of sessions deleted
     */
    int deleteAll();

    /**
     * Returns whether any tracking session is currently active.
     *
     * @return {@code true} when at least one active session exists
     */
    boolean hasActiveSessions();
}
