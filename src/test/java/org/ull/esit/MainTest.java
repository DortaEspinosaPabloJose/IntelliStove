package org.ull.esit;

import org.junit.jupiter.api.Test;
import org.ull.esit.server.CentralServer;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies command-line and environment configuration resolution for {@link Main}.
 */
class MainTest {

    @Test
    void usesDefaultPortAndDatabasePathWhenNoConfigurationIsSupplied() {
        Main.Configuration configuration = Main.parseConfiguration(new String[0], Map.of());

        assertEquals(8080, configuration.port());
        assertEquals(CentralServer.DEFAULT_DATABASE_PATH, configuration.databasePath());
    }

    @Test
    void keepsLegacySingleNumericPortArgumentWorking() {
        Main.Configuration configuration = Main.parseConfiguration(
                new String[]{"9090"},
                Map.of("INTELLISTOVE_DB", "env/intellistove.db"));

        assertEquals(9090, configuration.port());
        assertEquals(Path.of("env/intellistove.db"), configuration.databasePath());
    }

    @Test
    void resolvesDatabasePathPrecedenceCliThenEnvironmentThenDefault() {
        assertEquals(
                Path.of("from-env.db"),
                Main.parseConfiguration(
                        new String[0],
                        Map.of("INTELLISTOVE_DB", " from-env.db ")).databasePath());
        assertEquals(
                CentralServer.DEFAULT_DATABASE_PATH,
                Main.parseConfiguration(
                        new String[0],
                        Map.of("INTELLISTOVE_DB", "  ")).databasePath());
        assertEquals(
                Path.of("from-cli.db"),
                Main.parseConfiguration(
                        new String[]{"--db", "from-cli.db"},
                        Map.of("INTELLISTOVE_DB", "from-env.db")).databasePath());
        assertEquals(
                Path.of("from-cli-equals.db"),
                Main.parseConfiguration(
                        new String[]{"--db=from-cli-equals.db"},
                        Map.of("INTELLISTOVE_DB", "from-env.db")).databasePath());
    }

    @Test
    void parsesLongPortOptions() {
        Main.Configuration separate = Main.parseConfiguration(
                new String[]{"--port", "8181", "--db", "data/test.db"}, Map.of());
        Main.Configuration inline = Main.parseConfiguration(
                new String[]{"--port=8282"}, Map.of());

        assertEquals(8181, separate.port());
        assertEquals(Path.of("data/test.db"), separate.databasePath());
        assertEquals(8282, inline.port());
    }

    @Test
    void rejectsInvalidArgumentsAndPorts() {
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"0"}, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"65536"}, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"not-a-port"}, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"--port"}, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"--db"}, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"--db", "  "}, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"--unknown"}, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Main.parseConfiguration(new String[]{"--port", "8080", "extra"}, Map.of()));
    }
}
