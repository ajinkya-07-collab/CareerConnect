
package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminUsersHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        SessionManager.UserSession session = getSession(exchange);

        if (session == null ||
                !"ADMIN".equalsIgnoreCase(session.getRole())) {
            redirect(exchange, "/login.html");
            return;
        }

        try {
            Map<String, String> params = parseQuery(
                    exchange.getRequestURI().getRawQuery()
            );

            String search = params.getOrDefault("search", "").trim();
            String status = params.getOrDefault("status", "").trim();
            String sort = params.getOrDefault("sort", "newest").trim();

            List<Map<String, Object>> candidates =
                    UserDAO.getFilteredCandidates(search, status, sort);

            List<Map<String, Object>> allCandidates =
                    UserDAO.getAllCandidates();

            String html = loadTemplate("/pages/admin/users.html");

            String adminName = UserDAO.getUserFullName(session.getEmail());

            if (adminName == null || adminName.isBlank()) {
                adminName = "Admin";
            }

            html = html.replace(
                    "{{ADMIN_NAME}}",
                    escapeHtml(adminName)
            );

            html = html.replace(
                    "{{ADMIN_INITIALS}}",
                    escapeHtml(getInitials(adminName))
            );

            // Generate candidate table rows.
            StringBuilder rows = new StringBuilder();

            for (Map<String, Object> candidate : candidates) {

                long userId = ((Number) candidate.get("userId")).longValue();

                String fullName = value(candidate.get("fullName"));
                String email = value(candidate.get("email"));
                String accountStatus = value(candidate.get("accountStatus"));

                int applicationCount =
                        ((Number) candidate.get("applicationCount")).intValue();

                String createdAt = formatDate(candidate.get("createdAt"));
                String initials = getInitials(fullName);
                String statusClass = getStatusClass(accountStatus);
                String displayStatus = formatStatus(accountStatus);

                String actions = buildStatusActions(userId, accountStatus);

                rows.append("""
                    <tr class="border-b border-gray-100 hover:bg-gray-50">

                        <td class="px-6 py-4">
                            <div class="flex items-center gap-3">
                                <div class="w-10 h-10 rounded-full
                                            bg-blue-100 text-blue-700
                                            flex items-center justify-center
                                            font-semibold text-sm">
                                    %s
                                </div>

                                <div>
                                    <p class="font-medium text-gray-900">%s</p>
                                    <p class="text-sm text-gray-500">
                                        Candidate ID: C%d
                                    </p>
                                </div>
                            </div>
                        </td>

                        <td class="px-6 py-4 text-gray-600">%s</td>

                        <td class="px-6 py-4 text-gray-600">%s</td>

                        <td class="px-6 py-4">%d</td>

                        <td class="px-6 py-4">
                            <span class="inline-flex px-3 py-1 rounded-full
                                         text-xs font-medium %s">
                                %s
                            </span>
                        </td>

                        <td class="px-6 py-4">
                            <div class="flex flex-wrap items-center gap-2">
                                %s
                            </div>
                        </td>

                    </tr>
                    """.formatted(
                        escapeHtml(initials),
                        escapeHtml(fullName),
                        userId,
                        escapeHtml(email),
                        escapeHtml(createdAt),
                        applicationCount,
                        statusClass,
                        escapeHtml(displayStatus),
                        actions
                ));
            }

            if (candidates.isEmpty()) {
                rows.append("""
                    <tr>
                        <td colspan="6"
                            class="px-6 py-12 text-center text-gray-500">
                            No candidates found.
                        </td>
                    </tr>
                    """);
            }

            html = html.replace("{{CANDIDATE_ROWS}}", rows.toString());

            // Calculate statistics from all candidates.
            int totalCandidates = allCandidates.size();
            int activeCandidates = 0;
            int pendingCandidates = 0;
            int suspendedCandidates = 0;

            for (Map<String, Object> candidate : allCandidates) {

                String candidateStatus =
                        value(candidate.get("accountStatus"));

                if ("ACTIVE".equalsIgnoreCase(candidateStatus)) {
                    activeCandidates++;
                } else if ("PENDING".equalsIgnoreCase(candidateStatus)) {
                    pendingCandidates++;
                } else if ("BLOCKED".equalsIgnoreCase(candidateStatus)) {
                    suspendedCandidates++;
                }
            }

            html = html.replace(
                    "{{TOTAL_CANDIDATES}}",
                    String.valueOf(totalCandidates)
            );

            html = html.replace(
                    "{{ACTIVE_CANDIDATES}}",
                    String.valueOf(activeCandidates)
            );

            html = html.replace(
                    "{{PENDING_CANDIDATES}}",
                    String.valueOf(pendingCandidates)
            );

            html = html.replace(
                    "{{SUSPENDED_CANDIDATES}}",
                    String.valueOf(suspendedCandidates)
            );

            // Preserve the search field.
            html = html.replace("{{SEARCH}}", escapeHtml(search));

            // Preserve selected status filter.
            html = html.replace(
                    "{{STATUS_ALL_SELECTED}}",
                    status.isBlank() ? "selected" : ""
            );

            html = html.replace(
                    "{{STATUS_ACTIVE_SELECTED}}",
                    "active".equalsIgnoreCase(status) ? "selected" : ""
            );

            html = html.replace(
                    "{{STATUS_PENDING_SELECTED}}",
                    "pending".equalsIgnoreCase(status) ? "selected" : ""
            );

            html = html.replace(
                    "{{STATUS_SUSPENDED_SELECTED}}",
                    "suspended".equalsIgnoreCase(status) ? "selected" : ""
            );

            // Preserve selected sort option.
            html = html.replace(
                    "{{SORT_NEWEST_SELECTED}}",
                    "newest".equalsIgnoreCase(sort) ? "selected" : ""
            );

            html = html.replace(
                    "{{SORT_OLDEST_SELECTED}}",
                    "oldest".equalsIgnoreCase(sort) ? "selected" : ""
            );

            html = html.replace(
                    "{{SORT_NAME_SELECTED}}",
                    "name".equalsIgnoreCase(sort) ? "selected" : ""
            );

            html = html.replace(
                    "{{FILTERED_COUNT}}",
                    String.valueOf(candidates.size())
            );

            sendHtmlResponse(exchange, html);

        } catch (SQLException e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "Database error.");
        }
    }

    // Generate buttons according to the candidate's current status.
    private String buildStatusActions(long userId, String status) {

        StringBuilder actions = new StringBuilder();

        if ("ACTIVE".equalsIgnoreCase(status)) {

            actions.append(statusForm(
                    userId,
                    "BLOCKED",
                    "Suspend",
                    "border border-red-200 text-red-600 hover:bg-red-50"
            ));

        } else if ("PENDING".equalsIgnoreCase(status)) {

            actions.append(statusForm(
                    userId,
                    "ACTIVE",
                    "Verify",
                    "border border-green-200 text-green-700 hover:bg-green-50"
            ));

            actions.append(statusForm(
                    userId,
                    "BLOCKED",
                    "Suspend",
                    "border border-red-200 text-red-600 hover:bg-red-50"
            ));

        } else if ("BLOCKED".equalsIgnoreCase(status)) {

            actions.append(statusForm(
                    userId,
                    "ACTIVE",
                    "Reactivate",
                    "border border-green-200 text-green-700 hover:bg-green-50"
            ));

        }

        return actions.toString();
    }

    // Each button submits a POST request to the status-update handler.
    private String statusForm(
            long userId,
            String newStatus,
            String buttonLabel,
            String buttonClasses) {

        return """
            <form action="/admin/update-candidate-status" method="post">
                <input type="hidden" name="userId" value="%d">
                <input type="hidden" name="status" value="%s">

                <button type="submit"
                        class="px-3 py-2 rounded-lg text-xs font-semibold %s">
                    %s
                </button>
            </form>
            """.formatted(
                userId,
                newStatus,
                buttonClasses,
                buttonLabel
        );
    }

    private Map<String, String> parseQuery(String query) {

        Map<String, String> params = new HashMap<>();

        if (query == null || query.isBlank()) {
            return params;
        }

        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);

            String key = decode(parts[0]);
            String value = parts.length > 1 ? decode(parts[1]) : "";

            params.put(key, value);
        }

        return params;
    }

    private String decode(String value) {
        try {
            return java.net.URLDecoder.decode(
                    value,
                    StandardCharsets.UTF_8
            );
        } catch (Exception e) {
            return value;
        }
    }

    private SessionManager.UserSession getSession(
            HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {
            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2 &&
                    parts[0].equals("SESSION_ID")) {
                return SessionManager.getSession(parts[1]);
            }
        }

        return null;
    }

    private String loadTemplate(String path) throws IOException {

        try (InputStream inputStream =
                     getClass().getResourceAsStream(path)) {

            if (inputStream == null) {
                throw new IOException("Template not found: " + path);
            }

            return new String(
                    inputStream.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }

    private void sendHtmlResponse(
            HttpExchange exchange,
            String html) throws IOException {

        byte[] response = html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.sendResponseHeaders(200, response.length);

        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(response);
        }
    }

    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String message) throws IOException {

        byte[] response = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(statusCode, response.length);

        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(response);
        }
    }

    private void redirect(
            HttpExchange exchange,
            String location) throws IOException {

        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    private String value(Object object) {
        return object == null ? "" : String.valueOf(object);
    }

    private String getInitials(String name) {

        if (name == null || name.isBlank()) {
            return "AD";
        }

        String[] parts = name.trim().split("\\s+");

        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }

        return (
                parts[0].substring(0, 1) +
                        parts[parts.length - 1].substring(0, 1)
        ).toUpperCase();
    }

    private String getStatusClass(String status) {

        if ("ACTIVE".equalsIgnoreCase(status)) {
            return "bg-green-100 text-green-700";
        }

        if ("PENDING".equalsIgnoreCase(status)) {
            return "bg-yellow-100 text-yellow-700";
        }

        if ("BLOCKED".equalsIgnoreCase(status)) {
            return "bg-red-100 text-red-700";
        }

        return "bg-gray-100 text-gray-700";
    }

    private String formatStatus(String status) {

        if ("ACTIVE".equalsIgnoreCase(status)) {
            return "Active";
        }

        if ("PENDING".equalsIgnoreCase(status)) {
            return "Pending";
        }

        if ("BLOCKED".equalsIgnoreCase(status)) {
            return "Suspended";
        }

        return status;
    }

    private String formatDate(Object date) {

        if (date == null) {
            return "-";
        }

        String text = String.valueOf(date);

        if (text.length() >= 10) {
            return text.substring(0, 10);
        }

        return text;
    }

    private String escapeHtml(String value) {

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
}
