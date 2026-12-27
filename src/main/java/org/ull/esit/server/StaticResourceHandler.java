package org.ull.esit.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Serves the static assets of the browser showcase dashboard from the classpath.
 *
 * <p>Only the exact resource paths needed by the dashboard are exposed; any other path
 * returns {@code 404}. Non-GET requests return {@code 405} with an {@code Allow: GET}
 * header.</p>
 */
public final class StaticResourceHandler implements HttpHandler {

    private record Resource(String classpathPath, String contentType) {
    }

    private static final Map<String, Resource> RESOURCES = Map.of(
            "/", new Resource("/web/index.html", "text/html; charset=utf-8"),
            "/index.html", new Resource("/web/index.html", "text/html; charset=utf-8"),
            "/styles.css", new Resource("/web/styles.css", "text/css; charset=utf-8"),
            "/app.js", new Resource("/web/app.js", "application/javascript; charset=utf-8"));

    /**
     * Handles one dashboard asset request and closes the exchange when finished.
     *
     * @param exchange the HTTP exchange to handle
     * @throws IOException if reading the resource or writing the response fails
     */
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            if (!"GET".equals(exchange.getRequestMethod())) {
                sendText(exchange, 405, "Method not allowed", "GET");
                return;
            }
            Resource resource = RESOURCES.get(exchange.getRequestURI().getPath());
            if (resource == null) {
                sendText(exchange, 404, "Not found", null);
                return;
            }
            byte[] payload;
            try (InputStream input = StaticResourceHandler.class.getResourceAsStream(resource.classpathPath())) {
                if (input == null) {
                    sendText(exchange, 404, "Not found", null);
                    return;
                }
                payload = input.readAllBytes();
            }
            exchange.getResponseHeaders().set("Content-Type", resource.contentType());
            exchange.sendResponseHeaders(200, payload.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(payload);
            }
        } finally {
            exchange.close();
        }
    }

    private void sendText(
            HttpExchange exchange, int status, String message, String allowedMethods) throws IOException {
        if (allowedMethods != null) {
            exchange.getResponseHeaders().set("Allow", allowedMethods);
        }
        byte[] payload = message.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(payload);
        }
    }
}
