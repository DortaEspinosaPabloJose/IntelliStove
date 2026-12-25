package org.ull.esit;

import org.ull.esit.server.CentralServer;

import java.io.IOException;

public final class Main {

    private static final int DEFAULT_PORT = 8080;

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        int port = parsePort(args);
        CentralServer server = new CentralServer(port);
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "intellistove-shutdown"));
        System.out.printf("IntelliStove central server listening on port %d%n", server.getPort());
    }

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
