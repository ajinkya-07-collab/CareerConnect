package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public class UpdateApplicationStatusHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        // Check recruiter session
        String sessionId = getSessionId(exchange);

        SessionManager.UserSession session =
                SessionManager.getSession(sessionId);

        if (session == null) {
            redirect(exchange, "/login.html");
            return;
        }

        // Only recruiters can update application status
        if (!"RECRUITER".equalsIgnoreCase(session.getRole())) {
            sendResponse(exchange, 403, "Access Denied");
            return;
        }

        try {

            // Read form data
            String body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
            );

            String applicationIdValue =
                    getFormValue(body, "applicationId");

            String status =
                    getFormValue(body, "status");

            if (applicationIdValue == null ||
                    status == null ||
                    applicationIdValue.isBlank() ||
                    status.isBlank()) {

                sendResponse(
                        exchange,
                        400,
                        "Application ID and status are required."
                );
                return;
            }

            long applicationId;

            try {
                applicationId =
                        Long.parseLong(applicationIdValue);

            } catch (NumberFormatException e) {

                sendResponse(
                        exchange,
                        400,
                        "Invalid application ID."
                );
                return;
            }

            // Allow only valid application statuses
            if (!isValidStatus(status)) {

                sendResponse(
                        exchange,
                        400,
                        "Invalid application status."
                );
                return;
            }

            // Update status
            boolean updated =
                    ApplicationDAO.updateApplicationStatus(
                            applicationId,
                            session.getEmail(),
                            status
                    );

            if (!updated) {

                sendResponse(
                        exchange,
                        404,
                        "Application not found or access denied."
                );
                return;
            }

            // Return to applicant review page
            redirect(
                    exchange,
                    "/recruiter/applicant-review.html?id="
                            + applicationId
            );

        } catch (Exception e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "Unable to update application status."
            );
        }
    }

    private static boolean isValidStatus(String status) {

        return status.equals("APPLIED")
                || status.equals("UNDER_REVIEW")
                || status.equals("SHORTLISTED")
                || status.equals("REJECTED");
    }

    private static String getFormValue(
            String body,
            String name) {

        if (body == null || body.isBlank()) {
            return null;
        }

        for (String parameter : body.split("&")) {

            String[] parts =
                    parameter.split("=", 2);

            if (parts.length == 2 &&
                    parts[0].equals(name)) {

                return URLDecoder.decode(
                        parts[1],
                        StandardCharsets.UTF_8
                );
            }
        }

        return null;
    }

    private static String getSessionId(
            HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders()
                        .getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie :
                cookieHeader.split(";")) {

            String[] parts =
                    cookie.trim().split("=", 2);

            if (parts.length == 2 &&
                    parts[0].equals("SESSION_ID")) {

                return parts[1];
            }
        }

        return null;
    }

    private static void redirect(
            HttpExchange exchange,
            String location) throws IOException {

        exchange.getResponseHeaders()
                .set("Location", location);

        exchange.sendResponseHeaders(
                303,
                -1
        );

        exchange.close();
    }

    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String message) throws IOException {

        byte[] response =
                message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set(
                        "Content-Type",
                        "text/plain; charset=UTF-8"
                );

        exchange.sendResponseHeaders(
                status,
                response.length
        );

        try (OutputStream os =
                     exchange.getResponseBody()) {

            os.write(response);
        }
    }
}