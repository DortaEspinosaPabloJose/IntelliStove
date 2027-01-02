package org.ull.esit.service;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceSnapshot;
import org.ull.esit.model.SensorReading;
import org.ull.esit.observer.ApplianceEvent;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.repository.ApplianceRepository;
import org.ull.esit.repository.TelemetryRepository;
import org.ull.esit.repository.TransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Application service coordinating appliance registration, telemetry ingestion and
 * observer notifications.
 *
 * <p>The service combines the appliance and telemetry repositories with the event
 * publisher so that telemetry updates store the latest reading, append to persistent
 * history and notify internal observers. Each ingestion is timestamped with the server
 * clock and executed in a single transaction; observers are notified after that
 * transaction commits so observer work cannot hold the database lock while acquiring
 * other service locks. Relevant operations also trigger expired-data cleanup so
 * retention is applied without waiting for the periodic background purge.</p>
 */
public final class ApplianceService {

    private final ApplianceRepository repository;
    private final TelemetryRepository telemetryRepository;
    private final ApplianceEventPublisher publisher;
    private final TransactionManager transactions;
    private final RetentionService retentionService;
    private final Clock clock;

    /**
     * Creates a service backed by the supplied persistence dependencies, event publisher,
     * retention service and clock.
     *
     * @param repository          appliance repository; must not be {@code null}
     * @param telemetryRepository telemetry history repository; must not be {@code null}
     * @param publisher           event publisher; must not be {@code null}
     * @param transactions        transaction coordinator shared with the repositories; must
     *                            not be {@code null}
     * @param retentionService    service applied to purge expired telemetry and tasks; must
     *                            not be {@code null}
     * @param clock               clock used to timestamp server ingestion; must not be
     *                            {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public ApplianceService(
            ApplianceRepository repository,
            TelemetryRepository telemetryRepository,
            ApplianceEventPublisher publisher,
            TransactionManager transactions,
            RetentionService retentionService,
            Clock clock) {
        if (repository == null) {
            throw new IllegalArgumentException("repository is required");
        }
        if (telemetryRepository == null) {
            throw new IllegalArgumentException("telemetryRepository is required");
        }
        if (publisher == null) {
            throw new IllegalArgumentException("publisher is required");
        }
        if (transactions == null) {
            throw new IllegalArgumentException("transactions is required");
        }
        if (retentionService == null) {
            throw new IllegalArgumentException("retentionService is required");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock is required");
        }
        this.repository = repository;
        this.telemetryRepository = telemetryRepository;
        this.publisher = publisher;
        this.transactions = transactions;
        this.retentionService = retentionService;
        this.clock = clock;
    }

    /**
     * Registers a new appliance.
     *
     * @param appliance the appliance to register; must not be {@code null}
     * @return the registered appliance
     * @throws IllegalArgumentException        if {@code appliance} is {@code null}
     * @throws ApplianceAlreadyExistsException if the appliance identifier is already
     *                                         registered
     */
    public Appliance registerAppliance(Appliance appliance) {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        if (!repository.add(appliance)) {
            throw new ApplianceAlreadyExistsException(appliance.id());
        }
        return appliance;
    }

    /**
     * Ingests a telemetry reading for a registered appliance.
     *
     * <p>Expired data is purged first. The reading's appliance identifier must match the
     * requested appliance. The reading becomes the repository's latest reading and is
     * appended to persistent telemetry history with the server ingestion instant inside a
     * transaction. Registered observers are notified after the transaction commits.</p>
     *
     * @param applianceId the identifier of the target appliance
     * @param reading     the telemetry reading to ingest; must not be {@code null}
     * @throws IllegalArgumentException   if the reading is {@code null} or belongs to a
     *                                    different appliance
     * @throws ApplianceNotFoundException if the appliance is not registered
     */
    public synchronized void ingestReading(String applianceId, SensorReading reading) {
        if (reading == null) {
            throw new IllegalArgumentException("reading is required");
        }
        if (!reading.applianceId().equals(applianceId)) {
            throw new IllegalArgumentException("reading applianceId must match the requested appliance");
        }
        retentionService.purgeExpired();
        Appliance appliance = repository.findById(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
        Instant ingestedAt = clock.instant();
        transactions.run(() -> {
            repository.saveLatestReading(applianceId, reading, ingestedAt);
            telemetryRepository.append(applianceId, reading, ingestedAt);
        });
        publisher.notifyObservers(new ApplianceEvent(appliance, reading));
    }

    /**
     * Lists all registered appliances with their latest readings, ordered by identifier.
     *
     * @return an immutable list of appliance snapshots
     */
    public synchronized List<ApplianceSnapshot> listAppliances() {
        retentionService.purgeExpired();
        return repository.findAll().stream()
                .map(this::toSnapshot)
                .toList();
    }

    /**
     * Finds one registered appliance with its latest reading.
     *
     * @param applianceId the appliance identifier
     * @return a snapshot of the appliance, or an empty optional when it is not registered
     */
    public synchronized Optional<ApplianceSnapshot> getAppliance(String applianceId) {
        retentionService.purgeExpired();
        return repository.findById(applianceId).map(this::toSnapshot);
    }

    /**
     * Returns the telemetry history stored for a registered appliance.
     *
     * @param applianceId the appliance identifier
     * @return the readings in ingestion order, or an empty list when none have been
     *         ingested
     * @throws ApplianceNotFoundException if the appliance is not registered
     */
    public synchronized List<SensorReading> listTelemetry(String applianceId) {
        retentionService.purgeExpired();
        repository.findById(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
        return telemetryRepository.findByAppliance(applianceId);
    }

    /**
     * Builds a snapshot for an appliance using its current latest reading, if any.
     */
    private ApplianceSnapshot toSnapshot(Appliance appliance) {
        return repository.findLatestReading(appliance.id())
                .map(reading -> new ApplianceSnapshot(appliance, reading))
                .orElseGet(() -> new ApplianceSnapshot(appliance, null));
    }
}
