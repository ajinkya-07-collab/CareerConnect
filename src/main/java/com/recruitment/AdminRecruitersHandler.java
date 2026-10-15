package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Map;

import static com.recruitment.PageSupport.*;

/**
 * GET  /admin/recruiters.html            -> list / search / filter recruiters
 * POST /admin/recruiters.html            -> change a recruiter's account status
 */
public class AdminRecruitersHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        try {
            SessionManager.UserSession session = requireRole(exchange, "ADMIN");

            if (session == null) {
                return;
            }

            String method = exchange.getRequestMethod();

            if ("GET".equalsIgnoreCase(method)) {
                showPage(exchange, session);
            } else if ("POST".equalsIgnoreCase(method)) {
                updateStatus(exchange);
            } else {
                sendText(exchange, 405, "Method Not Allowed");
            }

        } catch (SQLException e) {
            e.printStackTrace();
            sendText(exchange, 500, "Database error.");
        } finally {
            exchange.close();
        }
    }

    private void showPage(HttpExchange exchange,
                          SessionManager.UserSession session)
            throws IOException, SQLException {

        Map<String, String> q = parseQuery(exchange);

        String search = q.getOrDefault("search", "").trim();
        String status = q.getOrDefault("status", "").trim().toLowerCase();
        String sort = q.getOrDefault("sort", "newest").trim().toLowerCase();

        List<Map<String, Object>> recruiters =
                RecruiterAdminDAO.getFilteredRecruiters(search, status, sort);

        Map<String, Integer> stats = RecruiterAdminDAO.getStats();

        String adminName = UserDAO.getUserFullName(session.getEmail());

        if (adminName == null || adminName.isBlank()) {
            adminName = "Admin";
        }

        String html = loadTemplate("/pages/admin/recruiters.html");

        html = html.replace("{{ADMIN_NAME}}", escapeHtml(adminName));
        html = html.replace("{{ADMIN_INITIALS}}", escapeHtml(getInitials(adminName)));

        html = html.replace("{{TOTAL_RECRUITERS}}", String.valueOf(stats.get("total")));
        html = html.replace("{{ACTIVE_RECRUITERS}}", String.valueOf(stats.get("active")));
        html = html.replace("{{PENDING_RECRUITERS}}", String.valueOf(stats.get("pending")));
        html = html.replace("{{SUSPENDED_RECRUITERS}}", String.valueOf(stats.get("blocked")));

        html = html.replace("{{SEARCH}}", escapeHtml(search));

        html = html.replace("{{STATUS_ALL_SELECTED}}", selected(status.isEmpty()));
        html = html.replace("{{STATUS_ACTIVE_SELECTED}}", selected(status.equals("active")));
        html = html.replace("{{STATUS_PENDING_SELECTED}}", selected(status.equals("pending")));
        html = html.replace("{{STATUS_SUSPENDED_SELECTED}}", selected(status.equals("suspended")));

        html = html.replace("{{SORT_NEWEST_SELECTED}}", selected(!sort.equals("oldest") && !sort.equals("name")));
        html = html.replace("{{SORT_OLDEST_SELECTED}}", selected(sort.equals("oldest")));
        html = html.replace("{{SORT_NAME_SELECTED}}", selected(sort.equals("name")));

        html = html.replace("{{FILTERED_COUNT}}", String.valueOf(recruiters.size()));

        String message = "";
        if ("1".equals(q.get("updated"))) {
            message = banner("Recruiter status updated.", true);
        } else if ("1".equals(q.get("error"))) {
            message = banner("The recruiter status could not be updated.", false);
        }
        html = html.replace("{{MESSAGE}}", message);

        html = html.replace("{{RECRUITER_ROWS}}", buildRows(recruiters));

        sendHtml(exchange, html);
    }

    private String buildRows(List<Map<String, Object>> recruiters) {

        if (recruiters.isEmpty()) {
            return """
                    <tr><td colspan="7" class="px-6 py-10 text-center text-muted">
                        No recruiters match your search.
                    </td></tr>
                    """;
        }

        SimpleDateFormat fmt = new SimpleDateFormat("MMM dd, yyyy");
        StringBuilder rows = new StringBuilder();

        for (Map<String, Object> r : recruiters) {

            long id = ((Number) r.get("userId")).longValue();
            String name = value(r.get("fullName"));
            String status = value(r.get("accountStatus"));
            Object created = r.get("createdAt");

            String badge;
            String label;
            String actions;

            switch (status) {
                case "ACTIVE" -> {
                    badge = "bg-green-50 text-green-700";
                    label = "Active";
                    actions = actionButton(id, "BLOCKED", "Suspend", "text-red-600",
                            "Suspend this recruiter? They will no longer be able to log in.");
                }
                case "PENDING" -> {
                    badge = "bg-yellow-50 text-yellow-700";
                    label = "Pending";
                    actions = actionButton(id, "ACTIVE", "Approve", "text-green-600", null)
                            + actionButton(id, "BLOCKED", "Reject", "text-red-600",
                            "Reject this recruiter account?");
                }
                default -> {
                    badge = "bg-red-50 text-red-700";
                    label = "Suspended";
                    actions = actionButton(id, "ACTIVE", "Reactivate", "text-green-600", null);
                }
            }

            rows.append("""
                    <tr class="hover:bg-gray-50">
                        <td class="px-6 py-4">
                            <div class="flex items-center gap-3">
                                <div class="w-10 h-10 rounded-full bg-indigo-100 text-brand flex items-center justify-center font-bold">%s</div>
                                <div>
                                    <p class="font-semibold">%s</p>
                                    <p class="text-xs text-muted mt-1">Recruiter ID: R%d</p>
                                </div>
                            </div>
                        </td>
                        <td class="px-6 py-4 font-medium">%s</td>
                        <td class="px-6 py-4 text-gray-600">%s</td>
                        <td class="px-6 py-4 text-gray-600">%s</td>
                        <td class="px-6 py-4">%d</td>
                        <td class="px-6 py-4">
                            <span class="%s px-3 py-1 rounded-full text-xs font-semibold">%s</span>
                        </td>
                        <td class="px-6 py-4">
                            <div class="flex items-center gap-3">%s</div>
                        </td>
                    </tr>
                    """.formatted(
                    escapeHtml(getInitials(name)),
                    escapeHtml(name),
                    id,
                    escapeHtml(value(r.get("company"))),
                    escapeHtml(value(r.get("email"))),
                    created == null ? "" : fmt.format(created),
                    ((Number) r.get("jobCount")).intValue(),
                    badge,
                    label,
                    actions));
        }

        return rows.toString();
    }

    private String actionButton(long id, String newStatus, String label,
                                String colour, String confirmText) {

        String onsubmit = confirmText == null
                ? ""
                : " onsubmit=\"return confirm('" + confirmText + "');\"";

        return "<form action=\"/admin/recruiters.html\" method=\"post\"" + onsubmit + ">"
                + "<input type=\"hidden\" name=\"userId\" value=\"" + id + "\">"
                + "<input type=\"hidden\" name=\"status\" value=\"" + newStatus + "\">"
                + "<button type=\"submit\" class=\"" + colour
                + " font-semibold hover:underline\">" + label + "</button></form>";
    }

    private void updateStatus(HttpExchange exchange)
            throws IOException, SQLException {

        Map<String, String> form = readFormBody(exchange);

        try {
            long userId = Long.parseLong(form.getOrDefault("userId", ""));
            String status = form.getOrDefault("status", "");

            boolean ok = RecruiterAdminDAO.updateStatus(userId, status);

            redirect(exchange, "/admin/recruiters.html?" + (ok ? "updated=1" : "error=1"));

        } catch (NumberFormatException e) {
            redirect(exchange, "/admin/recruiters.html?error=1");
        }
    }
}
