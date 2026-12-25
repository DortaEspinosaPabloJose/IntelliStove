package org.ull.esit.observer;

@FunctionalInterface
public interface ApplianceObserver {

    void onApplianceUpdated(ApplianceEvent event);
}
