package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class RecruiterJobsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        // Verify that the user is logged in as a recruiter.
        String sessionId = getSessionId(exchange);

        SessionManager.UserSession session =
                SessionManager.getSession(sessionId);

        if (session == null) {
            redirect(exchange, "/login.html");
            return;
        }

        if (!"RECRUITER".equalsIgnoreCase(session.getRole())) {
            sendResponse(exchange, 403, "Access denied");
            return;
        }

        try {

            // ---------------------------------------------
            // READ SEARCH AND FILTER VALUES
            // ---------------------------------------------

            Map<String, String> parameters =
                    parseQuery(exchange.getRequestURI());

            String search =
                    parameters.getOrDefault("search", "").trim();

            String status =
                    parameters.getOrDefault("status", "").trim();

            String jobType =
                    parameters.getOrDefault("jobType", "").trim();

            // ---------------------------------------------
            // GET JOBS FOR LOGGED-IN RECRUITER
            // ---------------------------------------------

            List<Job> jobs =
                    JobDAO.getJobsByRecruiter(session.getEmail());

            // ---------------------------------------------
            // APPLY SEARCH AND FILTERS
            // ---------------------------------------------

            jobs.removeIf(job -> {

                boolean matchesSearch =
                        search.isEmpty()
                                || containsIgnoreCase(
                                job.getTitle(),
                                search)
                                || containsIgnoreCase(
                                job.getCompanyName(),
                                search)
                                || containsIgnoreCase(
                                job.getLocation(),
                                search);

                boolean matchesStatus =
                        status.isEmpty()
                                || matchesJobStatus(
                                job.getStatus(),
                                status);

                boolean matchesType =
                        jobType.isEmpty()
                                || matchesJobType(
                                job.getJobType(),
                                jobType);

                return !(matchesSearch
                        && matchesStatus
                        && matchesType);
            });

            // ---------------------------------------------
            // SUMMARY CARD VALUES
            // ---------------------------------------------

            int totalJobs =
                    JobDAO.getTotalJobs(
                            session.getEmail());

            int activeJobs =
                    JobDAO.getJobsByStatus(
                            session.getEmail(),
                            "OPEN");

            int closedJobs =
                    JobDAO.getJobsByStatus(
                            session.getEmail(),
                            "CLOSED");

            int totalApplicants =
                    JobDAO.getTotalApplicants(
                            session.getEmail());

            // ---------------------------------------------
            // LOAD HTML TEMPLATE
            // ---------------------------------------------

            String html = loadHtmlTemplate();

            // ---------------------------------------------
            // REPLACE SUMMARY PLACEHOLDERS
            // ---------------------------------------------

            html = html.replace(
                    "{{TOTAL_JOBS}}",
                    String.valueOf(totalJobs));

            html = html.replace(
                    "{{ACTIVE_JOBS}}",
                    String.valueOf(activeJobs));

            html = html.replace(
                    "{{CLOSED_JOBS}}",
                    String.valueOf(closedJobs));

            html = html.replace(
                    "{{TOTAL_APPLICANTS}}",
                    String.valueOf(totalApplicants));

            // ---------------------------------------------
            // PRESERVE SEARCH/FILTER VALUES
            // ---------------------------------------------

            html = html.replace(
                    "{{SEARCH_VALUE}}",
                    escapeHtml(search));

            html = html.replace(
                    "{{STATUS_ALL_SELECTED}}",
                    status.isEmpty()
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{STATUS_ACTIVE_SELECTED}}",
                    status.equalsIgnoreCase("active")
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{STATUS_CLOSED_SELECTED}}",
                    status.equalsIgnoreCase("closed")
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{STATUS_DRAFT_SELECTED}}",
                    status.equalsIgnoreCase("draft")
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{TYPE_ALL_SELECTED}}",
                    jobType.isEmpty()
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{TYPE_FULL_TIME_SELECTED}}",
                    jobType.equalsIgnoreCase("full-time")
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{TYPE_PART_TIME_SELECTED}}",
                    jobType.equalsIgnoreCase("part-time")
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{TYPE_INTERNSHIP_SELECTED}}",
                    jobType.equalsIgnoreCase("internship")
                            ? "selected"
                            : "");

            html = html.replace(
                    "{{TYPE_CONTRACT_SELECTED}}",
                    jobType.equalsIgnoreCase("contract")
                            ? "selected"
                            : "");

            // ---------------------------------------------
            // GENERATE JOB TABLE ROWS
            // ---------------------------------------------

            StringBuilder rows =
                    new StringBuilder();

            for (Job job : jobs) {
                rows.append(createJobRow(job));
            }

            if (jobs.isEmpty()) {

                rows.append("""
                    <tr>
                        <td colspan="6"
                            class="px-6 py-12 text-center">

                            <h3 class="text-lg font-semibold text-gray-700">
                                No jobs found
                            </h3>

                            <p class="text-sm text-gray-500 mt-2">
                                Try changing your search or filters,
                                or post a new job.
                            </p>

                        </td>
                    </tr>
                    """);
            }

            html = html.replace(
                    "{{JOB_ROWS}}",
                    rows.toString());

            // ---------------------------------------------
            // SHOWING TEXT
            // ---------------------------------------------

            String showingText =
                    jobs.size() == 1
                            ? "Showing 1 job"
                            : "Showing "
                            + jobs.size()
                            + " jobs";

            html = html.replace(
                    "{{SHOWING_JOBS}}",
                    showingText);

            html = html.replace(
                    "{{PAGINATION_INFO}}",
                    "Showing "
                            + jobs.size()
                            + " of "
                            + jobs.size()
                            + " jobs");

            // Pagination will be implemented later.
            html = html.replace(
                    "{{PAGINATION_BUTTONS}}",
                    "");

            // ---------------------------------------------
            // SEND HTML
            // ---------------------------------------------

            sendHtml(
                    exchange,
                    200,
                    html);

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "A database error occurred while loading your jobs.");

        } catch (Exception e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "An unexpected error occurred while loading your jobs.");
        }
    }

    // =====================================================
    // LOAD HTML TEMPLATE
    // =====================================================

    private String loadHtmlTemplate()
            throws IOException {

        try (var inputStream =
                     getClass().getResourceAsStream(
                             "/pages/recruiter/jobs.html")) {

            if (inputStream == null) {

                throw new IOException(
                        "Recruiter jobs HTML template not found.");
            }

            return new String(
                    inputStream.readAllBytes(),
                    StandardCharsets.UTF_8);
        }
    }

    // =====================================================
    // CREATE JOB ROW
    // =====================================================

    private String createJobRow(Job job) {

        String status =
                job.getStatus() == null
                        ? ""
                        : job.getStatus()
                        .toUpperCase(Locale.ROOT);

        String statusLabel;
        String statusClasses;

        switch (status) {

            case "OPEN" -> {

                statusLabel = "Active";
                statusClasses =
                        "bg-green-100 text-green-700";
            }

            case "CLOSED" -> {

                statusLabel = "Closed";
                statusClasses =
                        "bg-gray-100 text-gray-600";
            }

            case "DRAFT" -> {

                statusLabel = "Draft";
                statusClasses =
                        "bg-yellow-100 text-yellow-700";
            }

            default -> {

                statusLabel =
                        escapeHtml(status);

                statusClasses =
                        "bg-gray-100 text-gray-600";
            }
        }

        String postedDate =
                job.getPostedAt() == null
                        ? "—"
                        : job.getPostedAt()
                        .toLocalDate()
                        .format(
                                DateTimeFormatter.ofPattern(
                                        "dd MMM yyyy"));

        String deadline =
                job.getApplicationDeadline() == null
                        ? "—"
                        : job.getApplicationDeadline()
                        .format(
                                DateTimeFormatter.ofPattern(
                                        "dd MMM yyyy"));

        String salary =
                formatSalary(job);

        /*
         * IMPORTANT:
         *
         * Applicants link now sends the JOB TITLE:
         *
         * /recruiter/applicants.html?job=Java%20Developer
         *
         * This matches RecruiterApplicantsHandler.
         */

        return """
            <tr class="hover:bg-gray-50">

                <td class="px-6 py-5">

                    <h3 class="font-semibold text-gray-800">
                        %s
                    </h3>

                    <p class="text-xs text-muted mt-1">
                        %s · %s
                    </p>

                    <p class="text-xs text-muted mt-1">
                        %s
                    </p>

                </td>

                <td class="px-6 py-5">

                    <span class="font-semibold text-gray-800">
                        %d
                    </span>

                </td>

                <td class="px-6 py-5 text-gray-600">
                    %s
                </td>

                <td class="px-6 py-5 text-gray-600">
                    %s
                </td>

                <td class="px-6 py-5">

                    <span class="px-3 py-1 rounded-full %s
                                 text-xs font-semibold">
                        %s
                    </span>

                </td>

                <td class="px-6 py-5">

                    <div class="flex items-center gap-3">

                        <a href="/recruiter/applicants.html?job=%s"
                           class="text-brand hover:underline font-semibold">
                            Applicants
                        </a>

                        <a href="/recruiter/post-job.html?id=%d"
                           class="text-gray-600 hover:text-brand font-semibold">
                            Edit
                        </a>

                    </div>

                </td>

            </tr>
            """.formatted(

                escapeHtml(
                        job.getTitle()),

                escapeHtml(
                        job.getLocation()),

                escapeHtml(
                        formatJobType(
                                job.getJobType())),

                escapeHtml(
                        salary),

                job.getApplicantsCount(),

                escapeHtml(
                        postedDate),

                escapeHtml(
                        deadline),

                statusClasses,

                statusLabel,

                escapeHtml(
                        job.getTitle()),

                job.getJobId()
        );
    }

    // =====================================================
    // FORMAT SALARY
    // =====================================================

    private String formatSalary(Job job) {

        BigDecimal min =
                job.getSalaryMin();

        BigDecimal max =
                job.getSalaryMax();

        if (min == null && max == null) {

            return "Salary not specified";
        }

        String currency =
                job.getSalaryCurrency() == null
                        ? ""
                        : job.getSalaryCurrency()
                        .toUpperCase(Locale.ROOT);

        String minText =
                min == null
                        ? ""
                        : min.stripTrailingZeros()
                        .toPlainString();

        String maxText =
                max == null
                        ? ""
                        : max.stripTrailingZeros()
                        .toPlainString();

        if (min != null && max != null) {

            return currency
                    + " "
                    + minText
                    + " – "
                    + maxText;
        }

        if (min != null) {

            return currency
                    + " "
                    + minText
                    + "+";
        }

        return "Up to "
                + currency
                + " "
                + maxText;
    }

    // =====================================================
    // FORMAT JOB TYPE
    // =====================================================

    private String formatJobType(
            String jobType) {

        if (jobType == null) {
            return "";
        }

        return switch (
                jobType.toUpperCase(
                        Locale.ROOT)) {

            case "FULL_TIME" ->
                    "Full-time";

            case "PART_TIME" ->
                    "Part-time";

            case "INTERNSHIP" ->
                    "Internship";

            case "CONTRACT" ->
                    "Contract";

            default ->
                    jobType;
        };
    }

    // =====================================================
    // MATCH JOB STATUS
    // =====================================================

    private boolean matchesJobStatus(
            String databaseStatus,
            String filterStatus) {

        if (databaseStatus == null) {
            return false;
        }

        return switch (
                filterStatus.toLowerCase(
                        Locale.ROOT)) {

            case "active" ->
                    databaseStatus
                            .equalsIgnoreCase("OPEN");

            case "closed" ->
                    databaseStatus
                            .equalsIgnoreCase("CLOSED");

            case "draft" ->
                    databaseStatus
                            .equalsIgnoreCase("DRAFT");

            default ->
                    true;
        };
    }

    // =====================================================
    // MATCH JOB TYPE
    // =====================================================

    private boolean matchesJobType(
            String databaseType,
            String filterType) {

        if (databaseType == null) {
            return false;
        }

        return switch (
                filterType.toLowerCase(
                        Locale.ROOT)) {

            case "full-time" ->
                    databaseType
                            .equalsIgnoreCase(
                                    "FULL_TIME");

            case "part-time" ->
                    databaseType
                            .equalsIgnoreCase(
                                    "PART_TIME");

            case "internship" ->
                    databaseType
                            .equalsIgnoreCase(
                                    "INTERNSHIP");

            case "contract" ->
                    databaseType
                            .equalsIgnoreCase(
                                    "CONTRACT");

            default ->
                    true;
        };
    }

    // =====================================================
    // SEARCH
    // =====================================================

    private boolean containsIgnoreCase(
            String value,
            String search) {

        return value != null
                && value
                .toLowerCase(Locale.ROOT)
                .contains(
                        search.toLowerCase(
                                Locale.ROOT));
    }

    // =====================================================
    // PARSE QUERY
    // =====================================================

    private Map<String, String> parseQuery(
            URI uri) {

        Map<String, String> parameters =
                new HashMap<>();

        String query =
                uri.getRawQuery();

        if (query == null
                || query.isBlank()) {

            return parameters;
        }

        for (String pair :
                query.split("&")) {

            String[] parts =
                    pair.split("=", 2);

            String key =
                    URLDecoder.decode(
                            parts[0],
                            StandardCharsets.UTF_8);

            String value =
                    parts.length > 1
                            ? URLDecoder.decode(
                            parts[1],
                            StandardCharsets.UTF_8)
                            : "";

            parameters.put(
                    key,
                    value);
        }

        return parameters;
    }

    // =====================================================
    // ESCAPE HTML
    // =====================================================

    private String escapeHtml(
            String value) {

        if (value == null) {
            return "";
        }

        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    // =====================================================
    // GET SESSION ID
    // =====================================================

    private String getSessionId(
            HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders()
                        .getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie :
                cookieHeader.split(";")) {

            String trimmedCookie =
                    cookie.trim();

            if (trimmedCookie.startsWith(
                    "SESSION_ID=")) {

                return trimmedCookie.substring(
                        "SESSION_ID=".length());
            }
        }

        return null;
    }

    // =====================================================
    // REDIRECT
    // =====================================================

    private void redirect(
            HttpExchange exchange,
            String location)
            throws IOException {

        exchange.getResponseHeaders()
                .set("Location", location);

        exchange.sendResponseHeaders(
                303,
                -1);

        exchange.close();
    }

    // =====================================================
    // SEND HTML
    // =====================================================

    private void sendHtml(
            HttpExchange exchange,
            int statusCode,
            String html)
            throws IOException {

        byte[] response =
                html.getBytes(
                        StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set(
                        "Content-Type",
                        "text/html; charset=UTF-8");

        exchange.sendResponseHeaders(
                statusCode,
                response.length);

        try (OutputStream outputStream =
                     exchange.getResponseBody()) {

            outputStream.write(response);
        }
    }

    // =====================================================
    // SEND RESPONSE
    // =====================================================

    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String message)
            throws IOException {

        byte[] response =
                message.getBytes(
                        StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set(
                        "Content-Type",
                        "text/plain; charset=UTF-8");

        exchange.sendResponseHeaders(
                statusCode,
                response.length);

        try (OutputStream outputStream =
                     exchange.getResponseBody()) {

            outputStream.write(response);
        }
    }
}