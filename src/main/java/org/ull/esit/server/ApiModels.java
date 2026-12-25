package org.ull.esit.server;

import java.util.List;

public final class ApiModels {

    private ApiModels() {
    }

    public record RegisterApplianceRequest(
            String id,
            String name,
            String type,
            String manufacturer,
            String model,
            String networkAddress,
            List<String> sensors) {
    }

    public record TelemetryRequest(
            String timestamp,
            Double temperature,
            Double powerUsage,
            String operatingState) {
    }

    public record ReadingResponse(
            String applianceId,
            String timestamp,
            Double temperature,
            Double powerUsage,
            String operatingState) {
    }

    public record ApplianceResponse(
            String id,
            String name,
            String type,
            String manufacturer,
            String model,
            String networkAddress,
            List<String> sensors,
            ReadingResponse latestReading) {
    }

    public record ErrorResponse(String error) {
    }
}
