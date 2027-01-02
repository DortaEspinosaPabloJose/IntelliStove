package org.ull.esit.service;

import org.ull.esit.repository.ApplianceRepository;
import org.ull.esit.repository.TaskRepository;
import org.ull.esit.repository.TelemetryRepository;
import org.ull.esit.repository.TransactionManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Removes telemetry history and terminal tasks older than the configured retention window.
 *
 * <p>Retention is measured from the server's own timestamps: telemetry uses the server
 * ingestion instant and finished tasks use their completion instant. The window is 24
 * hours; records whose timestamp is strictly older than the cutoff are removed. Active
 * tasks and trackable appliance registration data are never affected.</p>
 */
public final class RetentionService {

    /** Retention window applied to telemetry history, latest readings and finished tasks. */
    public static final Duration RETENTION_WINDOW = Duration.ofHours(24);

    private final TelemetryRepository telemetryRepository;
    private final ApplianceRepository applianceRepository;
    private final TaskRepository taskRepository;
    private final TransactionManager transactions;
    private final Clock clock;

    /**
     * Creates a retention service backed by the supplied repositories, transaction
     * coordinator and clock.
     *
     * @param telemetryRepository telemetry history repository; must not be {@code null}
     * @param applianceRepository repository containing latest readings; must not be
     *                            {@code null}
     * @param taskRepository      task repository; must not be {@code null}
     * @param transactions        transaction coordinator shared with the repositories; must
     *                            not be {@code null}
     * @param clock               clock used to compute the retention cutoff; must not be
     *                            {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public RetentionService(
            TelemetryRepository telemetryRepository,
            ApplianceRepository applianceRepository,
            TaskRepository taskRepository,
            TransactionManager transactions,
            Clock clock) {
        if (telemetryRepository == null) {
            throw new IllegalArgumentException("telemetryRepository is required");
        }
        if (applianceRepository == null) {
            throw new IllegalArgumentException("applianceRepository is required");
        }
        if (taskRepository == null) {
            throw new IllegalArgumentException("taskRepository is required");
        }
        if (transactions == null) {
            throw new IllegalArgumentException("transactions is required");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock is required");
        }
        this.telemetryRepository = telemetryRepository;
        this.applianceRepository = applianceRepository;
        this.taskRepository = taskRepository;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * Deletes expired telemetry readings, expired latest readings and expired terminal
     * tasks in one transaction.
     *
     * @return counts of the records removed
     */
    public synchronized PurgeResult purgeExpired() {
        Instant cutoff = clock.instant().minus(RETENTION_WINDOW);
        return transactions.call(() -> new PurgeResult(
                telemetryRepository.deleteOlderThan(cutoff),
                applianceRepository.deleteLatestReadingsBefore(cutoff),
                taskRepository.deleteFinishedBefore(cutoff)));
    }
}
