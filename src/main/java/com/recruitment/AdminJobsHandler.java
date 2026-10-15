package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

public class AdminJobsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        SessionManager.UserSession session =
                getSession(exchange);

        if (session == null ||
                !"ADMIN".equalsIgnoreCase(session.getRole())) {

            redirect(exchange, "/login.html");
            return;
        }

        try {

            /*
             * Read filter parameters from URL
             *
             * Example:
             * /admin/jobs.html?keyword=java&status=OPEN&jobType=FULL_TIME
             */
            Map<String, String> params =
                    parseQuery(exchange.getRequestURI().getRawQuery());

            String keyword =
                    params.getOrDefault("search", "").trim();

            String status =
                    params.getOrDefault("status", "").trim();

            String jobType =
                    params.getOrDefault("jobType", "").trim();


            /*
             * Get dashboard statistics
             */
            Map<String, Object> stats =
                    JobDAO.getAdminJobStats();


            /*
             * Get all jobs
             *
             * Filtering will be connected to JobDAO
             * in the next step.
             */
            List<Map<String, Object>> jobs =
                    JobDAO.getFilteredJobsForAdmin(
                            keyword,
                            status,
                            jobType
                    );


            String html =
                    loadTemplate("/pages/admin/jobs.html");


            html = html.replace(
                    "{{ADMIN_NAME}}",
                    getAdminName(session)
            );

            html = html.replace(
                    "{{ADMIN_INITIALS}}",
                    getAdminInitials(session)
            );


            html = html.replace(
                    "{{TOTAL_JOBS}}",
                    value(stats, "totalJobs")
            );

            html = html.replace(
                    "{{PUBLISHED_JOBS}}",
                    value(stats, "publishedJobs")
            );

            html = html.replace(
                    "{{PENDING_JOBS}}",
                    value(stats, "pendingJobs")
            );

            html = html.replace(
                    "{{REJECTED_JOBS}}",
                    value(stats, "rejectedJobs")
            );


            /*
             * Keep filter values in the page
             */
            html = html.replace(
                    "{{KEYWORD}}",
                    escapeHtml(keyword)
            );

            html = html.replace(
                    "{{SELECTED_STATUS}}",
                    escapeHtml(status)
            );

            html = html.replace(
                    "{{SELECTED_JOB_TYPE}}",
                    escapeHtml(jobType)
            );


            html = html.replace(
                    "{{JOB_ROWS}}",
                    generateJobRows(jobs)
            );


            byte[] response =
                    html.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set(
                    "Content-Type",
                    "text/html; charset=UTF-8"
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
                    "Internal Server Error"
            );
        }
    }


    private String generateJobRows(
            List<Map<String, Object>> jobs) {

        StringBuilder rows =
                new StringBuilder();

        if (jobs == null || jobs.isEmpty()) {

            rows.append("""
                <tr>
                    <td colspan="6"
                        class="px-6 py-8 text-center text-gray-400">

                        No job listings found.

                    </td>
                </tr>
                """);

            return rows.toString();
        }

        for (Map<String, Object> job : jobs) {

            String jobId =
                    value(job, "jobId");

            String title =
                    value(job, "title");

            String company =
                    value(job, "companyName");

            String location =
                    value(job, "location");

            String jobType =
                    value(job, "jobType");

            String experience =
                    value(job, "experienceLevel");

            String postedDate =
                    formatDate(job.get("postedAt"));

            String applicants =
                    value(job, "applicantCount");

            String status =
                    value(job, "status");

            String statusClass =
                    getStatusClass(status);

            String statusLabel =
                    formatStatus(status);


            rows.append("""
                <tr class="hover:bg-gray-50">

                    <td class="px-6 py-4">

                        <p class="font-semibold">
                """)
                    .append(escapeHtml(title))
                    .append("""
                        </p>

                        <p class="text-xs text-muted mt-1">
                """)
                    .append(escapeHtml(jobType))
                    .append(" · ")
                    .append(escapeHtml(experience))
                    .append("""
                        </p>

                        <p class="text-xs text-muted mt-1">
                            Job ID:
                """)
                    .append(escapeHtml(jobId))
                    .append("""
                        </p>

                    </td>


                    <td class="px-6 py-4 font-medium">
                """)
                    .append(escapeHtml(company))
                    .append("""
                    </td>


                    <td class="px-6 py-4 text-gray-600">
                """)
                    .append(escapeHtml(location))
                    .append("""
                    </td>


                    <td class="px-6 py-4 text-gray-600">
                """)
                    .append(escapeHtml(postedDate))
                    .append("""
                    </td>


                    <td class="px-6 py-4">
                """)
                    .append(escapeHtml(applicants))
                    .append("""
                    </td>


                    <td class="px-6 py-4">

                        <span class="
                """)
                    .append(statusClass)
                    .append("""
                            px-3 py-1 rounded-full
                            text-xs font-semibold">

                """)
                    .append(escapeHtml(statusLabel))
                    .append("""
                        </span>

                    </td>

                </tr>
                """);
        }

        return rows.toString();
    }


    private String getStatusClass(String status) {

        if (status == null) {
            return "bg-gray-100 text-gray-600";
        }

        if ("OPEN".equalsIgnoreCase(status)) {

            return "bg-green-50 text-green-700";

        } else if ("DRAFT".equalsIgnoreCase(status)) {

            return "bg-yellow-50 text-yellow-700";

        } else if ("CLOSED".equalsIgnoreCase(status)) {

            return "bg-gray-100 text-gray-600";
        }

        return "bg-red-50 text-red-700";
    }


    private String formatStatus(String status) {

        if (status == null || status.isBlank()) {
            return "Unknown";
        }

        if ("OPEN".equalsIgnoreCase(status)) {
            return "Published";
        }

        if ("DRAFT".equalsIgnoreCase(status)) {
            return "Pending Review";
        }

        if ("CLOSED".equalsIgnoreCase(status)) {
            return "Closed";
        }

        return status.substring(0, 1).toUpperCase()
                + status.substring(1).toLowerCase();
    }


    private String formatDate(Object dateValue) {

        if (dateValue == null) {
            return "";
        }

        if (dateValue instanceof Timestamp timestamp) {

            return new SimpleDateFormat(
                    "MMM dd, yyyy"
            ).format(timestamp);
        }

        return String.valueOf(dateValue);
    }


    /*
     * Parse URL query parameters.
     *
     * Example:
     * keyword=java&status=OPEN&jobType=FULL_TIME
     */
    private Map<String, String> parseQuery(String query) {

        Map<String, String> params =
                new java.util.HashMap<>();

        if (query == null || query.isBlank()) {
            return params;
        }

        String[] pairs =
                query.split("&");

        for (String pair : pairs) {

            String[] keyValue =
                    pair.split("=", 2);

            String key =
                    URLDecoder.decode(
                            keyValue[0],
                            StandardCharsets.UTF_8
                    );

            String value = "";

            if (keyValue.length > 1) {

                value =
                        URLDecoder.decode(
                                keyValue[1],
                                StandardCharsets.UTF_8
                        );
            }

            params.put(key, value);
        }

        return params;
    }


    private String getAdminName(
            SessionManager.UserSession session) {

        try {

            String name =
                    UserDAO.getUserFullName(
                            session.getEmail()
                    );

            if (name != null && !name.isBlank()) {
                return name;
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        return "Admin";
    }


    private String getAdminInitials(
            SessionManager.UserSession session) {

        String name =
                getAdminName(session);

        if (name == null || name.isBlank()) {
            return "AD";
        }

        String[] parts =
                name.trim().split("\\s+");

        if (parts.length == 1) {

            return parts[0]
                    .substring(
                            0,
                            Math.min(2, parts[0].length())
                    )
                    .toUpperCase();
        }

        return (
                parts[0].substring(0, 1)
                        + parts[parts.length - 1]
                        .substring(0, 1)
        ).toUpperCase();
    }


    private String loadTemplate(
            String resourcePath)
            throws IOException {

        try (InputStream inputStream =
                     getClass()
                             .getResourceAsStream(resourcePath)) {

            if (inputStream == null) {

                throw new IOException(
                        "Template not found: "
                                + resourcePath
                );
            }

            return new String(
                    inputStream.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }


    private SessionManager.UserSession getSession(
            HttpExchange exchange) {

        String cookie =
                exchange.getRequestHeaders()
                        .getFirst("Cookie");

        if (cookie == null || cookie.isBlank()) {
            return null;
        }

        String sessionId = null;

        String[] cookies =
                cookie.split(";");

        for (String c : cookies) {

            String trimmed =
                    c.trim();

            if (trimmed.startsWith("SESSION_ID=")) {

                sessionId =
                        trimmed.substring(
                                "SESSION_ID=".length()
                        );

                break;
            }
        }

        if (sessionId == null ||
                sessionId.isBlank()) {

            return null;
        }

        return SessionManager.getSession(
                sessionId
        );
    }


    private String value(
            Map<String, Object> map,
            String key) {

        Object value =
                map.get(key);

        if (value == null) {
            return "";
        }

        return String.valueOf(value);
    }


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


    private void redirect(
            HttpExchange exchange,
            String location)
            throws IOException {

        exchange.getResponseHeaders()
                .set("Location", location);

        exchange.sendResponseHeaders(
                302,
                -1
        );

        exchange.close();
    }


    private void sendResponse(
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