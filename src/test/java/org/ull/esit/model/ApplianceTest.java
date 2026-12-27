package org.ull.esit.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies construction, immutability and validation rules of {@link Appliance}.
 */
class ApplianceTest {

    @Test
    void buildsImmutableApplianceWithOptionalFields() {
        Appliance appliance = new Appliance.Builder()
                .id("fridge-1")
                .name("Kitchen fridge")
                .type("refrigerator")
                .manufacturer("Acme")
                .model("Cool-100")
                .networkAddress("192.168.1.10")
                .addSensor("temperature")
                .sensors(List.of("power"))
                .addCapability(ApplianceCapability.USAGE_TRACKING)
                .capabilities(List.of(ApplianceCapability.SUPER_COOL))
                .build();

        assertEquals("fridge-1", appliance.id());
        assertEquals("Kitchen fridge", appliance.name());
        assertEquals("refrigerator", appliance.type());
        assertEquals("Acme", appliance.manufacturer());
        assertEquals("Cool-100", appliance.model());
        assertEquals("192.168.1.10", appliance.networkAddress());
        assertTrue(appliance.sensors().containsAll(List.of("temperature", "power")));
        assertEquals(2, appliance.sensors().size());
        assertThrows(UnsupportedOperationException.class, () -> appliance.sensors().add("door"));
        assertTrue(appliance.hasCapability(ApplianceCapability.USAGE_TRACKING));
        assertTrue(appliance.hasCapability(ApplianceCapability.SUPER_COOL));
        assertEquals(2, appliance.capabilities().size());
        assertThrows(UnsupportedOperationException.class,
                () -> appliance.capabilities().add(ApplianceCapability.DEFROST));
    }

    @Test
    void buildsWithOnlyRequiredFields() {
        Appliance appliance = new Appliance.Builder()
                .id("oven-1")
                .name("Oven")
                .type("oven")
                .build();

        assertEquals("oven-1", appliance.id());
        assertTrue(appliance.sensors().isEmpty());
    }

    @Test
    void rejectsMissingRequiredFields() {
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .name("Oven").type("oven").build());
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id("oven-1").type("oven").build());
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id("oven-1").name("Oven").build());
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id(" ").name("Oven").type("oven").build());
    }

    @Test
    void rejectsInvalidOptionalValues() {
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id("oven-1").name("Oven").type("oven").manufacturer(" ").build());
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id("oven-1").name("Oven").type("oven").addSensor(" "));
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id("oven-1").name("Oven").type("oven").sensors(null));
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id("oven-1").name("Oven").type("oven").addCapability(null));
        assertThrows(IllegalArgumentException.class, () -> new Appliance.Builder()
                .id("oven-1").name("Oven").type("oven").capabilities(null));
    }
}
