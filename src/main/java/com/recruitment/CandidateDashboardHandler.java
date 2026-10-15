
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

public class CandidateDashboardHandler implements HttpHandler {

    private static final Path TEMPLATE_PATH = Path.of(
            "src/main/resources/pages/candidate/dashboard.html"
    );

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

        if (!"CANDIDATE".equalsIgnoreCase(session.getRole())) {
            sendResponse(exchange, 403, "Access Denied");
            return;
        }

        try {
            String email = session.getEmail();

            String name = ApplicationDAO.getCandidateName(email);
            if (name == null || name.isBlank()) {
                name = "Candidate";
            }

            List<Map<String, Object>> applications =
                    ApplicationDAO.getApplicationsByCandidate(email);

            Map<String, Integer> summary =
                    ApplicationDAO.getApplicationSummary(email);

            int total = summary.getOrDefault("total", 0);
            int shortlisted = summary.getOrDefault("shortlisted", 0);
            int rejected = summary.getOrDefault("rejected", 0);

            int pending = 0;
            for (Map<String, Object> app : applications) {
                String status = value(app, "status");

                if ("APPLIED".equalsIgnoreCase(status)
                        || "UNDER_REVIEW".equalsIgnoreCase(status)) {
                    pending++;
                }
            }

            String html = Files.readString(
                    TEMPLATE_PATH,
                    StandardCharsets.UTF_8
            );

            // Candidate name and initials
            String safeName = escapeHtml(name);
            String initials = escapeHtml(getInitials(name));

            html = html.replace(
                    "Welcome back, Candidate!",
                    "Welcome back, " + safeName + "!"
            );

            html = html.replace(
                    "<p class=\"text-sm font-bold text-dark\">Candidate</p>",
                    "<p class=\"text-sm font-bold text-dark\">"
                            + safeName + "</p>"
            );

            html = html.replace(
                    "<div class=\"flex h-10 w-10 items-center justify-center rounded-full bg-blue-100 font-bold text-brand\">\n"
                            + "                AJ\n"
                            + "            </div>",
                    "<div class=\"flex h-10 w-10 items-center justify-center rounded-full bg-blue-100 font-bold text-brand\">\n"
                            + "                " + initials + "\n"
                            + "            </div>"
            );

            // Dynamic application statistics
            html = replaceStat(html, "Total Applications", total);
            html = replaceStat(html, "Shortlisted Applications", shortlisted);
            html = replaceStat(html, "Pending Applications", pending);
            html = replaceStat(html, "Rejected Applications", rejected);

            html = html.replace(
                    "Sample dashboard statistic",
                    "Based on your applications"
            );

            // Dynamic recent applications table
            String tbodyStart =
                    "<tbody class=\"divide-y divide-slate-100 text-sm\">";
            int start = html.indexOf(tbodyStart);

            if (start >= 0) {
                int contentStart = start + tbodyStart.length();
                int end = html.indexOf("</tbody>", contentStart);

                if (end >= 0) {
                    String rows = generateRecentApplications(applications);

                    html = html.substring(0, contentStart)
                            + "\n" + rows + "\n"
                            + html.substring(end);
                }
            }

            exchange.getResponseHeaders().set(
                    "Content-Type",
                    "text/html; charset=UTF-8"
            );
            exchange.getResponseHeaders().set("Cache-Control", "no-store");

            byte[] response = html.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);

            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
            }

        } catch (Exception e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "Unable to load candidate dashboard.");
        }
    }

    private static String generateRecentApplications(
            List<Map<String, Object>> applications) {

        if (applications == null || applications.isEmpty()) {
            return """
                    <tr>
                        <td colspan="5" class="px-6 py-10 text-center">
                            <p class="font-semibold text-slate-700">
                                No applications yet
                            </p>
                            <p class="mt-2 text-sm text-slate-500">
                                Browse available jobs and submit your first application.
                            </p>
                            <a href="/jobs.html"
                               class="mt-4 inline-block font-semibold text-blue-600 hover:underline">
                                Browse Jobs →
                            </a>
                        </td>
                    </tr>
                    """;
        }

        StringBuilder rows = new StringBuilder();
        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern("dd MMM yyyy");

        int limit = Math.min(applications.size(), 5);

        for (int i = 0; i < limit; i++) {
            Map<String, Object> app = applications.get(i);

            String title = escapeHtml(value(app, "title"));
            String company = escapeHtml(value(app, "companyName"));
            String location = escapeHtml(value(app, "location"));
            String jobType = escapeHtml(formatJobType(value(app, "jobType")));
            String status = value(app, "status");

            String statusLabel = escapeHtml(formatStatus(status));
            String statusStyle = getStatusStyle(status);

            String appliedDate = "—";
            Object dateObject = app.get("appliedAt");

            if (dateObject instanceof Timestamp timestamp) {
                appliedDate = timestamp.toLocalDateTime().format(formatter);
            }

            long jobId = 0;
            Object idObject = app.get("jobId");
            if (idObject instanceof Number number) {
                jobId = number.longValue();
            }

            rows.append("""
                    <tr class="hover:bg-slate-50">
                        <td class="px-6 py-5">
                            <p class="font-bold text-dark">%s</p>
                            <p class="mt-1 text-xs text-muted">%s · %s</p>
                        </td>
                        <td class="px-6 py-5 font-medium text-slate-600">%s</td>
                        <td class="px-6 py-5 text-slate-600">%s</td>
                        <td class="px-6 py-5">
                            <span class="rounded-full px-3 py-1.5 text-xs font-semibold %s">%s</span>
                        </td>
                        <td class="px-6 py-5">
                            <a href="/job-details.html?id=%d"
                               class="font-semibold text-brand hover:underline">
                                View Job
                            </a>
                        </td>
                    </tr>
                    """.formatted(
                    title, jobType, location, company,
                    escapeHtml(appliedDate), statusStyle, statusLabel, jobId
            ));
        }

        return rows.toString();
    }

    private static String replaceStat(
            String html, String label, int count) {

        int labelIndex = html.indexOf(label);
        if (labelIndex < 0) {
            return html;
        }

        int headingStart = html.indexOf("<h2", labelIndex);
        if (headingStart < 0) {
            return html;
        }

        int valueStart = html.indexOf(">", headingStart);
        int valueEnd = html.indexOf("</h2>", valueStart);

        if (valueStart < 0 || valueEnd < 0) {
            return html;
        }

        return html.substring(0, valueStart + 1)
                + "\n                    " + count + "\n                "
                + html.substring(valueEnd);
    }

    private static String formatStatus(String status) {
        if (status == null || status.isBlank()) {
            return "Unknown";
        }

        return switch (status.toUpperCase()) {
            case "APPLIED" -> "Applied";
            case "UNDER_REVIEW" -> "Under Review";
            case "SHORTLISTED" -> "Shortlisted";
            case "REJECTED" -> "Rejected";
            default -> status.replace("_", " ");
        };
    }

    private static String getStatusStyle(String status) {
        if (status == null) {
            return "bg-gray-100 text-gray-700";
        }

        return switch (status.toUpperCase()) {
            case "APPLIED" -> "bg-blue-50 text-blue-700";
            case "UNDER_REVIEW" -> "bg-amber-50 text-amber-700";
            case "SHORTLISTED" -> "bg-green-50 text-green-700";
            case "REJECTED" -> "bg-red-50 text-red-700";
            default -> "bg-gray-100 text-gray-700";
        };
    }

    private static String formatJobType(String jobType) {
        if (jobType == null || jobType.isBlank()) {
            return "Job type not specified";
        }

        return switch (jobType.toUpperCase()) {
            case "FULL_TIME" -> "Full-time";
            case "PART_TIME" -> "Part-time";
            case "INTERNSHIP" -> "Internship";
            case "CONTRACT" -> "Contract";
            default -> jobType.replace("_", " ");
        };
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
                + parts[parts.length - 1].substring(0, 1)).toUpperCase();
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

    private static String getSessionId(HttpExchange exchange) {
        String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null || cookieHeader.isBlank()) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {
            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2 && parts[0].equals("SESSION_ID")) {
                return parts[1];
            }
        }

        return null;
    }

    private static void redirect(
            HttpExchange exchange, String location) throws IOException {

        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    private static void sendResponse(
            HttpExchange exchange, int status, String message)
            throws IOException {

        byte[] response = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type", "text/plain; charset=UTF-8");

        exchange.sendResponseHeaders(status, response.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(response);
        }
    }
}
