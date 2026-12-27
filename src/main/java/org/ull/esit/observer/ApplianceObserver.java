package org.ull.esit.observer;

/**
 * Functional interface implemented by components that react to appliance telemetry
 * events published by {@link ApplianceEventPublisher}.
 */
@FunctionalInterface
public interface ApplianceObserver {

    /**
     * Handles a newly ingested appliance telemetry event.
     *
     * <p>Runtime exceptions thrown by an implementation are caught and logged by the
     * publisher so that other observers can still be notified.</p>
     *
     * @param event the published event
     */
    void onApplianceUpdated(ApplianceEvent event);
}
