package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

public class RegistrationHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        System.out.println(
                "Registration Request: "
                        + exchange.getRequestMethod()
                        + " "
                        + exchange.getRequestURI()
        );

        // Accept only POST requests
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        // Read the form data sent by the browser
        String requestBody = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );

        // Convert the form data into a map
        Map<String, String> formData = parseFormData(requestBody);

        // Extract registration details
        String fullName = formData.getOrDefault("fullName", "").trim();
        String phone = formData.getOrDefault("phone", "").trim();
        String email = formData.getOrDefault("email", "").trim();

        String education = formData.getOrDefault("education", "").trim();
        String course = formData.getOrDefault("course", "").trim();
        String college = formData.getOrDefault("college", "").trim();

        String graduationYearText =
                formData.getOrDefault("graduationYear", "").trim();

        String experience = formData.getOrDefault("experience", "").trim();

        String password = formData.getOrDefault("password", "");
        String confirmPassword =
                formData.getOrDefault("confirmPassword", "");

        String terms = formData.getOrDefault("terms", "");

        // Check required fields
        if (fullName.isEmpty()
                || phone.isEmpty()
                || email.isEmpty()
                || education.isEmpty()
                || course.isEmpty()
                || college.isEmpty()
                || graduationYearText.isEmpty()
                || experience.isEmpty()
                || password.isEmpty()
                || confirmPassword.isEmpty()) {

            sendResponse(exchange, 400,
                    "Please fill in all required fields.");
            return;
        }

        // Validate field lengths
        if (fullName.length() > 100
                || phone.length() > 15
                || email.length() > 150
                || course.length() > 100
                || college.length() > 150
                || password.length() > 100) {

            sendResponse(exchange, 400,
                    "One or more fields are too long.");
            return;
        }

        // Validate password confirmation
        if (!password.equals(confirmPassword)) {
            sendResponse(exchange, 400, "Passwords do not match.");
            return;
        }

        // Validate password length
        if (password.length() < 8) {
            sendResponse(exchange, 400,
                    "Password must contain at least 8 characters.");
            return;
        }

        // Validate terms and conditions
        if (!terms.equals("accepted")) {
            sendResponse(exchange, 400,
                    "Please accept the Terms and Conditions.");
            return;
        }

        // Convert graduation year into an integer
        int graduationYear;

        try {
            graduationYear = Integer.parseInt(graduationYearText);
        } catch (NumberFormatException e) {
            sendResponse(exchange, 400,
                    "Please select a valid graduation year.");
            return;
        }

        // Validate graduation year
        if (graduationYear < 2024 || graduationYear > 2030) {
            sendResponse(exchange, 400,
                    "Please select a graduation year between 2024 and 2030.");
            return;
        }

        // Register candidate and save profile details
        try {
            UserDAO userDAO = new UserDAO();

            boolean registered = userDAO.registerCandidate(
                    fullName,
                    email,
                    password,
                    phone,
                    education,
                    course,
                    college,
                    graduationYear,
                    experience
            );

            if (registered) {
                sendResponse(exchange, 200,
                        "Candidate registered successfully! "
                                + "You can now <a href='/login.html'>login</a>.");
            } else {
                sendResponse(exchange, 500,
                        "Registration failed. Please try again.");
            }

        } catch (SQLException e) {

            // Log technical error in the server console
            e.printStackTrace();

            // Handle duplicate email
            if (e.getErrorCode() == 1062) {
                sendResponse(exchange, 409,
                        "An account with this email already exists.");
            } else {
                sendResponse(exchange, 500,
                        "A database error occurred. Please try again later.");
            }
        }
    }

    // Convert URL-encoded form data into key-value pairs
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

    // Send an HTML response to the browser
    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String message
    ) throws IOException {

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport"
                          content="width=device-width, initial-scale=1.0">
                    <title>CareerConnect Registration</title>
                    <script src="https://cdn.tailwindcss.com"></script>
                </head>

                <body class="min-h-screen bg-slate-100
                             flex items-center justify-center p-6">

                    <div class="max-w-lg w-full bg-white rounded-2xl
                                shadow-lg p-8 text-center">

                        <h1 class="text-2xl font-bold mb-4">
                            CareerConnect
                        </h1>

                        <p class="text-slate-700 mb-6">
                """ + message + """
                        </p>

                        <a href="/register.html"
                           class="inline-block rounded-lg bg-blue-600
                                  px-6 py-3 text-white font-semibold">
                            Back to Registration
                        </a>

                    </div>

                </body>
                </html>
                """;

        byte[] responseBytes = html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.sendResponseHeaders(statusCode, responseBytes.length);

        try (var output = exchange.getResponseBody()) {
            output.write(responseBytes);
        }
    }
}