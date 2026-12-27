package org.ull.esit.repository;

import org.ull.esit.model.UsageSession;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe, in-memory store for usage-tracking sessions.
 *
 * <p>Sessions are held only for the lifetime of the server instance and are not
 * persisted.</p>
 */
public final class InMemoryUsageSessionRepository {

    private final Map<String, UsageSession> sessions = new ConcurrentHashMap<>();

    /**
     * Stores a session snapshot, replacing any previous snapshot with the same identifier.
     *
     * @param session the session to store; must not be {@code null}
     * @throws IllegalArgumentException if {@code session} is {@code null}
     */
    public void save(UsageSession session) {
        if (session == null) {
            throw new IllegalArgumentException("session is required");
        }
        sessions.put(session.id(), session);
    }

    /**
     * Returns all sessions recorded for one appliance.
     *
     * @param applianceId the appliance identifier
     * @return an immutable list of session snapshots
     */
    public List<UsageSession> findByAppliance(String applianceId) {
        return sessions.values().stream()
                .filter(session -> session.applianceId().equals(applianceId))
                .toList();
    }

    /**
     * Finds the active tracking session for an appliance, if one exists.
     *
     * @param applianceId the appliance identifier
     * @return the active session, or an empty optional when tracking is stopped
     */
    public Optional<UsageSession> findActiveByAppliance(String applianceId) {
        return findByAppliance(applianceId).stream()
                .filter(UsageSession::active)
                .findFirst();
    }
}
