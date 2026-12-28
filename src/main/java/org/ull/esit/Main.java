package org.ull.esit;

import org.ull.esit.server.CentralServer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/**
 * Standalone entry point for the IntelliStove central server.
 *
 * <p>The server listens on port {@code 8080} by default and stores its SQLite database at
 * {@code data/intellistove.db}. Both can be overridden with command-line options
 * ({@code --port <port>}, {@code --db <path>}) or the {@code INTELLISTOVE_DB} environment
 * variable for the database path. A single legacy numeric argument is still accepted as
 * the port for backwards compatibility.</p>
 */
public final class Main {

    private static final int DEFAULT_PORT = 8080;
    private static final String DATABASE_ENV_VARIABLE = "INTELLISTOVE_DB";
    private static final String USAGE =
            "Usage: java org.ull.esit.Main [port] [--port <port>] [--db <path>]";

    private Main() {
    }

    /**
     * Starts the central server and registers a JVM shutdown hook that stops it.
     *
     * <p>The method returns after the server has been started; request handling continues
     * on the server's executor threads until the process terminates or the server is
     * stopped.</p>
     *
     * @param args optional command-line options
     * @throws IllegalArgumentException if an argument is invalid
     * @throws IOException              if the server cannot bind or the database cannot be
     *                                  opened
     */
    public static void main(String[] args) throws IOException {
        Configuration configuration = parseConfiguration(args, System.getenv());
        CentralServer server = new CentralServer(
                configuration.port(), configuration.databasePath());
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "intellistove-shutdown"));
        System.out.printf(
                "IntelliStove central server listening on port %d (database: %s)%n",
                server.getPort(), configuration.databasePath());
    }

    /**
     * Resolves the server port and database path from command-line arguments and
     * environment variables.
     *
     * <p>Precedence for the database path is CLI option, then {@code INTELLISTOVE_DB}, then
     * {@link CentralServer#DEFAULT_DATABASE_PATH}. The port comes from CLI options, then
     * the default {@code 8080}.</p>
     *
     * @param args        command-line arguments
     * @param environment environment variables used for fallback configuration
     * @return the resolved server configuration
     * @throws IllegalArgumentException if an option or port is invalid
     */
    static Configuration parseConfiguration(String[] args, Map<String, String> environment) {
        if (args == null) {
            throw new IllegalArgumentException("args are required");
        }
        if (environment == null) {
            throw new IllegalArgumentException("environment is required");
        }
        Integer portArgument = null;
        String databaseArgument = null;

        if (args.length == 1 && !args[0].startsWith("--")) {
            portArgument = parsePort(args[0]);
        } else {
            for (int index = 0; index < args.length; index++) {
                String argument = args[index];
                if (argument.equals("--port")) {
                    if (index + 1 >= args.length) {
                        throw new IllegalArgumentException(USAGE);
                    }
                    portArgument = parsePort(args[++index]);
                } else if (argument.startsWith("--port=")) {
                    portArgument = parsePort(argument.substring("--port=".length()));
                } else if (argument.equals("--db")) {
                    if (index + 1 >= args.length) {
                        throw new IllegalArgumentException(USAGE);
                    }
                    databaseArgument = requireDatabasePath(args[++index]);
                } else if (argument.startsWith("--db=")) {
                    databaseArgument = requireDatabasePath(argument.substring("--db=".length()));
                } else {
                    throw new IllegalArgumentException(USAGE);
                }
            }
        }

        String environmentDatabase = environment.get(DATABASE_ENV_VARIABLE);
        Path databasePath;
        if (databaseArgument != null) {
            databasePath = Path.of(databaseArgument);
        } else if (environmentDatabase != null && !environmentDatabase.isBlank()) {
            databasePath = Path.of(environmentDatabase.trim());
        } else {
            databasePath = CentralServer.DEFAULT_DATABASE_PATH;
        }
        int port = portArgument == null ? DEFAULT_PORT : portArgument;
        return new Configuration(port, databasePath);
    }

    private static String requireDatabasePath(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Database path must not be blank");
        }
        return value.trim();
    }

    private static int parsePort(String value) {
        try {
            int port = Integer.parseInt(value.trim());
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Port must be between 1 and 65535");
            }
            return port;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Port must be a number", exception);
        }
    }

    /**
     * Resolved startup configuration for the central server.
     *
     * @param port         TCP port to bind
     * @param databasePath SQLite database file path
     */
    record Configuration(int port, Path databasePath) {
    }
}
