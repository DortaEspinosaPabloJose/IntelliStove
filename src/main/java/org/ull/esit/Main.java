package org.ull.esit;

import org.ull.esit.server.CentralServer;

import java.io.IOException;

/**
 * Standalone entry point for the IntelliStove central server.
 *
 * <p>The server listens on port {@code 8080} by default. An optional single command-line
 * argument overrides the port with a value between {@code 1} and {@code 65535}.</p>
 */
public final class Main {

    private static final int DEFAULT_PORT = 8080;

    private Main() {
    }

    /**
     * Starts the central server and registers a JVM shutdown hook that stops it.
     *
     * <p>The method returns after the server has been started; request handling continues
     * on the server's executor threads until the process terminates or the server is
     * stopped.</p>
     *
     * @param args optionally contains a single TCP port number
     * @throws IllegalArgumentException if more than one argument is supplied or the port
     *                                  is not an integer between 1 and 65535
     * @throws IOException              if the server cannot bind to the requested port
     */
    public static void main(String[] args) throws IOException {
        int port = parsePort(args);
        CentralServer server = new CentralServer(port);
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "intellistove-shutdown"));
        System.out.printf("IntelliStove central server listening on port %d%n", server.getPort());
    }

    /**
     * Parses the optional port argument.
     *
     * @param args command-line arguments
     * @return the configured port, or {@link #DEFAULT_PORT} when no argument is supplied
     * @throws IllegalArgumentException if the argument count is invalid, the argument is
     *                                  not a number, or the port is outside the valid TCP
     *                                  port range
     */
    private static int parsePort(String[] args) {
        if (args.length > 1) {
            throw new IllegalArgumentException("Usage: java org.ull.esit.Main [port]");
        }
        if (args.length == 0) {
            return DEFAULT_PORT;
        }
        try {
            int port = Integer.parseInt(args[0]);
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Port must be between 1 and 65535");
            }
            return port;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Port must be a number", exception);
        }
    }
}
