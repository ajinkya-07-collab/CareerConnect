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
import java.util.List;
import java.util.Map;

public class RecruiterDashboardHandler implements HttpHandler {

    private static final Path TEMPLATE_PATH = Path.of(
            "src/main/resources/pages/recruiter/dashboard.html"
    );

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        // ==================================================
        // CHECK RECRUITER SESSION
        // ==================================================

        String sessionId = getSessionId(exchange);

        SessionManager.UserSession session =
                SessionManager.getSession(sessionId);

        if (session == null) {
            redirect(exchange, "/login.html");
            return;
        }

        // Only recruiter can access this dashboard
        if (!"RECRUITER".equalsIgnoreCase(session.getRole())) {
            sendResponse(exchange, 403, "Access Denied");
            return;
        }

        try {

            String recruiterEmail = session.getEmail();


            // ==================================================
            // RECRUITER DETAILS
            // ==================================================

            Map<String, Object> recruiter =
                    UserDAO.getRecruiterDetails(recruiterEmail);

            String recruiterName =
                    String.valueOf(
                            recruiter.getOrDefault(
                                    "fullName",
                                    "Recruiter"
                            )
                    );

            String recruiterInitials =
                    getInitials(recruiterName);


            // ==================================================
            // DASHBOARD STATISTICS
            // ==================================================

            Map<String, Object> stats =
                    JobDAO.getRecruiterDashboardStats(
                            recruiterEmail
                    );


            // ==================================================
            // RECENT JOBS
            // ==================================================

            List<Map<String, Object>> recentJobs =
                    JobDAO.getRecentJobsForRecruiter(
                            recruiterEmail
                    );


            // ==================================================
            // RECENT APPLICANT ACTIVITY
            // ==================================================

            List<Map<String, Object>> recentApplications =
                    ApplicationDAO.getRecentApplicationsByRecruiter(
                            recruiterEmail
                    );


            // ==================================================
            // READ DASHBOARD HTML
            // ==================================================

            String html = Files.readString(
                    TEMPLATE_PATH,
                    StandardCharsets.UTF_8
            );


            // ==================================================
            // REPLACE RECRUITER DETAILS
            // ==================================================

            html = html.replace(
                    "{{RECRUITER_NAME}}",
                    escapeHtml(recruiterName)
            );

            html = html.replace(
                    "{{RECRUITER_INITIALS}}",
                    escapeHtml(recruiterInitials)
            );


            // ==================================================
            // REPLACE DASHBOARD STATISTICS
            // ==================================================

            html = html.replace(
                    "{{ACTIVE_JOBS}}",
                    String.valueOf(
                            stats.getOrDefault(
                                    "activeJobs",
                                    0
                            )
                    )
            );

            html = html.replace(
                    "{{TOTAL_APPLICATIONS}}",
                    String.valueOf(
                            stats.getOrDefault(
                                    "totalApplications",
                                    0
                            )
                    )
            );

            html = html.replace(
                    "{{SHORTLISTED}}",
                    String.valueOf(
                            stats.getOrDefault(
                                    "shortlisted",
                                    0
                            )
                    )
            );

            html = html.replace(
                    "{{PENDING_REVIEW}}",
                    String.valueOf(
                            stats.getOrDefault(
                                    "pendingReview",
                                    0
                            )
                    )
            );


            // ==================================================
            // REPLACE RECENT JOB ROWS
            // ==================================================

            html = html.replace(
                    "{{RECENT_JOB_ROWS}}",
                    generateRecentJobRows(recentJobs)
            );


            // ==================================================
            // REPLACE RECENT APPLICANT ACTIVITY
            // ==================================================

            html = html.replace(
                    "{{RECENT_APPLICANT_ROWS}}",
                    generateRecentApplicantRows(
                            recentApplications
                    )
            );


            // ==================================================
            // SEND HTML RESPONSE
            // ==================================================

            byte[] response =
                    html.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set(
                    "Content-Type",
                    "text/html; charset=UTF-8"
            );

            exchange.getResponseHeaders().set(
                    "Cache-Control",
                    "no-store"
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
                    "Unable to load recruiter dashboard."
            );
        }
    }


    // ==================================================
    // GENERATE RECENT JOB ROWS
    // ==================================================

    private static String generateRecentJobRows(
            List<Map<String, Object>> jobs) {

        if (jobs.isEmpty()) {

            return """
                    <tr>
                        <td colspan="5"
                            class="px-6 py-10 text-center text-gray-500">
                            No jobs posted yet.
                        </td>
                    </tr>
                    """;
        }

        StringBuilder rows = new StringBuilder();

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern("dd MMM yyyy");

        for (Map<String, Object> job : jobs) {

            String title =
                    escapeHtml(
                            value(job, "title")
                    );

            String location =
                    escapeHtml(
                            value(job, "location")
                    );

            String jobType =
                    formatJobType(
                            value(job, "jobType")
                    );

            String status =
                    value(job, "status");

            String applicantCount =
                    value(job, "applicantCount");


            // ==================================================
            // POSTED DATE
            // ==================================================

            String postedDate = "—";

            Object date =
                    job.get("postedAt");

            if (date instanceof Timestamp timestamp) {

                postedDate =
                        timestamp
                                .toLocalDateTime()
                                .format(formatter);
            }


            // ==================================================
            // STATUS
            // ==================================================

            String statusStyle;
            String statusLabel;

            switch (status.toUpperCase()) {

                case "OPEN" -> {

                    statusStyle =
                            "bg-green-100 text-green-700";

                    statusLabel =
                            "Active";
                }

                case "CLOSED" -> {

                    statusStyle =
                            "bg-red-100 text-red-700";

                    statusLabel =
                            "Closed";
                }

                default -> {

                    statusStyle =
                            "bg-gray-100 text-gray-700";

                    statusLabel =
                            "Draft";
                }
            }


            // ==================================================
            // JOB ROW
            // ==================================================

            rows.append("""
                    <tr class="border-t border-gray-100">

                        <td class="px-6 py-5">

                            <p class="font-semibold text-gray-900">
                    """)
                    .append(title)
                    .append("""
                            </p>

                            <p class="text-sm text-gray-500">
                    """)
                    .append(location)
                    .append(" · ")
                    .append(escapeHtml(jobType))
                    .append("""
                            </p>

                        </td>


                        <td class="px-6 py-5 text-gray-700">
                    """)
                    .append(escapeHtml(applicantCount))
                    .append("""
                        </td>


                        <td class="px-6 py-5 text-gray-700">
                    """)
                    .append(escapeHtml(postedDate))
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
                    .append(statusLabel)
                    .append("""
                            </span>

                        </td>


                        <td class="px-6 py-5">

                            <a href="/recruiter/applicants.html?job=
                    """)
                    .append(
                            encode(
                                    value(job, "title")
                            )
                    )
                    .append("""
                            "
                               class="text-blue-600 hover:underline
                                      font-semibold">
                                View Applicants
                            </a>

                        </td>

                    </tr>
                    """);
        }

        return rows.toString();
    }


    // ==================================================
    // GENERATE RECENT APPLICANT ROWS
    // ==================================================

    private static String generateRecentApplicantRows(
            List<Map<String, Object>> applications) {

        if (applications.isEmpty()) {

            return """
                    <div class="p-8 text-center text-gray-500">
                        No applicant activity yet.
                    </div>
                    """;
        }

        StringBuilder rows =
                new StringBuilder();

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern("dd MMM yyyy");


        for (Map<String, Object> application :
                applications) {

            // ==================================================
            // APPLICATION DATA
            // ==================================================

            String applicationId =
                    value(
                            application,
                            "applicationId"
                    );

            String candidateName =
                    value(
                            application,
                            "candidateName"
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

            String initials =
                    getInitials(candidateName);


            // ==================================================
            // APPLICATION DATE
            // ==================================================

            String appliedDate = "—";

            Object date =
                    application.get("appliedAt");

            if (date instanceof Timestamp timestamp) {

                appliedDate =
                        timestamp
                                .toLocalDateTime()
                                .format(formatter);
            }


            // ==================================================
            // STATUS STYLE
            // ==================================================

            String statusStyle;
            String statusLabel;

            switch (status.toUpperCase()) {

                case "UNDER_REVIEW" -> {

                    statusStyle =
                            "bg-yellow-100 text-yellow-700";

                    statusLabel =
                            "Under Review";
                }

                case "SHORTLISTED" -> {

                    statusStyle =
                            "bg-green-100 text-green-700";

                    statusLabel =
                            "Shortlisted";
                }

                case "REJECTED" -> {

                    statusStyle =
                            "bg-red-100 text-red-700";

                    statusLabel =
                            "Rejected";
                }

                default -> {

                    statusStyle =
                            "bg-blue-100 text-blue-700";

                    statusLabel =
                            "New Application";
                }
            }


            // ==================================================
            // APPLICANT ROW
            // ==================================================

            rows.append("""
                    <div class="p-6 flex flex-col md:flex-row
                                md:items-center md:justify-between gap-4">

                        <div class="flex items-center gap-4">

                            <div class="w-12 h-12 rounded-full
                                        bg-blue-100 text-blue-700
                                        flex items-center
                                        justify-center font-bold">
                    """)
                    .append(
                            escapeHtml(initials)
                    )
                    .append("""
                            </div>


                            <div>

                                <h3 class="font-semibold text-gray-800">
                    """)
                    .append(
                            escapeHtml(candidateName)
                    )
                    .append("""
                                </h3>


                                <p class="text-sm text-muted mt-1">
                                    Applied for
                    """)
                    .append(" ")
                    .append(
                            escapeHtml(jobTitle)
                    )
                    .append("""
                                </p>


                                <p class="text-xs text-gray-400 mt-1">
                    """)
                    .append(
                            escapeHtml(appliedDate)
                    )
                    .append("""
                                </p>

                            </div>

                        </div>


                        <div class="flex items-center gap-3">

                            <span class="px-3 py-1 rounded-full
                                         text-xs font-semibold
                    """)
                    .append(" ")
                    .append(statusStyle)
                    .append("""
                            ">
                    """)
                    .append(statusLabel)
                    .append("""
                            </span>


                            <a href="/recruiter/applicant-review.html?id=
                    """)
                    .append(
                            encode(applicationId)
                    )
                    .append("""
                            "
                               class="px-4 py-2 rounded-lg border
                                      border-gray-200 text-sm
                                      font-semibold text-gray-700
                                      hover:bg-gray-50">

                                Review

                            </a>

                        </div>

                    </div>
                    """);
        }

        return rows.toString();
    }


    // ==================================================
    // FORMAT JOB TYPE
    // ==================================================

    private static String formatJobType(String type) {

        return switch (type) {

            case "FULL_TIME" ->
                    "Full-time";

            case "PART_TIME" ->
                    "Part-time";

            case "INTERNSHIP" ->
                    "Internship";

            case "CONTRACT" ->
                    "Contract";

            default ->
                    type;
        };
    }


    // ==================================================
    // GET VALUE FROM MAP
    // ==================================================

    private static String value(
            Map<String, Object> map,
            String key) {

        Object result =
                map.get(key);

        return result == null
                ? ""
                : result.toString();
    }


    // ==================================================
    // GET INITIALS
    // ==================================================

    private static String getInitials(
            String name) {

        if (name == null ||
                name.isBlank()) {

            return "NA";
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
                        +
                        parts[parts.length - 1]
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
    // URL ENCODE
    // ==================================================

    private static String encode(
            String text) {

        return java.net.URLEncoder.encode(
                text,
                StandardCharsets.UTF_8
        );
    }


    // ==================================================
    // GET SESSION ID
    // ==================================================

    private static String getSessionId(
            HttpExchange exchange) {

        String cookies =
                exchange.getRequestHeaders()
                        .getFirst("Cookie");

        if (cookies == null) {
            return null;
        }

        for (String cookie :
                cookies.split(";")) {

            String[] parts =
                    cookie.trim()
                            .split("=", 2);

            if (parts.length == 2
                    && "SESSION_ID".equals(parts[0])) {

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
                .set("Location", location);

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