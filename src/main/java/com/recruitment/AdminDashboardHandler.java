package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Map;

public class AdminDashboardHandler implements HttpHandler {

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

            // ==========================================
            // GET DASHBOARD DATA
            // ==========================================

            Map<String, Object> stats =
                    UserDAO.getAdminDashboardStats();

            List<Map<String, Object>> recentJobs =
                    JobDAO.getRecentJobsForAdmin();


            // ==========================================
            // LOAD HTML
            // ==========================================

            String html = loadTemplate(
                    "/pages/admin/dashboard.html"
            );


            // ==========================================
            // ADMIN INFORMATION
            // ==========================================

            String adminName =
                    UserDAO.getUserFullName(
                            session.getEmail()
                    );

            if (adminName == null || adminName.isBlank()) {
                adminName = "Administrator";
            }

            String adminInitials =
                    getInitials(adminName);

            html = html.replace(
                    "{{ADMIN_NAME}}",
                    escapeHtml(adminName)
            );

            html = html.replace(
                    "{{ADMIN_INITIALS}}",
                    escapeHtml(adminInitials)
            );


            // ==========================================
            // DASHBOARD STATISTICS
            // ==========================================

            html = html.replace(
                    "{{TOTAL_CANDIDATES}}",
                    value(stats, "totalCandidates")
            );

            html = html.replace(
                    "{{TOTAL_RECRUITERS}}",
                    value(stats, "totalRecruiters")
            );

            html = html.replace(
                    "{{TOTAL_JOBS}}",
                    value(stats, "totalJobs")
            );

            html = html.replace(
                    "{{TOTAL_APPLICATIONS}}",
                    value(stats, "totalApplications")
            );

            html = html.replace(
                    "{{PENDING_JOBS}}",
                    value(stats, "pendingJobs")
            );

            html = html.replace(
                    "{{PENDING_RECRUITERS}}",
                    value(stats, "pendingRecruiters")
            );

            html = html.replace(
                    "{{REPORTED_JOBS}}",
                    value(stats, "reportedJobs")
            );


            // ==========================================
            // RECENT JOB POSTINGS
            // ==========================================

            html = html.replace(
                    "{{RECENT_JOB_ROWS}}",
                    generateRecentJobRows(recentJobs)
            );


            // ==========================================
            // SEND RESPONSE
            // ==========================================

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


    // ==================================================
    // GENERATE RECENT JOB ROWS
    // ==================================================

    private String generateRecentJobRows(
            List<Map<String, Object>> jobs) {

        StringBuilder rows =
                new StringBuilder();

        if (jobs == null || jobs.isEmpty()) {

            rows.append("""
                <tr>
                    <td colspan="6"
                        class="px-6 py-8 text-center text-gray-400">
                        No job postings found.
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

            String postedAt =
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
                    .append(escapeHtml(location))
                    .append("""
                        </p>

                    </td>

                    <td class="px-6 py-4">
                """)
                    .append(escapeHtml(company))
                    .append("""
                    </td>

                    <td class="px-6 py-4 text-muted">
                """)
                    .append(escapeHtml(postedAt))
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

                    <td class="px-6 py-4">

                        <a href="/admin/jobs.html?id=
                """)
                    .append(escapeHtml(jobId))
                    .append("""
                        "
                        class="text-brand font-semibold
                               hover:underline">

                            Review

                        </a>

                    </td>

                </tr>
                """);
        }

        return rows.toString();
    }


    // ==================================================
    // STATUS CLASS
    // ==================================================

    private String getStatusClass(String status) {

        if (status == null) {
            return "bg-gray-50 text-gray-700";
        }

        if ("OPEN".equalsIgnoreCase(status)) {

            return "bg-green-50 text-green-700";

        } else if ("DRAFT".equalsIgnoreCase(status)) {

            return "bg-yellow-50 text-yellow-700";

        } else if ("CLOSED".equalsIgnoreCase(status)) {

            return "bg-red-50 text-red-700";

        }

        return "bg-gray-50 text-gray-700";
    }


    // ==================================================
    // FORMAT STATUS
    // ==================================================

    private String formatStatus(String status) {

        if (status == null || status.isBlank()) {
            return "Unknown";
        }

        return status.substring(0, 1).toUpperCase()
                + status.substring(1).toLowerCase();
    }


    // ==================================================
    // FORMAT DATE
    // ==================================================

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


    // ==================================================
    // LOAD HTML TEMPLATE
    // ==================================================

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


    // ==================================================
    // GET SESSION
    // ==================================================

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


    // ==================================================
    // GET VALUE
    // ==================================================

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


    // ==================================================
    // GET INITIALS
    // ==================================================

    private String getInitials(
            String name) {

        if (name == null ||
                name.isBlank()) {

            return "AD";
        }

        String[] parts =
                name.trim()
                        .split("\\s+");

        if (parts.length == 1) {

            return parts[0]
                    .substring(
                            0,
                            Math.min(
                                    2,
                                    parts[0].length()
                            )
                    )
                    .toUpperCase();
        }

        return (
                parts[0].charAt(0)
                        + ""
                        + parts[parts.length - 1]
                        .charAt(0)
        ).toUpperCase();
    }


    // ==================================================
    // HTML ESCAPE
    // ==================================================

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


    // ==================================================
    // REDIRECT
    // ==================================================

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


    // ==================================================
    // SEND RESPONSE
    // ==================================================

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