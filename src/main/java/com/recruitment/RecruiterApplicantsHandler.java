package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RecruiterApplicantsHandler implements HttpHandler {

    private static final Path TEMPLATE_PATH = Path.of(
            "src/main/resources/pages/recruiter/applicants.html"
    );

    private static final int PAGE_SIZE = 10;

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        String sessionId = getSessionId(exchange);

        SessionManager.UserSession session =
                SessionManager.getSession(sessionId);

        if (session == null) {
            redirect(exchange, "/login.html");
            return;
        }

        if (!"RECRUITER".equalsIgnoreCase(session.getRole())) {
            sendResponse(exchange, 403, "Access Denied");
            return;
        }

        String recruiterEmail = session.getEmail();

        try {

            // ==================================================
            // GET ALL APPLICATIONS
            // ==================================================

            List<Map<String, Object>> allApplications =
                    ApplicationDAO.getApplicationsByRecruiter(
                            recruiterEmail
                    );

            // ==================================================
            // GET FILTER VALUES
            // ==================================================

            String search =
                    getQueryParameter(exchange, "search");

            String selectedJob =
                    getQueryParameter(exchange, "job");

            String selectedStatus =
                    getQueryParameter(exchange, "status");

            // ==================================================
            // GET PAGE NUMBER
            // ==================================================

            int currentPage = 1;

            String pageParameter =
                    getQueryParameter(exchange, "page");

            if (pageParameter != null
                    && !pageParameter.isBlank()) {

                try {
                    currentPage =
                            Integer.parseInt(pageParameter);
                } catch (NumberFormatException ignored) {
                    currentPage = 1;
                }
            }

            if (currentPage < 1) {
                currentPage = 1;
            }

            // ==================================================
            // FILTER APPLICATIONS
            // ==================================================

            List<Map<String, Object>> filteredApplications =
                    filterApplications(
                            allApplications,
                            search,
                            selectedJob,
                            selectedStatus
                    );

            // ==================================================
            // PAGINATION CALCULATION
            // ==================================================

            int filteredCount =
                    filteredApplications.size();

            int totalPages =
                    (int) Math.ceil(
                            (double) filteredCount / PAGE_SIZE
                    );

            if (totalPages == 0) {
                totalPages = 1;
            }

            if (currentPage > totalPages) {
                currentPage = totalPages;
            }

            int startIndex =
                    (currentPage - 1) * PAGE_SIZE;

            int endIndex =
                    Math.min(
                            startIndex + PAGE_SIZE,
                            filteredCount
                    );

            List<Map<String, Object>> pageApplications =
                    new ArrayList<>();

            if (startIndex < filteredCount) {

                pageApplications =
                        filteredApplications.subList(
                                startIndex,
                                endIndex
                        );
            }

            // ==================================================
            // READ HTML TEMPLATE
            // ==================================================

            String html =
                    Files.readString(
                            TEMPLATE_PATH,
                            StandardCharsets.UTF_8
                    );

            // ==================================================
            // OVERALL SUMMARY COUNTS
            // ==================================================

            int totalApplications =
                    allApplications.size();

            int newApplications = 0;
            int underReview = 0;
            int shortlisted = 0;

            for (Map<String, Object> application :
                    allApplications) {

                String status =
                        value(
                                application,
                                "status"
                        );

                if ("APPLIED".equalsIgnoreCase(status)) {

                    newApplications++;

                } else if ("UNDER_REVIEW".equalsIgnoreCase(status)) {

                    underReview++;

                } else if ("SHORTLISTED".equalsIgnoreCase(status)) {

                    shortlisted++;
                }
            }

            // ==================================================
            // SUMMARY
            // ==================================================

            html = html.replace(
                    "{{TOTAL_APPLICATIONS}}",
                    String.valueOf(totalApplications)
            );

            html = html.replace(
                    "{{NEW_APPLICATIONS}}",
                    String.valueOf(newApplications)
            );

            html = html.replace(
                    "{{UNDER_REVIEW_COUNT}}",
                    String.valueOf(underReview)
            );

            html = html.replace(
                    "{{SHORTLISTED_COUNT}}",
                    String.valueOf(shortlisted)
            );

            // ==================================================
            // JOB OPTIONS
            // ==================================================

            Set<String> jobTitles =
                    new HashSet<>();

            for (Map<String, Object> application :
                    allApplications) {

                String jobTitle =
                        value(
                                application,
                                "jobTitle"
                        );

                if (jobTitle != null
                        && !jobTitle.isBlank()) {

                    jobTitles.add(jobTitle);
                }
            }

            StringBuilder jobOptions =
                    new StringBuilder();

            jobOptions.append(
                    "<option value=\"\">All Jobs</option>"
            );

            jobTitles.stream()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(jobTitle -> {

                        jobOptions
                                .append("<option value=\"")
                                .append(escapeHtml(jobTitle))
                                .append("\"");

                        if (jobTitle.equalsIgnoreCase(
                                selectedJob)) {

                            jobOptions.append(" selected");
                        }

                        jobOptions
                                .append(">")
                                .append(escapeHtml(jobTitle))
                                .append("</option>");
                    });

            html = html.replace(
                    "{{JOB_OPTIONS}}",
                    jobOptions.toString()
            );

            // ==================================================
            // SEARCH VALUE
            // ==================================================

            html = html.replace(
                    "{{SEARCH_VALUE}}",
                    escapeHtml(search)
            );

            // ==================================================
            // STATUS FILTER
            // ==================================================

            html = html.replace(
                    "{{APPLIED_SELECTED}}",
                    "APPLIED".equalsIgnoreCase(selectedStatus)
                            ? "selected"
                            : ""
            );

            html = html.replace(
                    "{{UNDER_REVIEW_SELECTED}}",
                    "UNDER_REVIEW".equalsIgnoreCase(selectedStatus)
                            ? "selected"
                            : ""
            );

            html = html.replace(
                    "{{SHORTLISTED_SELECTED}}",
                    "SHORTLISTED".equalsIgnoreCase(selectedStatus)
                            ? "selected"
                            : ""
            );

            html = html.replace(
                    "{{REJECTED_SELECTED}}",
                    "REJECTED".equalsIgnoreCase(selectedStatus)
                            ? "selected"
                            : ""
            );

            // ==================================================
            // APPLICANT ROWS
            // ==================================================

            html = html.replace(
                    "{{APPLICANT_ROWS}}",
                    generateApplicantRows(pageApplications)
            );

            // ==================================================
            // TABLE COUNT
            // ==================================================

            html = html.replace(
                    "{{APPLICATION_COUNT}}",
                    String.valueOf(filteredCount)
            );

            // ==================================================
            // APPLICATION RANGE
            // ==================================================

            String range;

            if (filteredCount == 0) {

                range = "0";

            } else {

                int displayStart =
                        startIndex + 1;

                int displayEnd =
                        endIndex;

                range =
                        displayStart
                                + "-"
                                + displayEnd;
            }

            html = html.replace(
                    "{{APPLICATION_RANGE}}",
                    range
            );

            html = html.replace(
                    "{{APPLICATION_TOTAL}}",
                    String.valueOf(filteredCount)
            );

            // ==================================================
            // PAGINATION
            // ==================================================

            html = html.replace(
                    "{{PAGINATION}}",
                    generatePagination(
                            currentPage,
                            totalPages,
                            search,
                            selectedJob,
                            selectedStatus
                    )
            );

            // ==================================================
            // SEND HTML
            // ==================================================

            exchange.getResponseHeaders().set(
                    "Content-Type",
                    "text/html; charset=UTF-8"
            );

            exchange.getResponseHeaders().set(
                    "Cache-Control",
                    "no-store"
            );

            byte[] response =
                    html.getBytes(
                            StandardCharsets.UTF_8
                    );

            exchange.sendResponseHeaders(
                    200,
                    response.length
            );

            try (OutputStream os =
                         exchange.getResponseBody()) {

                os.write(response);
            }

        } catch (Exception e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "Unable to load applicants."
            );
        }
    }

    // ==================================================
    // FILTER APPLICATIONS
    // ==================================================

    private static List<Map<String, Object>> filterApplications(
            List<Map<String, Object>> applications,
            String search,
            String selectedJob,
            String selectedStatus) {

        List<Map<String, Object>> filtered =
                new ArrayList<>();

        String searchValue =
                search == null
                        ? ""
                        : search.trim().toLowerCase();

        String jobValue =
                selectedJob == null
                        ? ""
                        : selectedJob.trim().toLowerCase();

        String statusValue =
                selectedStatus == null
                        ? ""
                        : selectedStatus.trim().toLowerCase();

        for (Map<String, Object> application :
                applications) {

            String candidateName =
                    value(
                            application,
                            "candidateName"
                    ).toLowerCase();

            String candidateEmail =
                    value(
                            application,
                            "candidateEmail"
                    ).toLowerCase();

            String jobTitle =
                    value(
                            application,
                            "jobTitle"
                    ).toLowerCase();

            String status =
                    value(
                            application,
                            "status"
                    ).toLowerCase();

            boolean matchesSearch =
                    searchValue.isEmpty()
                            || candidateName.contains(searchValue)
                            || candidateEmail.contains(searchValue)
                            || jobTitle.contains(searchValue);

            boolean matchesJob =
                    jobValue.isEmpty()
                            || jobTitle.equals(jobValue);

            boolean matchesStatus =
                    statusValue.isEmpty()
                            || status.equals(statusValue);

            if (matchesSearch
                    && matchesJob
                    && matchesStatus) {

                filtered.add(application);
            }
        }

        return filtered;
    }

    // ==================================================
    // GENERATE APPLICANT ROWS
    // ==================================================

    private static String generateApplicantRows(
            List<Map<String, Object>> applications) {

        if (applications.isEmpty()) {

            return """
                    <tr>
                        <td colspan="6"
                            class="px-6 py-12 text-center">

                            <h3 class="text-lg font-semibold text-gray-800">
                                No applications found
                            </h3>

                            <p class="text-sm text-gray-500 mt-2">
                                Candidates who apply to your jobs
                                will appear here.
                            </p>

                        </td>
                    </tr>
                    """;
        }

        StringBuilder rows =
                new StringBuilder();

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern(
                        "dd MMM yyyy"
                );

        for (Map<String, Object> application :
                applications) {

            String candidateName =
                    value(
                            application,
                            "candidateName"
                    );

            String candidateEmail =
                    value(
                            application,
                            "candidateEmail"
                    );

            String jobTitle =
                    value(
                            application,
                            "jobTitle"
                    );

            String status =
                    value(
                            application,
                            "status"
                    );

            String statusLabel =
                    formatStatus(status);

            String statusStyle =
                    getStatusStyle(status);

            String appliedDate = "—";

            Timestamp timestamp =
                    getAppliedAt(application);

            if (timestamp != null) {

                appliedDate =
                        timestamp
                                .toLocalDateTime()
                                .format(formatter);
            }

            String initials =
                    getInitials(candidateName);

            String applicationId =
                    value(
                            application,
                            "applicationId"
                    );

            rows.append("""
                    <tr class="hover:bg-gray-50">

                        <td class="px-6 py-5">

                            <div class="flex items-center gap-3">

                                <div class="w-11 h-11 rounded-full
                                            bg-blue-100 text-blue-700
                                            flex items-center
                                            justify-center font-bold">
                    """)
                    .append(escapeHtml(initials))
                    .append("""
                                </div>

                                <div>

                                    <h3 class="font-semibold text-gray-800">
                    """)
                    .append(escapeHtml(candidateName))
                    .append("""
                                    </h3>

                                    <p class="text-xs text-gray-500 mt-1">
                    """)
                    .append(escapeHtml(candidateEmail))
                    .append("""
                                    </p>

                                </div>

                            </div>

                        </td>

                        <td class="px-6 py-5 text-gray-700">
                    """)
                    .append(escapeHtml(jobTitle))
                    .append("""
                        </td>

                        <td class="px-6 py-5 text-gray-600">
                            Fresher
                        </td>

                        <td class="px-6 py-5 text-gray-600">
                    """)
                    .append(escapeHtml(appliedDate))
                    .append("""
                        </td>

                        <td class="px-6 py-5">

                            <span class="px-3 py-1 rounded-full
                                         text-xs font-semibold
                    """)
                    .append(" ")
                    .append(statusStyle)
                    .append("""
                            ">
                    """)
                    .append(escapeHtml(statusLabel))
                    .append("""
                            </span>

                        </td>

                        <td class="px-6 py-5">

                            <a href="/recruiter/applicant-review.html?id=
                    """)
                    .append(escapeHtml(applicationId))
                    .append("""
"
                               class="text-blue-600 hover:underline font-semibold">
                                Review
                            </a>

                        </td>

                    </tr>
                    """);
        }

        return rows.toString();
    }

    // ==================================================
    // GENERATE PAGINATION
    // ==================================================

    private static String generatePagination(
            int currentPage,
            int totalPages,
            String search,
            String selectedJob,
            String selectedStatus) {

        if (totalPages <= 1) {
            return "";
        }

        StringBuilder pagination =
                new StringBuilder();

        // Previous button
        if (currentPage > 1) {

            pagination.append(
                    createPageLink(
                            currentPage - 1,
                            "Previous",
                            search,
                            selectedJob,
                            selectedStatus
                    )
            );
        }

        // Page numbers
        for (int page = 1;
             page <= totalPages;
             page++) {

            if (page == currentPage) {

                pagination.append("""
                        <span class="px-3 py-2 rounded-lg
                                     bg-blue-600 text-white
                                     text-sm font-semibold">
                        """)
                        .append(page)
                        .append("""
                        </span>
                        """);

            } else {

                pagination.append(
                        createPageLink(
                                page,
                                String.valueOf(page),
                                search,
                                selectedJob,
                                selectedStatus
                        )
                );
            }
        }

        // Next button
        if (currentPage < totalPages) {

            pagination.append(
                    createPageLink(
                            currentPage + 1,
                            "Next",
                            search,
                            selectedJob,
                            selectedStatus
                    )
            );
        }

        return pagination.toString();
    }

    // ==================================================
    // CREATE PAGE LINK
    // ==================================================

    private static String createPageLink(
            int page,
            String label,
            String search,
            String selectedJob,
            String selectedStatus) {

        StringBuilder url =
                new StringBuilder(
                        "/recruiter/applicants.html?page="
                                + page
                );

        if (search != null
                && !search.isBlank()) {

            url.append("&search=")
                    .append(
                            encode(search)
                    );
        }

        if (selectedJob != null
                && !selectedJob.isBlank()) {

            url.append("&job=")
                    .append(
                            encode(selectedJob)
                    );
        }

        if (selectedStatus != null
                && !selectedStatus.isBlank()) {

            url.append("&status=")
                    .append(
                            encode(selectedStatus)
                    );
        }

        return """
                <a href="
                """
                + url
                + """
                "
                   class="px-3 py-2 rounded-lg
                          border border-gray-300
                          text-gray-700
                          text-sm font-semibold
                          hover:bg-gray-50">
                """
                + escapeHtml(label)
                + """
                </a>
                """;
    }

    // ==================================================
    // URL ENCODE
    // ==================================================

    private static String encode(String value) {

        try {

            return java.net.URLEncoder.encode(
                    value,
                    StandardCharsets.UTF_8
            );

        } catch (Exception e) {

            return value;
        }
    }

    // ==================================================
    // STATUS STYLE
    // ==================================================

    private static String getStatusStyle(
            String status) {

        if (status == null) {
            return "bg-gray-100 text-gray-700";
        }

        switch (status.toUpperCase()) {

            case "APPLIED":
                return "bg-blue-100 text-blue-700";

            case "UNDER_REVIEW":
                return "bg-yellow-100 text-yellow-700";

            case "SHORTLISTED":
                return "bg-green-100 text-green-700";

            case "REJECTED":
                return "bg-red-100 text-red-700";

            default:
                return "bg-gray-100 text-gray-700";
        }
    }

    // ==================================================
    // FORMAT STATUS
    // ==================================================

    private static String formatStatus(
            String status) {

        if (status == null
                || status.isBlank()) {

            return "Unknown";
        }

        switch (status.toUpperCase()) {

            case "APPLIED":
                return "New Application";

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

    // ==================================================
    // GET APPLIED DATE
    // ==================================================

    private static Timestamp getAppliedAt(
            Map<String, Object> application) {

        Object value =
                application.get("appliedAt");

        if (value instanceof Timestamp) {
            return (Timestamp) value;
        }

        return null;
    }

    // ==================================================
    // GET VALUE
    // ==================================================

    private static String value(
            Map<String, Object> map,
            String key) {

        Object value =
                map.get(key);

        return value == null
                ? ""
                : value.toString();
    }

    // ==================================================
    // GET INITIALS
    // ==================================================

    private static String getInitials(
            String name) {

        if (name == null
                || name.isBlank()) {

            return "C";
        }

        String[] parts =
                name.trim()
                        .split("\\s+");

        if (parts.length == 1) {

            return parts[0]
                    .substring(0, 1)
                    .toUpperCase();
        }

        return (
                parts[0].substring(0, 1)
                        + parts[parts.length - 1]
                        .substring(0, 1)
        ).toUpperCase();
    }

    // ==================================================
    // ESCAPE HTML
    // ==================================================

    private static String escapeHtml(
            String text) {

        if (text == null) {
            return "";
        }

        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    // ==================================================
    // GET QUERY PARAMETER
    // ==================================================

    private static String getQueryParameter(
            HttpExchange exchange,
            String parameterName) {

        String query =
                exchange.getRequestURI()
                        .getRawQuery();

        if (query == null
                || query.isBlank()) {

            return "";
        }

        for (String pair :
                query.split("&")) {

            String[] parts =
                    pair.split("=", 2);

            if (parts.length == 2
                    && parameterName.equals(parts[0])) {

                try {

                    return java.net.URLDecoder.decode(
                            parts[1],
                            StandardCharsets.UTF_8
                    );

                } catch (Exception ignored) {

                    return parts[1];
                }
            }
        }

        return "";
    }

    // ==================================================
    // GET SESSION ID
    // ==================================================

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
                    cookie.trim()
                            .split("=", 2);

            if (parts.length == 2
                    && parts[0].equals("SESSION_ID")) {

                return parts[1];
            }
        }

        return null;
    }

    // ==================================================
    // REDIRECT
    // ==================================================

    private static void redirect(
            HttpExchange exchange,
            String location)
            throws IOException {

        exchange.getResponseHeaders()
                .set(
                        "Location",
                        location
                );

        exchange.sendResponseHeaders(
                303,
                -1
        );

        exchange.close();
    }

    // ==================================================
    // SEND RESPONSE
    // ==================================================

    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String message)
            throws IOException {

        byte[] response =
                message.getBytes(
                        StandardCharsets.UTF_8
                );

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