package org.ull.esit.service;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.UsageSession;
import org.ull.esit.model.UsageSessionSummary;
import org.ull.esit.model.UsageTrackingState;
import org.ull.esit.observer.ApplianceEvent;
import org.ull.esit.observer.ApplianceObserver;
import org.ull.esit.repository.ApplianceRepository;
import org.ull.esit.repository.TransactionManager;
import org.ull.esit.repository.UsageSessionRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Application service managing usage-tracking sessions and their accumulated statistics.
 *
 * <p>A single appliance may have at most one active session at a time and at most three
 * sessions in total including the active one. Starting a new session evicts the oldest
 * completed session when the limit would be exceeded; active sessions are never evicted.
 * Statistics are accumulated as telemetry events arrive and persisted with the session so
 * they remain available after telemetry retention cleanup or a data flush. Mutating
 * operations are synchronized and transactional.</p>
 */
public final class UsageTrackingService implements ApplianceObserver {

    private static final int MAX_SESSIONS_PER_APPLIANCE = 3;

    private final ApplianceRepository applianceRepository;
    private final UsageSessionRepository sessionRepository;
    private final TransactionManager transactions;
    private final Clock clock;

    /**
     * Creates a tracking service backed by the supplied dependencies and clock.
     *
     * @param applianceRepository repository used to validate appliances and capabilities;
     *                            must not be {@code null}
     * @param sessionRepository   tracking session store; must not be {@code null}
     * @param transactions        transaction coordinator shared with the repositories; must
     *                            not be {@code null}
     * @param clock               clock used for session start, stop and elapsed time; must
     *                            not be {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public UsageTrackingService(
            ApplianceRepository applianceRepository,
            UsageSessionRepository sessionRepository,
            TransactionManager transactions,
            Clock clock) {
        if (applianceRepository == null) {
            throw new IllegalArgumentException("applianceRepository is required");
        }
        if (sessionRepository == null) {
            throw new IllegalArgumentException("sessionRepository is required");
        }
        if (transactions == null) {
            throw new IllegalArgumentException("transactions is required");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock is required");
        }
        this.applianceRepository = applianceRepository;
        this.sessionRepository = sessionRepository;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * Starts a usage-tracking session for an appliance.
     *
     * <p>If the appliance already has three sessions stored, the oldest completed session
     * is deleted before the new active session is saved.</p>
     *
     * @param applianceId the appliance identifier
     * @return the summary of the newly started active session
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws UnsupportedCapabilityException if the appliance lacks {@code USAGE_TRACKING}
     * @throws TrackingConflictException      if a tracking session is already active
     */
    public synchronized UsageSessionSummary startTracking(String applianceId) {
        return transactions.call(() -> {
            requireTrackingCapableAppliance(applianceId);
            if (sessionRepository.findActiveByAppliance(applianceId).isPresent()) {
                throw new TrackingConflictException(
                        "Tracking is already active for appliance: " + applianceId);
            }
            evictOldestCompletedSessionsIfNeeded(applianceId);
            Instant now = clock.instant();
            UsageSession session = new UsageSession(
                    UUID.randomUUID().toString(), applianceId, now, null);
            sessionRepository.save(session);
            return summarize(session, now);
        });
    }

    /**
     * Stops the active usage-tracking session for an appliance.
     *
     * @param applianceId the appliance identifier
     * @return the final summary of the stopped session
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws UnsupportedCapabilityException if the appliance lacks {@code USAGE_TRACKING}
     * @throws TrackingConflictException      if no session is active
     */
    public synchronized UsageSessionSummary stopTracking(String applianceId) {
        return transactions.call(() -> {
            requireTrackingCapableAppliance(applianceId);
            UsageSession active = sessionRepository.findActiveByAppliance(applianceId)
                    .orElseThrow(() -> new TrackingConflictException(
                            "No active tracking session for appliance: " + applianceId));
            UsageSession stopped = active.stop(clock.instant());
            sessionRepository.save(stopped);
            return summarize(stopped, stopped.endedAt());
        });
    }

    /**
     * Incorporates a telemetry event into the appliance's active tracking session, if one
     * exists and the reading timestamp is not before the session start.
     *
     * @param event the published appliance event
     */
    @Override
    public synchronized void onApplianceUpdated(ApplianceEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("event is required");
        }
        SensorReading reading = event.reading();
        transactions.run(() -> sessionRepository
                .findActiveByAppliance(reading.applianceId())
                .filter(session -> !reading.timestamp().isBefore(session.startedAt()))
                .ifPresent(session -> sessionRepository.save(session.recordReading(reading))));
    }

    /**
     * Returns the active session and completed session history for an appliance.
     *
     * @param applianceId the appliance identifier
     * @return the tracking state, with completed sessions ordered newest first
     * @throws ApplianceNotFoundException if the appliance is not registered
     */
    public synchronized UsageTrackingState getTracking(String applianceId) {
        requireAppliance(applianceId);
        Instant now = clock.instant();
        List<UsageSession> sessions = sessionRepository.findByAppliance(applianceId).stream()
                .sorted(Comparator.comparing(UsageSession::startedAt)
                        .reversed()
                        .thenComparing(UsageSession::id))
                .toList();
        UsageSessionSummary active = null;
        List<UsageSessionSummary> completed = new ArrayList<>();
        for (UsageSession session : sessions) {
            UsageSessionSummary summary = summarize(session, now);
            if (session.active()) {
                active = summary;
            } else {
                completed.add(summary);
            }
        }
        return new UsageTrackingState(active, completed);
    }

    private void evictOldestCompletedSessionsIfNeeded(String applianceId) {
        List<UsageSession> sessions = new ArrayList<>(
                sessionRepository.findByAppliance(applianceId));
        while (sessions.size() >= MAX_SESSIONS_PER_APPLIANCE) {
            UsageSession oldestCompleted = sessions.stream()
                    .filter(session -> !session.active())
                    .min(Comparator.comparing(UsageSession::startedAt)
                            .thenComparing(UsageSession::id))
                    .orElse(null);
            if (oldestCompleted == null) {
                return;
            }
            sessionRepository.deleteById(oldestCompleted.id());
            sessions.remove(oldestCompleted);
        }
    }

    private Appliance requireAppliance(String applianceId) {
        return applianceRepository.findById(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
    }

    private void requireTrackingCapableAppliance(String applianceId) {
        Appliance appliance = requireAppliance(applianceId);
        if (!appliance.hasCapability(ApplianceCapability.USAGE_TRACKING)) {
            throw new UnsupportedCapabilityException(
                    applianceId, ApplianceCapability.USAGE_TRACKING);
        }
    }

    private static UsageSessionSummary summarize(UsageSession session, Instant referenceInstant) {
        Instant endInstant = session.endedAt() == null ? referenceInstant : session.endedAt();
        long durationSeconds = Math.max(
                0, Duration.between(session.startedAt(), endInstant).toSeconds());
        Double average = session.temperatureCount() == 0
                ? null
                : session.temperatureSum() / session.temperatureCount();
        return new UsageSessionSummary(
                session.id(),
                session.applianceId(),
                session.startedAt(),
                session.endedAt(),
                session.active(),
                durationSeconds,
                session.readingCount(),
                session.currentTemperature(),
                session.minimumTemperature(),
                session.maximumTemperature(),
                average);
    }
}
