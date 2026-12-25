package org.ull.esit.observer;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.SensorReading;

public record ApplianceEvent(Appliance appliance, SensorReading reading) {

    public ApplianceEvent {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        if (reading == null) {
            throw new IllegalArgumentException("reading is required");
        }
    }
}
