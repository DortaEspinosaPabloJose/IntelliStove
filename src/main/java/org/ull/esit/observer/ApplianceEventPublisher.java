package org.ull.esit.observer;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

public final class ApplianceEventPublisher {

    private static final Logger LOGGER = System.getLogger(ApplianceEventPublisher.class.getName());

    private final Set<ApplianceObserver> observers = new CopyOnWriteArraySet<>();

    public void register(ApplianceObserver observer) {
        if (observer == null) {
            throw new IllegalArgumentException("observer is required");
        }
        observers.add(observer);
    }

    public void unregister(ApplianceObserver observer) {
        observers.remove(observer);
    }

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
