package org.ull.esit.model;

public record ApplianceSnapshot(Appliance appliance, SensorReading latestReading) {

    public ApplianceSnapshot {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
    }
}
