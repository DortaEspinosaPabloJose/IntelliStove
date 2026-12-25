package org.ull.esit.service;

public final class ApplianceAlreadyExistsException extends RuntimeException {

    public ApplianceAlreadyExistsException(String applianceId) {
        super("Appliance already exists: " + applianceId);
    }
}
