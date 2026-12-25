package org.ull.esit.service;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceSnapshot;
import org.ull.esit.model.SensorReading;
import org.ull.esit.observer.ApplianceEvent;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.repository.InMemoryApplianceRepository;

import java.util.List;
import java.util.Optional;

public final class ApplianceService {

    private final InMemoryApplianceRepository repository;
    private final ApplianceEventPublisher publisher;

    public ApplianceService(InMemoryApplianceRepository repository, ApplianceEventPublisher publisher) {
        if (repository == null) {
            throw new IllegalArgumentException("repository is required");
        }
        if (publisher == null) {
            throw new IllegalArgumentException("publisher is required");
        }
        this.repository = repository;
        this.publisher = publisher;
    }

    public Appliance registerAppliance(Appliance appliance) {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        if (!repository.add(appliance)) {
            throw new ApplianceAlreadyExistsException(appliance.id());
        }
        return appliance;
    }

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

    public List<ApplianceSnapshot> listAppliances() {
        return repository.findAll().stream()
                .map(this::toSnapshot)
                .toList();
    }

    public Optional<ApplianceSnapshot> getAppliance(String applianceId) {
        return repository.findById(applianceId).map(this::toSnapshot);
    }

    private ApplianceSnapshot toSnapshot(Appliance appliance) {
        return repository.findLatestReading(appliance.id())
                .map(reading -> new ApplianceSnapshot(appliance, reading))
                .orElseGet(() -> new ApplianceSnapshot(appliance, null));
    }
}
