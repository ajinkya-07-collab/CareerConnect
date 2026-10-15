package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CandidateApplicationsHandler implements HttpHandler {

    private static final Path TEMPLATE_PATH = Path.of(
            "src/main/resources/pages/candidate/applications.html"
    );

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        // Check session
        String sessionId = getSessionId(exchange);
        SessionManager.UserSession session =
                SessionManager.getSession(sessionId);

        if (session == null) {
            redirect(exchange, "/login.html");
            return;
        }

        // Only candidates can access this page
        if (!"CANDIDATE".equalsIgnoreCase(session.getRole())) {
            sendResponse(exchange, 403, "Access Denied");
            return;
        }

        String candidateEmail = session.getEmail();

        try {
            // Read search and filter parameters
            Map<String, String> params =
                    parseQuery(exchange.getRequestURI().getRawQuery());

            String search = params.getOrDefault("search", "").trim();
            String status = params.getOrDefault("status", "").trim();
            String jobType = params.getOrDefault("jobType", "").trim();
            String sort = params.getOrDefault("sort", "newest").trim();

            // Retrieve candidate data
            String candidateName =
                    ApplicationDAO.getCandidateName(candidateEmail);

            List<Map<String, Object>> applications =
                    ApplicationDAO.getApplicationsByCandidate(candidateEmail);

            Map<String, Integer> summary =
                    ApplicationDAO.getApplicationSummary(candidateEmail);

            // Filter applications
            List<Map<String, Object>> filtered = new ArrayList<>();

            for (Map<String, Object> application : applications) {

                String title = value(application, "title");
                String company = value(application, "companyName");
                String applicationStatus = value(application, "status");
                String applicationJobType = value(application, "jobType");

                // Search by job title or company
                if (!search.isEmpty()
                        && !title.toLowerCase().contains(search.toLowerCase())
                        && !company.toLowerCase().contains(search.toLowerCase())) {
                    continue;
                }

                // Filter by application status
                if (!status.isEmpty()
                        && !applicationStatus.equalsIgnoreCase(status)) {
                    continue;
                }

                // Filter by job type
                if (!jobType.isEmpty()
                        && !applicationJobType.equalsIgnoreCase(jobType)) {
                    continue;
                }

                filtered.add(application);
            }

            // Sort applications
            switch (sort.toLowerCase()) {

                case "oldest":
                    filtered.sort(Comparator.comparing(
                            a -> getAppliedAt(a),
                            Comparator.nullsLast(Comparator.naturalOrder())
                    ));
                    break;

                case "company":
                    filtered.sort(Comparator.comparing(
                            a -> value(a, "companyName"),
                            String.CASE_INSENSITIVE_ORDER
                    ));
                    break;

                default:
                    filtered.sort(Comparator.comparing(
                            CandidateApplicationsHandler::getAppliedAt,
                            Comparator.nullsLast(Comparator.reverseOrder())
                    ));
                    break;
            }

            // Read HTML template
            String html = Files.readString(
                    TEMPLATE_PATH,
                    StandardCharsets.UTF_8
            );

            // Candidate name and initials
            String initials = getInitials(candidateName);

            html = html.replace("{{CANDIDATE_NAME}}", escapeHtml(candidateName));
            html = html.replace("{{CANDIDATE_INITIALS}}", escapeHtml(initials));

            // Summary cards
            html = html.replace(
                    "{{TOTAL_APPLICATIONS}}",
                    String.valueOf(summary.getOrDefault("total", 0))
            );

            html = html.replace(
                    "{{UNDER_REVIEW_COUNT}}",
                    String.valueOf(summary.getOrDefault("underReview", 0))
            );

            html = html.replace(
                    "{{SHORTLISTED_COUNT}}",
                    String.valueOf(summary.getOrDefault("shortlisted", 0))
            );

            html = html.replace(
                    "{{REJECTED_COUNT}}",
                    String.valueOf(summary.getOrDefault("rejected", 0))
            );

            // Preserve search/filter selections
            html = html.replace("{{SEARCH_VALUE}}", escapeHtml(search));

            html = html.replace("{{STATUS_ALL_SELECTED}}",
                    selected(status.isEmpty()));
            html = html.replace("{{STATUS_APPLIED_SELECTED}}",
                    selected(status.equalsIgnoreCase("APPLIED")));
            html = html.replace("{{STATUS_REVIEW_SELECTED}}",
                    selected(status.equalsIgnoreCase("UNDER_REVIEW")));
            html = html.replace("{{STATUS_SHORTLISTED_SELECTED}}",
                    selected(status.equalsIgnoreCase("SHORTLISTED")));
            html = html.replace("{{STATUS_REJECTED_SELECTED}}",
                    selected(status.equalsIgnoreCase("REJECTED")));

            html = html.replace("{{TYPE_ALL_SELECTED}}",
                    selected(jobType.isEmpty()));
            html = html.replace("{{TYPE_FULL_TIME_SELECTED}}",
                    selected(jobType.equalsIgnoreCase("FULL_TIME")));
            html = html.replace("{{TYPE_PART_TIME_SELECTED}}",
                    selected(jobType.equalsIgnoreCase("PART_TIME")));
            html = html.replace("{{TYPE_INTERNSHIP_SELECTED}}",
                    selected(jobType.equalsIgnoreCase("INTERNSHIP")));
            html = html.replace("{{TYPE_CONTRACT_SELECTED}}",
                    selected(jobType.equalsIgnoreCase("CONTRACT")));

            html = html.replace("{{SORT_NEWEST_SELECTED}}",
                    selected(sort.isEmpty() || sort.equalsIgnoreCase("newest")));
            html = html.replace("{{SORT_OLDEST_SELECTED}}",
                    selected(sort.equalsIgnoreCase("oldest")));
            html = html.replace("{{SORT_COMPANY_SELECTED}}",
                    selected(sort.equalsIgnoreCase("company")));

            // Generate application table rows
            html = html.replace(
                    "{{APPLICATION_ROWS}}",
                    generateApplicationRows(filtered)
            );

            // Result count and pagination
            int total = filtered.size();

            String range = total == 0
                    ? "0"
                    : "1-" + total;

            html = html.replace("{{APPLICATION_RANGE}}", range);
            html = html.replace("{{APPLICATION_TOTAL}}", String.valueOf(total));
            html = html.replace("{{PAGINATION}}", "");

            // Send completed page
            exchange.getResponseHeaders().set(
                    "Content-Type",
                    "text/html; charset=UTF-8"
            );

            exchange.getResponseHeaders().set(
                    "Cache-Control",
                    "no-store"
            );

            byte[] response = html.getBytes(StandardCharsets.UTF_8);

            exchange.sendResponseHeaders(200, response.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }

        } catch (Exception e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "Unable to load your applications.");
        }
    }

    // Generate table rows
    private static String generateApplicationRows(
            List<Map<String, Object>> applications) {

        if (applications.isEmpty()) {
            return """
                    <tr>
                        <td colspan="4" class="px-6 py-12 text-center">
                            <h3 class="text-lg font-semibold text-gray-800">
                                No applications found
                            </h3>
                            <p class="text-sm text-gray-500 mt-2">
                                Try changing your search or filters, or browse jobs.
                            </p>
                            <a href="../jobs.html"
                               class="inline-block mt-4 bg-blue-600 text-white
                                      px-5 py-2 rounded-lg hover:bg-blue-700">
                                Browse Jobs
                            </a>
                        </td>
                    </tr>
                    """;
        }

        StringBuilder rows = new StringBuilder();

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern("dd MMM yyyy");

        for (Map<String, Object> application : applications) {

            long jobId = ((Number) application.get("jobId")).longValue();

            String title = escapeHtml(value(application, "title"));
            String company = escapeHtml(value(application, "companyName"));
            String location = escapeHtml(value(application, "location"));
            String jobType = escapeHtml(formatJobType(
                    value(application, "jobType")
            ));

            String status = value(application, "status");
            String statusLabel = escapeHtml(formatStatus(status));
            String statusStyle = getStatusStyle(status);

            String appliedDate = "—";
            Timestamp timestamp = getAppliedAt(application);

            if (timestamp != null) {
                appliedDate = timestamp.toLocalDateTime().format(formatter);
            }

            rows.append("""
                    <tr class="hover:bg-gray-50">
                        <td class="px-6 py-5">
                            <div class="font-semibold text-gray-900">
                    """)
                    .append(title)
                    .append("""
                            </div>
                            <div class="text-sm text-gray-500 mt-1">
                    """)
                    .append(company)
                    .append("""
                            </div>
                            <div class="text-xs text-gray-400 mt-1">
                    """)
                    .append(location)
                    .append(" · ")
                    .append(jobType)
                    .append("""
                            </div>
                        </td>
                        <td class="px-6 py-5 text-sm text-gray-600">
                    """)
                    .append(escapeHtml(appliedDate))
                    .append("""
                        </td>
                        <td class="px-6 py-5">
                            <span class="inline-flex items-center px-3 py-1
                                         rounded-full text-xs font-medium
                    """)
                    .append(" ")
                    .append(statusStyle)
                    .append("""
                            ">
                    """)
                    .append(statusLabel)
                    .append("""
                            </span>
                        </td>
                        <td class="px-6 py-5">
                            <a href="../job-details.html?id=
                    """)
                    .append(jobId)
                    .append("""
                            "
                               class="text-blue-600 hover:text-blue-800
                                      font-medium text-sm">
                                View Job
                            </a>
                        </td>
                    </tr>
                    """);
        }

        return rows.toString();
    }

    private static String getStatusStyle(String status) {

        if (status == null) {
            return "bg-gray-100 text-gray-700";
        }

        switch (status.toUpperCase()) {
            case "APPLIED":
                return "bg-blue-100 text-blue-700";

            case "UNDER_REVIEW":
                return "bg-yellow-100 text-yellow-800";

            case "SHORTLISTED":
                return "bg-green-100 text-green-700";

            case "REJECTED":
                return "bg-red-100 text-red-700";

            default:
                return "bg-gray-100 text-gray-700";
        }
    }

    private static String formatStatus(String status) {

        if (status == null || status.isBlank()) {
            return "Unknown";
        }

        switch (status.toUpperCase()) {
            case "APPLIED":
                return "Applied";

            case "UNDER_REVIEW":
                return "Under Review";

            case "SHORTLISTED":
                return "Shortlisted";

            case "REJECTED":
                return "Rejected";

            default:
                return status.replace("_", " ");
        }
    }

    private static String formatJobType(String jobType) {

        if (jobType == null || jobType.isBlank()) {
            return "Not specified";
        }

        switch (jobType.toUpperCase()) {
            case "FULL_TIME":
                return "Full-time";

            case "PART_TIME":
                return "Part-time";

            case "INTERNSHIP":
                return "Internship";

            case "CONTRACT":
                return "Contract";

            default:
                return jobType.replace("_", " ");
        }
    }

    private static Timestamp getAppliedAt(Map<String, Object> application) {
        Object value = application.get("appliedAt");

        if (value instanceof Timestamp) {
            return (Timestamp) value;
        }

        return null;
    }

    private static String value(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }

    private static String getInitials(String name) {

        if (name == null || name.isBlank()) {
            return "C";
        }

        String[] parts = name.trim().split("\\s+");

        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }

        return (parts[0].substring(0, 1)
                + parts[parts.length - 1].substring(0, 1))
                .toUpperCase();
    }

    private static String selected(boolean condition) {
        return condition ? "selected" : "";
    }

    private static String escapeHtml(String text) {

        if (text == null) {
            return "";
        }

        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static Map<String, String> parseQuery(String query) {

        Map<String, String> params = new HashMap<>();

        if (query == null || query.isBlank()) {
            return params;
        }

        for (String pair : query.split("&")) {

            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0],
                    StandardCharsets.UTF_8
            );

            String value = parts.length > 1
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8)
                    : "";

            params.put(key, value);
        }

        return params;
    }

    private static String getSessionId(HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {

            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2
                    && parts[0].equals("SESSION_ID")) {
                return parts[1];
            }
        }

        return null;
    }

    private static void redirect(
            HttpExchange exchange,
            String location) throws IOException {

        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String message) throws IOException {

        byte[] response = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response);
        }
    }
}