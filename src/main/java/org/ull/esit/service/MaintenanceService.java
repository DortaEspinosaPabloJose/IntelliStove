package org.ull.esit.service;

import org.ull.esit.repository.ApplianceRepository;
import org.ull.esit.repository.TaskRepository;
import org.ull.esit.repository.TelemetryRepository;
import org.ull.esit.repository.TransactionManager;
import org.ull.esit.repository.UsageSessionRepository;

/**
 * Handles user-triggered data flushes.
 *
 * <p>A default flush removes telemetry history, latest readings, completed tracking
 * sessions and finished tasks while preserving appliance registrations, active tracking
 * sessions and scheduled or running tasks. A full reset additionally removes appliance
 * registrations, but is rejected with {@link FlushConflictException} while any active
 * tracking session or unfinished task exists.</p>
 */
public final class MaintenanceService {

    private final ApplianceRepository applianceRepository;
    private final TelemetryRepository telemetryRepository;
    private final UsageSessionRepository sessionRepository;
    private final TaskRepository taskRepository;
    private final TransactionManager transactions;

    /**
     * Creates a maintenance service backed by the supplied repositories and transaction
     * coordinator.
     *
     * @param applianceRepository repository containing appliances and latest readings; must
     *                            not be {@code null}
     * @param telemetryRepository telemetry history repository; must not be {@code null}
     * @param sessionRepository   usage session repository; must not be {@code null}
     * @param taskRepository      task repository; must not be {@code null}
     * @param transactions        transaction coordinator shared with the repositories; must
     *                            not be {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public MaintenanceService(
            ApplianceRepository applianceRepository,
            TelemetryRepository telemetryRepository,
            UsageSessionRepository sessionRepository,
            TaskRepository taskRepository,
            TransactionManager transactions) {
        if (applianceRepository == null) {
            throw new IllegalArgumentException("applianceRepository is required");
        }
        if (telemetryRepository == null) {
            throw new IllegalArgumentException("telemetryRepository is required");
        }
        if (sessionRepository == null) {
            throw new IllegalArgumentException("sessionRepository is required");
        }
        if (taskRepository == null) {
            throw new IllegalArgumentException("taskRepository is required");
        }
        if (transactions == null) {
            throw new IllegalArgumentException("transactions is required");
        }
        this.applianceRepository = applianceRepository;
        this.telemetryRepository = telemetryRepository;
        this.sessionRepository = sessionRepository;
        this.taskRepository = taskRepository;
        this.transactions = transactions;
    }

    /**
     * Flushes stored data in one transaction.
     *
     * @param fullReset {@code true} to also remove appliance registrations; {@code false}
     *                  to preserve appliance registrations and active state
     * @return counts of the records removed
     * @throws FlushConflictException if {@code fullReset} is requested while an active
     *                                tracking session or unfinished task exists
     */
    public synchronized FlushResult flush(boolean fullReset) {
        return transactions.call(() -> {
            if (fullReset) {
                if (sessionRepository.hasActiveSessions() || taskRepository.hasActiveTasks()) {
                    throw new FlushConflictException(
                            "Cannot perform a full reset while active tracking sessions or unfinished tasks exist");
                }
                int tasksRemoved = taskRepository.deleteAll();
                int sessionsRemoved = sessionRepository.deleteAll();
                int telemetryRemoved = telemetryRepository.deleteAll();
                int latestRemoved = applianceRepository.deleteAllLatestReadings();
                int appliancesRemoved = applianceRepository.deleteAllAppliances();
                return new FlushResult(true, appliancesRemoved, latestRemoved,
                        telemetryRemoved, sessionsRemoved, tasksRemoved);
            }
            int telemetryRemoved = telemetryRepository.deleteAll();
            int latestRemoved = applianceRepository.deleteAllLatestReadings();
            int sessionsRemoved = sessionRepository.deleteCompleted();
            int tasksRemoved = taskRepository.deleteFinished();
            return new FlushResult(false, 0, latestRemoved,
                    telemetryRemoved, sessionsRemoved, tasksRemoved);
        });
    }
}
