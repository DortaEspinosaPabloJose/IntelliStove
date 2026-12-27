package org.ull.esit.model;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies construction, immutability and validation rules of
 * {@link ConfigurationRequest}.
 */
class ConfigurationRequestTest {

    @Test
    void buildsImmutableConfigurationRequest() {
        ConfigurationRequest request = new ConfigurationRequest.Builder()
                .applianceId("oven-1")
                .parameter("targetTemperature", 180)
                .parameters(Map.of("mode", "grill"))
                .build();

        assertEquals("oven-1", request.applianceId());
        assertEquals(180, request.parameters().get("targetTemperature"));
        assertEquals("grill", request.parameters().get("mode"));
        assertThrows(UnsupportedOperationException.class,
                () -> request.parameters().put("mode", "bake"));
    }

    @Test
    void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new ConfigurationRequest.Builder()
                .parameter("mode", "grill").build());
        assertThrows(IllegalArgumentException.class, () -> new ConfigurationRequest.Builder()
                .applianceId("oven-1").parameter(" ", "grill"));
        assertThrows(IllegalArgumentException.class, () -> new ConfigurationRequest.Builder()
                .applianceId("oven-1").parameter("mode", null));
    }
}
