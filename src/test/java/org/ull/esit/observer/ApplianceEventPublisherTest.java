package org.ull.esit.observer;

import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.SensorReading;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies observer registration, removal, delivery and failure isolation in
 * {@link ApplianceEventPublisher}.
 */
class ApplianceEventPublisherTest {

    @Test
    void notifiesRegisteredObserversAndHonoursUnregister() {
        ApplianceEventPublisher publisher = new ApplianceEventPublisher();
        List<ApplianceEvent> firstEvents = new ArrayList<>();
        List<ApplianceEvent> secondEvents = new ArrayList<>();
        ApplianceObserver first = firstEvents::add;
        ApplianceObserver second = secondEvents::add;

        publisher.register(first);
        publisher.register(second);
        ApplianceEvent event = createEvent();
        publisher.notifyObservers(event);

        assertEquals(List.of(event), firstEvents);
        assertEquals(List.of(event), secondEvents);

        publisher.unregister(first);
        publisher.notifyObservers(event);

        assertEquals(1, firstEvents.size());
        assertEquals(2, secondEvents.size());
    }

    @Test
    void continuesNotifyingWhenAnObserverFails() {
        ApplianceEventPublisher publisher = new ApplianceEventPublisher();
        List<ApplianceEvent> received = new ArrayList<>();
        publisher.register(event -> {
            throw new IllegalStateException("Observer failure");
        });
        publisher.register(received::add);

        ApplianceEvent event = createEvent();
        publisher.notifyObservers(event);

        assertEquals(List.of(event), received);
    }

    @Test
    void rejectsNullArguments() {
        ApplianceEventPublisher publisher = new ApplianceEventPublisher();
        assertThrows(IllegalArgumentException.class, () -> publisher.register(null));
        assertThrows(IllegalArgumentException.class, () -> publisher.notifyObservers(null));
    }

    private static ApplianceEvent createEvent() {
        Appliance appliance = new Appliance.Builder()
                .id("fridge-1").name("Fridge").type("refrigerator").build();
        SensorReading reading = new SensorReading.Builder()
                .applianceId("fridge-1")
                .timestamp(Instant.parse("2026-01-01T10:00:00Z"))
                .temperature(4.0)
                .build();
        return new ApplianceEvent(appliance, reading);
    }
}
