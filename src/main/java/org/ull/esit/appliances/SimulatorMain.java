package org.ull.esit.appliances;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Standalone synthetic appliance fleet that publishes artificial telemetry to the
 * central server.
 *
 * <p>The process registers a fridge, an oven, a dishwasher and a stove, polls the
 * queue-head scheduled automatic task through the central server API and sends one
 * reading per appliance every two seconds. It is intended for showcases and manual
 * verification; stop it with Ctrl+C when the demo is finished.</p>
 */
public final class SimulatorMain {

    private static final Logger LOGGER = System.getLogger(SimulatorMain.class.getName());
    private static final String DEFAULT_BASE_URL = "http://localhost:8080";
    private static final long PUBLISH_INTERVAL_MILLIS = 2_000;

    private SimulatorMain() {
    }

    /**
     * Starts the simulated appliance fleet.
     *
     * @param args optionally contains one central server base URL; defaults to
     *             {@code http://localhost:8080}
     * @throws Exception if registration fails or the simulator is interrupted
     */
    public static void main(String[] args) throws Exception {
        if (args.length > 1) {
            throw new IllegalArgumentException(
                    "Usage: java org.ull.esit.appliances.SimulatorMain [baseUrl]");
        }
        String baseUrl = args.length == 0 ? DEFAULT_BASE_URL : args[0];
        SimulatorClient client = new SimulatorClient(baseUrl, new ObjectMapper());
        List<SimulatedAppliance> appliances = List.of(
                SimulatedAppliance.fridge(),
                SimulatedAppliance.oven(),
                SimulatedAppliance.dishwasher(),
                SimulatedAppliance.stove());

        for (SimulatedAppliance appliance : appliances) {
            boolean created = client.register(appliance);
            if (created) {
                System.out.printf("Registered simulated appliance %s%n", appliance.id());
            } else {
                System.out.printf("Simulated appliance %s already registered; resuming%n", appliance.id());
            }
        }
        List<SimulatedApplianceController> controllers = appliances.stream()
                .map(appliance -> new SimulatedApplianceController(appliance, client))
                .toList();

        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        Runtime.getRuntime().addShutdownHook(new Thread(
                () -> scheduler.shutdownNow(), "intellistove-simulator-shutdown"));
        scheduler.scheduleAtFixedRate(
                () -> publishReadings(controllers, client),
                0,
                PUBLISH_INTERVAL_MILLIS,
                TimeUnit.MILLISECONDS);
        System.out.printf("Simulating telemetry against %s every %d ms%n", baseUrl, PUBLISH_INTERVAL_MILLIS);

        try {
            scheduler.awaitTermination(Long.MAX_VALUE, TimeUnit.DAYS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            scheduler.shutdownNow();
        }
    }

    private static void publishReadings(
            List<SimulatedApplianceController> controllers, SimulatorClient client) {
        Instant timestamp = Instant.now();
        for (SimulatedApplianceController controller : controllers) {
            String applianceId = controller.appliance().id();
            try {
                SimulatedReading reading = controller.tick(timestamp);
                client.sendReading(reading);
            } catch (IOException exception) {
                LOGGER.log(Level.WARNING, "Failed to simulate telemetry for " + applianceId, exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException exception) {
                LOGGER.log(Level.WARNING, "Failed to simulate telemetry for " + applianceId, exception);
            }
        }
    }
}
