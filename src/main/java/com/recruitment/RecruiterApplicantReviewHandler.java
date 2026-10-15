package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

public class RecruiterApplicantReviewHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        SessionManager.UserSession session = getSession(exchange);

        if (session == null ||
                !"RECRUITER".equalsIgnoreCase(session.getRole())) {

            redirect(exchange, "/login.html");
            return;
        }

        String query = exchange.getRequestURI().getQuery();

        if (query == null || !query.contains("id=")) {
            sendError(exchange, "Invalid application ID.");
            return;
        }

        long applicationId;

        try {
            applicationId = Long.parseLong(
                    getQueryParameter(query, "id")
            );
        } catch (Exception e) {
            sendError(exchange, "Invalid application ID.");
            return;
        }

        try {

            List<Map<String, Object>> applications =
                    ApplicationDAO.getApplicationsByRecruiter(
                            session.getEmail()
                    );

            Map<String, Object> application = null;

            for (Map<String, Object> item : applications) {

                long id =
                        ((Number) item.get("applicationId")).longValue();

                if (id == applicationId) {
                    application = item;
                    break;
                }
            }

            if (application == null) {
                sendError(exchange, "Application not found.");
                return;
            }

            String html = readTemplate();

            String candidateName =
                    safe(application.get("candidateName"));

            String candidateEmail =
                    safe(application.get("candidateEmail"));

            String candidatePhone =
                    safe(application.get("candidatePhone"));

            String jobTitle =
                    safe(application.get("jobTitle"));

            String companyName =
                    safe(application.get("companyName"));

            String location =
                    safe(application.get("location"));

            String jobType =
                    safe(application.get("jobType"));

            String status =
                    safe(application.get("status"));

            String coverLetter =
                    safe(application.get("coverLetter"));

            String appliedAt =
                    formatDate(application.get("appliedAt"));

            String initials =
                    getInitials(candidateName);


            // Replace candidate information
            html = html.replace(
                    "{{CANDIDATE_NAME}}",
                    candidateName
            );

            html = html.replace(
                    "{{CANDIDATE_INITIALS}}",
                    initials
            );

            html = html.replace(
                    "{{CANDIDATE_EMAIL}}",
                    candidateEmail
            );

            html = html.replace(
                    "{{CANDIDATE_PHONE}}",
                    candidatePhone
            );


            // Replace job information
            html = html.replace(
                    "{{JOB_TITLE}}",
                    jobTitle
            );

            html = html.replace(
                    "{{COMPANY_NAME}}",
                    companyName
            );

            html = html.replace(
                    "{{LOCATION}}",
                    location
            );

            html = html.replace(
                    "{{JOB_TYPE}}",
                    jobType
            );


            // Replace application information
            html = html.replace(
                    "{{APPLICATION_STATUS}}",
                    formatStatus(status)
            );

            html = html.replace(
                    "{{APPLIED_DATE}}",
                    appliedAt
            );


            // Replace cover letter
            html = html.replace(
                    "{{COVER_LETTER}}",
                    coverLetter.isBlank()
                            ? "No cover letter provided."
                            : coverLetter
            );


            // IMPORTANT:
            // Used by the status update form
            html = html.replace(
                    "{{APPLICATION_ID}}",
                    String.valueOf(applicationId)
            );


            sendHtml(exchange, html);

        } catch (Exception e) {

            e.printStackTrace();

            sendError(
                    exchange,
                    "Unable to load applicant details."
            );
        }
    }


    private String readTemplate() throws IOException {

        String path =
                "/pages/recruiter/applicant-review.html";

        try (InputStream input =
                     RecruiterApplicantReviewHandler.class
                             .getResourceAsStream(path)) {

            if (input == null) {
                throw new IOException(
                        "Template not found: " + path
                );
            }

            return new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }


    private SessionManager.UserSession getSession(
            HttpExchange exchange) {

        String cookie =
                exchange.getRequestHeaders()
                        .getFirst("Cookie");

        if (cookie == null) {
            return null;
        }

        for (String part : cookie.split(";")) {

            String trimmed = part.trim();

            if (trimmed.startsWith("SESSION_ID=")) {

                String sessionId =
                        trimmed.substring(
                                "SESSION_ID=".length()
                        );

                return SessionManager.getSession(
                        sessionId
                );
            }
        }

        return null;
    }


    private String getQueryParameter(
            String query,
            String name) {

        for (String parameter : query.split("&")) {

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


    private String safe(Object value) {

        if (value == null) {
            return "";
        }

        return escapeHtml(
                String.valueOf(value)
        );
    }


    private String escapeHtml(String value) {

        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }


    private String getInitials(String name) {

        if (name == null || name.isBlank()) {
            return "C";
        }

        String[] parts =
                name.trim().split("\\s+");

        if (parts.length == 1) {

            return parts[0]
                    .substring(0, 1)
                    .toUpperCase();
        }

        return (
                parts[0].substring(0, 1)
                        +
                        parts[parts.length - 1]
                                .substring(0, 1)
        ).toUpperCase();
    }


    private String formatStatus(String status) {

        if (status == null || status.isBlank()) {
            return "Unknown";
        }

        return switch (status) {

            case "APPLIED" ->
                    "New Application";

            case "UNDER_REVIEW" ->
                    "Under Review";

            case "SHORTLISTED" ->
                    "Shortlisted";

            case "REJECTED" ->
                    "Rejected";

            default ->
                    status;
        };
    }


    private String formatDate(Object value) {

        if (value == null) {
            return "-";
        }

        if (value instanceof Timestamp timestamp) {

            return timestamp
                    .toLocalDateTime()
                    .toLocalDate()
                    .toString();
        }

        return String.valueOf(value);
    }


    private void sendHtml(
            HttpExchange exchange,
            String html) throws IOException {

        byte[] response =
                html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set(
                        "Content-Type",
                        "text/html; charset=UTF-8"
                );

        exchange.sendResponseHeaders(
                200,
                response.length
        );

        try (OutputStream output =
                     exchange.getResponseBody()) {

            output.write(response);
        }
    }


    private void sendError(
            HttpExchange exchange,
            String message) throws IOException {

        String html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>Error | CareerConnect</title>
                </head>

                <body style="font-family: Arial; padding: 40px;">

                    <h2>%s</h2>

                    <a href="/recruiter/applicants.html">
                        Back to Applicants
                    </a>

                </body>
                </html>
                """.formatted(
                escapeHtml(message)
        );

        sendHtml(exchange, html);
    }


    private void redirect(
            HttpExchange exchange,
            String location) throws IOException {

        exchange.getResponseHeaders()
                .set("Location", location);

        exchange.sendResponseHeaders(
                302,
                -1
        );

        exchange.close();
    }
}