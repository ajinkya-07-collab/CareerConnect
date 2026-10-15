
package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

public class UpdateCandidateStatusHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        SessionManager.UserSession session = getSession(exchange);

        if (session == null ||
                !"ADMIN".equalsIgnoreCase(session.getRole())) {
            redirect(exchange, "/login.html");
            return;
        }

        String body = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );

        Map<String, String> params = parseFormData(body);

        try {
            long userId = Long.parseLong(
                    params.getOrDefault("userId", "")
            );

            String status = params.getOrDefault("status", "");

            boolean updated = UserDAO.updateCandidateStatus(
                    userId,
                    status
            );

            if (!updated) {
                sendResponse(
                        exchange,
                        400,
                        "Candidate status was not updated."
                );
                return;
            }

            redirect(exchange, "/admin/users.html");

        } catch (NumberFormatException e) {
            sendResponse(exchange, 400, "Invalid candidate ID.");
        } catch (SQLException e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "Database error.");
        }
    }

    private Map<String, String> parseFormData(String body) {
        Map<String, String> params = new HashMap<>();

        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0],
                    StandardCharsets.UTF_8
            );

            String value = parts.length > 1
                    ? URLDecoder.decode(
                    parts[1],
                    StandardCharsets.UTF_8
            )
                    : "";

            params.put(key, value);
        }

        return params;
    }

    private void redirect(HttpExchange exchange, String location)
            throws IOException {
        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    private void sendResponse(
            HttpExchange exchange,
            int status,
            String message
    ) throws IOException {
        byte[] response = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);

        try (var output = exchange.getResponseBody()) {
            output.write(response);
        }
    }

    private SessionManager.UserSession getSession(
            HttpExchange exchange) {

        String cookieHeader = exchange.getRequestHeaders()
                .getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {
            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2 &&
                    parts[0].equals("SESSION_ID")) {
                return SessionManager.getSession(parts[1]);
            }
        }

        return null;
    }

}

