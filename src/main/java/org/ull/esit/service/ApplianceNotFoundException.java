package org.ull.esit.service;

public final class ApplianceNotFoundException extends RuntimeException {

    public ApplianceNotFoundException(String applianceId) {
        super("Appliance not found: " + applianceId);
    }
}
