package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

public class LogoutHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        // Allow only POST requests
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
            return;
        }

        // Get the session ID from the cookie
        String sessionId = null;

        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader != null) {
            for (String cookie : cookieHeader.split(";")) {
                String[] parts = cookie.trim().split("=", 2);

                if (parts.length == 2 &&
                        parts[0].equals("SESSION_ID")) {
                    sessionId = parts[1];
                    break;
                }
            }
        }

        // Remove the session from the session manager
        if (sessionId != null) {
            SessionManager.removeSession(sessionId);
        }

        // Clear the browser's session cookie
        exchange.getResponseHeaders().add(
                "Set-Cookie",
                "SESSION_ID=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0"
        );

        // Redirect to the login page
        exchange.getResponseHeaders().set("Location", "/login.html");
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }
}