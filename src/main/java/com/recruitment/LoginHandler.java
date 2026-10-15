package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

public class LoginHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        System.out.println(
                "Login Request: "
                        + exchange.getRequestMethod()
                        + " "
                        + exchange.getRequestURI()
        );

        // Accept POST requests only
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {

            exchange.getResponseHeaders().set("Allow", "POST");

            sendResponse(
                    exchange,
                    405,
                    "Invalid Request",
                    "Only POST requests are allowed."
            );

            return;
        }

        // Read submitted form data
        String requestBody = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );

        Map<String, String> formData = parseFormData(requestBody);

        // Extract form fields
        String email = formData.getOrDefault("email", "").trim();
        String password = formData.getOrDefault("password", "");
        String role = formData.getOrDefault("role", "").trim();

        // Validate required fields
        if (email.isEmpty() || password.isEmpty() || role.isEmpty()) {

            sendResponse(
                    exchange,
                    400,
                    "Missing Information",
                    "Please enter your email, password, and select your role."
            );

            return;
        }

        // Validate allowed roles
        if (!role.equals("CANDIDATE")
                && !role.equals("RECRUITER")
                && !role.equals("ADMIN")) {

            sendResponse(
                    exchange,
                    400,
                    "Invalid Role",
                    "Please select a valid account role."
            );

            return;
        }

        // Check login credentials
        UserDAO userDAO = new UserDAO();

        try {

            boolean validLogin = userDAO.validateLogin(
                    email,
                    password,
                    role
            );

            if (validLogin) {

                // Create a session for the logged-in user
                String sessionId = SessionManager.createSession(email, role);

                // Store the session ID in a browser cookie
                exchange.getResponseHeaders().add(
                        "Set-Cookie",
                        "SESSION_ID=" + sessionId
                                + "; Path=/"
                                + "; HttpOnly"
                                + "; SameSite=Lax"
                );

                String dashboardPath;

                switch (role) {

                    case "CANDIDATE":
                        dashboardPath = "/candidate/dashboard.html";
                        break;

                    case "RECRUITER":
                        dashboardPath = "/recruiter/dashboard.html";
                        break;

                    case "ADMIN":
                        dashboardPath = "/admin/dashboard.html";
                        break;

                    default:
                        dashboardPath = "/login.html";
                        break;
                }

                // Redirect the user to the appropriate dashboard
                exchange.getResponseHeaders().set(
                        "Location",
                        dashboardPath
                );

                exchange.sendResponseHeaders(303, -1);

                exchange.close();

            } else {

                sendResponse(
                        exchange,
                        401,
                        "Login Failed",
                        "Invalid email, password, or role. Your account may also be inactive."
                );
            }

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "Server Error",
                    "Unable to process your login right now. Please try again later."
            );
        }
    }


    // Parse URL-encoded form data
    private Map<String, String> parseFormData(String requestBody) {

        Map<String, String> formData = new HashMap<>();

        if (requestBody == null || requestBody.isEmpty()) {
            return formData;
        }

        String[] pairs = requestBody.split("&");

        for (String pair : pairs) {

            String[] keyValue = pair.split("=", 2);

            String key = URLDecoder.decode(
                    keyValue[0],
                    StandardCharsets.UTF_8
            );

            String value = "";

            if (keyValue.length > 1) {

                value = URLDecoder.decode(
                        keyValue[1],
                        StandardCharsets.UTF_8
                );
            }

            formData.put(key, value);
        }

        return formData;
    }


    // Send an HTML response
    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String heading,
            String message
    ) throws IOException {

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>%s | CareerConnect</title>
                    <script src="https://cdn.tailwindcss.com"></script>
                </head>

                <body class="min-h-screen bg-slate-100 flex items-center justify-center p-5">

                    <div class="w-full max-w-xl rounded-3xl bg-white p-8 text-center shadow-xl">

                        <h1 class="mb-6 text-3xl font-extrabold text-slate-900">
                            Career<span class="text-blue-600">Connect</span>
                        </h1>

                        <h2 class="mb-4 text-2xl font-bold text-slate-800">
                            %s
                        </h2>

                        <p class="mb-8 text-lg text-slate-600">
                            %s
                        </p>

                        <a href="/login.html"
                           class="inline-block rounded-xl bg-blue-600 px-8 py-4 font-semibold text-white hover:bg-blue-700">
                            Back to Login
                        </a>

                    </div>

                </body>
                </html>
                """.formatted(heading, heading, message);

        byte[] responseBytes = html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.getResponseHeaders().set(
                "Cache-Control",
                "no-store"
        );

        exchange.sendResponseHeaders(statusCode, responseBytes.length);

        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(responseBytes);
        }
    }
}