package org.ull.esit.service;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.UsageSession;
import org.ull.esit.model.UsageSessionSummary;
import org.ull.esit.model.UsageTrackingState;
import org.ull.esit.observer.InMemoryTelemetryStore;
import org.ull.esit.repository.InMemoryApplianceRepository;
import org.ull.esit.repository.InMemoryUsageSessionRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Application service managing usage-tracking sessions and their telemetry summaries.
 *
 * <p>A single appliance may have at most one active session at a time. Tracked values
 * are derived from the in-memory telemetry history using reading timestamps between the
 * session start and end instants. Mutating operations are synchronized to enforce the
 * one-active-session invariant.</p>
 */
public final class UsageTrackingService {

    private final InMemoryApplianceRepository applianceRepository;
    private final InMemoryTelemetryStore telemetryStore;
    private final InMemoryUsageSessionRepository sessionRepository;
    private final Clock clock;

    /**
     * Creates a tracking service backed by the supplied dependencies and clock.
     *
     * @param applianceRepository repository used to validate appliances and capabilities
     * @param telemetryStore      source of telemetry readings; must not be {@code null}
     * @param sessionRepository   tracking session store; must not be {@code null}
     * @param clock               clock used for session start, stop and elapsed time
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public UsageTrackingService(
            InMemoryApplianceRepository applianceRepository,
            InMemoryTelemetryStore telemetryStore,
            InMemoryUsageSessionRepository sessionRepository,
            Clock clock) {
        if (applianceRepository == null) {
            throw new IllegalArgumentException("applianceRepository is required");
        }
        if (telemetryStore == null) {
            throw new IllegalArgumentException("telemetryStore is required");
        }
        if (sessionRepository == null) {
            throw new IllegalArgumentException("sessionRepository is required");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock is required");
        }
        this.applianceRepository = applianceRepository;
        this.telemetryStore = telemetryStore;
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    /**
     * Starts a usage-tracking session for an appliance.
     *
     * @param applianceId the appliance identifier
     * @return the summary of the newly started active session
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws UnsupportedCapabilityException if the appliance lacks {@code USAGE_TRACKING}
     * @throws TrackingConflictException      if a tracking session is already active
     */
    public synchronized UsageSessionSummary startTracking(String applianceId) {
        requireTrackingCapableAppliance(applianceId);
        if (sessionRepository.findActiveByAppliance(applianceId).isPresent()) {
            throw new TrackingConflictException(
                    "Tracking is already active for appliance: " + applianceId);
        }
        Instant now = clock.instant();
        UsageSession session = new UsageSession(
                UUID.randomUUID().toString(), applianceId, now, null);
        sessionRepository.save(session);
        return summarize(session, now);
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
        requireTrackingCapableAppliance(applianceId);
        UsageSession active = sessionRepository.findActiveByAppliance(applianceId)
                .orElseThrow(() -> new TrackingConflictException(
                        "No active tracking session for appliance: " + applianceId));
        UsageSession stopped = active.stop(clock.instant());
        sessionRepository.save(stopped);
        return summarize(stopped, stopped.endedAt());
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
        List<UsageSessionSummary> completed = new java.util.ArrayList<>();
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

    private UsageSessionSummary summarize(UsageSession session, Instant referenceInstant) {
        Instant endInstant = session.endedAt() == null ? referenceInstant : session.endedAt();
        long durationSeconds = Math.max(
                0, Duration.between(session.startedAt(), endInstant).toSeconds());
        List<SensorReading> readings = telemetryStore.readingsFor(session.applianceId()).stream()
                .filter(reading -> !reading.timestamp().isBefore(session.startedAt()))
                .filter(reading -> session.endedAt() == null
                        || !reading.timestamp().isAfter(session.endedAt()))
                .toList();
        List<Double> temperatures = readings.stream()
                .map(SensorReading::temperature)
                .filter(Objects::nonNull)
                .toList();
        Double current = temperatures.isEmpty() ? null : temperatures.getLast();
        Double minimum = temperatures.stream().min(Double::compareTo).orElse(null);
        Double maximum = temperatures.stream().max(Double::compareTo).orElse(null);
        Double average = temperatures.isEmpty()
                ? null
                : temperatures.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        return new UsageSessionSummary(
                session.id(),
                session.applianceId(),
                session.startedAt(),
                session.endedAt(),
                session.active(),
                durationSeconds,
                readings.size(),
                current,
                minimum,
                maximum,
                average);
    }
}
