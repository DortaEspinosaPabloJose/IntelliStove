package org.ull.esit.observer;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Subject in the internal Observer pattern that broadcasts appliance telemetry events.
 *
 * <p>Observers are stored in a thread-safe copy-on-write set, allowing registration,
 * removal and notification to occur concurrently. A failing observer is logged and does
 * not prevent the remaining observers from receiving the event.</p>
 */
public final class ApplianceEventPublisher {

    private static final Logger LOGGER = System.getLogger(ApplianceEventPublisher.class.getName());

    private final Set<ApplianceObserver> observers = new CopyOnWriteArraySet<>();

    /**
     * Registers an observer if it is not already present.
     *
     * @param observer the observer to notify; must not be {@code null}
     * @throws IllegalArgumentException if {@code observer} is {@code null}
     */
    public void register(ApplianceObserver observer) {
        if (observer == null) {
            throw new IllegalArgumentException("observer is required");
        }
        observers.add(observer);
    }

    /**
     * Removes a previously registered observer.
     *
     * @param observer the observer to remove
     */
    public void unregister(ApplianceObserver observer) {
        observers.remove(observer);
    }

    /**
     * Publishes an event to all currently registered observers.
     *
     * <p>Each observer is invoked in turn. A {@link RuntimeException} thrown by an
     * observer is logged and isolated from the other observers.</p>
     *
     * @param event the event to publish; must not be {@code null}
     * @throws IllegalArgumentException if {@code event} is {@code null}
     */
    public void notifyObservers(ApplianceEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("event is required");
        }
        for (ApplianceObserver observer : observers) {
            try {
                observer.onApplianceUpdated(event);
            } catch (RuntimeException exception) {
                LOGGER.log(Level.ERROR, "An appliance observer failed to process an event", exception);
            }
        }
    }
}
