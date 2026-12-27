package org.ull.esit.service;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceSnapshot;
import org.ull.esit.model.SensorReading;
import org.ull.esit.observer.ApplianceEvent;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.observer.InMemoryTelemetryStore;
import org.ull.esit.repository.InMemoryApplianceRepository;

import java.util.List;
import java.util.Optional;

/**
 * Application service coordinating appliance registration, telemetry ingestion and
 * observer notifications.
 *
 * <p>The service combines the appliance repository, telemetry history store and event
 * publisher so that telemetry updates store the latest reading, retain history and notify
 * internal observers. Telemetry ingestion is synchronized to serialize updates and
 * preserve notification order.</p>
 */
public final class ApplianceService {

    private final InMemoryApplianceRepository repository;
    private final ApplianceEventPublisher publisher;
    private final InMemoryTelemetryStore telemetryStore;

    /**
     * Creates a service backed by the supplied repository, event publisher and telemetry
     * store.
     *
     * @param repository     the appliance repository; must not be {@code null}
     * @param publisher      the event publisher; must not be {@code null}
     * @param telemetryStore the telemetry history store; must not be {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public ApplianceService(
            InMemoryApplianceRepository repository,
            ApplianceEventPublisher publisher,
            InMemoryTelemetryStore telemetryStore) {
        if (repository == null) {
            throw new IllegalArgumentException("repository is required");
        }
        if (publisher == null) {
            throw new IllegalArgumentException("publisher is required");
        }
        if (telemetryStore == null) {
            throw new IllegalArgumentException("telemetryStore is required");
        }
        this.repository = repository;
        this.publisher = publisher;
        this.telemetryStore = telemetryStore;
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
     * <p>The reading's appliance identifier must match the requested appliance. The
     * reading becomes the repository's latest reading for the appliance and is then
     * published to registered observers.</p>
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
        Appliance appliance = repository.findById(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
        repository.saveLatestReading(applianceId, reading);
        publisher.notifyObservers(new ApplianceEvent(appliance, reading));
    }

    /**
     * Lists all registered appliances with their latest readings, ordered by identifier.
     *
     * @return an immutable list of appliance snapshots
     */
    public List<ApplianceSnapshot> listAppliances() {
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
    public Optional<ApplianceSnapshot> getAppliance(String applianceId) {
        return repository.findById(applianceId).map(this::toSnapshot);
    }

    /**
     * Returns the telemetry history stored for a registered appliance.
     *
     * @param applianceId the appliance identifier
     * @return the readings in notification order, or an empty list when none have been
     *         ingested
     * @throws ApplianceNotFoundException if the appliance is not registered
     */
    public List<SensorReading> listTelemetry(String applianceId) {
        repository.findById(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
        return telemetryStore.readingsFor(applianceId);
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
