package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.recruitment.PageSupport.*;

/** GET /admin/reports.html[?startDate=&endDate=&export=csv] */
public class AdminReportsHandler implements HttpHandler {

    private static final String[] COLOURS = {
            "bg-brand", "bg-purple-500", "bg-emerald-500",
            "bg-amber-400", "bg-blue-400", "bg-red-400"
    };

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        try {
            SessionManager.UserSession session = requireRole(exchange, "ADMIN");

            if (session == null) {
                return;
            }

            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendText(exchange, 405, "Method Not Allowed");
                return;
            }

            Map<String, String> q = parseQuery(exchange);

            LocalDate to = parseDate(q.get("endDate"), LocalDate.now());
            LocalDate from = parseDate(q.get("startDate"), to.minusDays(29));

            if (from.isAfter(to)) {
                LocalDate tmp = from;
                from = to;
                to = tmp;
            }

            if ("csv".equalsIgnoreCase(q.get("export"))) {
                sendCsv(exchange, from, to);
                return;
            }

            showPage(exchange, session, from, to);

        } catch (SQLException e) {
            e.printStackTrace();
            sendText(exchange, 500, "Database error.");
        } finally {
            exchange.close();
        }
    }

    private void showPage(HttpExchange exchange,
                          SessionManager.UserSession session,
                          LocalDate from, LocalDate to)
            throws IOException, SQLException {

        String adminName = UserDAO.getUserFullName(session.getEmail());

        if (adminName == null || adminName.isBlank()) {
            adminName = "Admin";
        }

        String html = loadTemplate("/pages/admin/reports.html");

        html = html.replace("{{ADMIN_NAME}}", escapeHtml(adminName));
        html = html.replace("{{ADMIN_INITIALS}}", escapeHtml(getInitials(adminName)));
        html = html.replace("{{START_DATE}}", from.toString());
        html = html.replace("{{END_DATE}}", to.toString());
        html = html.replace("{{EXPORT_URL}}",
                "reports.html?export=csv&amp;startDate=" + from + "&amp;endDate=" + to);

        html = html.replace("{{NEW_CANDIDATES}}", String.valueOf(ReportDAO.newCandidates(from, to)));
        html = html.replace("{{NEW_RECRUITERS}}", String.valueOf(ReportDAO.newRecruiters(from, to)));
        html = html.replace("{{JOBS_POSTED}}", String.valueOf(ReportDAO.jobsPosted(from, to)));
        html = html.replace("{{APPLICATIONS}}", String.valueOf(ReportDAO.applications(from, to)));

        html = html.replace("{{STATUS_BARS}}", statusBars(ReportDAO.applicationsByStatus(from, to)));
        html = html.replace("{{CATEGORY_BARS}}", categoryBars(ReportDAO.jobsByDepartment(from, to)));

        Map<String, int[]> months = ReportDAO.monthlyActivity();
        html = html.replace("{{APPLICATION_CHART}}", monthChart(months, 0, "bg-blue-500"));
        html = html.replace("{{JOB_CHART}}", monthChart(months, 1, "bg-purple-500"));

        html = html.replace("{{RECRUITER_ACTIVITY_ROWS}}",
                recruiterRows(ReportDAO.recruiterActivity(from, to)));

        sendHtml(exchange, html);
    }

    // ---------- HTML builders ----------

    private String statusBars(Map<String, Integer> data) {

        int total = data.values().stream().mapToInt(Integer::intValue).sum();
        StringBuilder sb = new StringBuilder();

        String[][] meta = {
                {"APPLIED", "Applied", "bg-slate-400"},
                {"UNDER_REVIEW", "Under Review", "bg-amber-400"},
                {"SHORTLISTED", "Shortlisted", "bg-blue-500"},
                {"REJECTED", "Rejected", "bg-red-400"}
        };

        for (String[] m : meta) {
            int count = data.getOrDefault(m[0], 0);
            double pct = total == 0 ? 0 : count * 100.0 / total;
            sb.append(bar(m[1], count + " (" + String.format(Locale.US, "%.1f", pct) + "%)",
                    m[2], pct));
        }

        return sb.toString();
    }

    private String categoryBars(Map<String, Integer> data) {

        if (data.isEmpty()) {
            return "<p class=\"text-sm text-muted\">No jobs were posted in this period.</p>";
        }

        int max = data.values().stream().mapToInt(Integer::intValue).max().orElse(1);
        StringBuilder sb = new StringBuilder();
        int i = 0;

        for (Map.Entry<String, Integer> e : data.entrySet()) {
            double pct = e.getValue() * 100.0 / max;
            sb.append(bar(prettyEnum(e.getKey()),
                    e.getValue() + (e.getValue() == 1 ? " job" : " jobs"),
                    COLOURS[i++ % COLOURS.length], pct));
        }

        return sb.toString();
    }

    private String bar(String label, String valueText, String colour, double pct) {
        return """
                <div>
                    <div class="flex justify-between text-sm mb-2">
                        <span class="font-medium text-slate-600">%s</span>
                        <span class="font-semibold">%s</span>
                    </div>
                    <div class="w-full h-3 bg-slate-100 rounded-full overflow-hidden">
                        <div class="h-full %s rounded-full" style="width: %s%%;"></div>
                    </div>
                </div>
                """.formatted(escapeHtml(label), escapeHtml(valueText), colour,
                String.format(Locale.US, "%.1f", pct));
    }

    private String monthChart(Map<String, int[]> months, int slot, String colour) {

        int max = 1;

        for (int[] v : months.values()) {
            max = Math.max(max, v[slot]);
        }

        StringBuilder sb = new StringBuilder();

        for (Map.Entry<String, int[]> e : months.entrySet()) {
            int v = e.getValue()[slot];
            int height = v == 0 ? 2 : Math.max(5, (int) Math.round(v * 100.0 / max));
            String label = LocalDate.parse(e.getKey() + "-01").getMonth()
                    .getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH);

            sb.append("""
                    <div class="flex-1 flex flex-col items-center justify-end h-full gap-2">
                        <span class="text-xs font-semibold">%d</span>
                        <div class="w-full max-w-10 %s rounded-t-md" style="height: %d%%;"></div>
                        <span class="text-xs text-muted">%s</span>
                    </div>
                    """.formatted(v, colour, height, label));
        }

        return sb.toString();
    }

    private String recruiterRows(List<Map<String, Object>> rows) {

        if (rows.isEmpty()) {
            return "<tr><td colspan=\"4\" class=\"px-6 py-8 text-center text-muted\">"
                    + "No recruiter activity in this period.</td></tr>";
        }

        StringBuilder sb = new StringBuilder();

        for (Map<String, Object> r : rows) {
            sb.append("""
                    <tr class="hover:bg-slate-50">
                        <td class="px-6 py-4">
                            <p class="font-semibold">%s</p>
                            <p class="text-xs text-muted mt-1">%s</p>
                        </td>
                        <td class="px-6 py-4">%s</td>
                        <td class="px-6 py-4">%s</td>
                        <td class="px-6 py-4">%s</td>
                    </tr>
                    """.formatted(
                    escapeHtml(value(r.get("name"))),
                    escapeHtml(value(r.get("company"))),
                    r.get("jobs"), r.get("apps"), r.get("shortlisted")));
        }

        return sb.toString();
    }

    // ---------- CSV export ----------

    private void sendCsv(HttpExchange exchange, LocalDate from, LocalDate to)
            throws IOException, SQLException {

        StringBuilder csv = new StringBuilder();

        csv.append("Report period,").append(from).append(" to ").append(to).append("\n\n");
        csv.append("Metric,Value\n");
        csv.append("New candidates,").append(ReportDAO.newCandidates(from, to)).append('\n');
        csv.append("New recruiters,").append(ReportDAO.newRecruiters(from, to)).append('\n');
        csv.append("Jobs posted,").append(ReportDAO.jobsPosted(from, to)).append('\n');
        csv.append("Applications,").append(ReportDAO.applications(from, to)).append("\n\n");

        csv.append("Application status,Count\n");
        ReportDAO.applicationsByStatus(from, to)
                .forEach((k, v) -> csv.append(prettyEnum(k)).append(',').append(v).append('\n'));

        csv.append("\nRecruiter,Company,Jobs posted,Applications,Shortlisted\n");
        for (Map<String, Object> r : ReportDAO.recruiterActivity(from, to)) {
            csv.append(csvCell(value(r.get("name")))).append(',')
                    .append(csvCell(value(r.get("company")))).append(',')
                    .append(r.get("jobs")).append(',')
                    .append(r.get("apps")).append(',')
                    .append(r.get("shortlisted")).append('\n');
        }

        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "text/csv; charset=UTF-8");
        exchange.getResponseHeaders().set("Content-Disposition",
                "attachment; filename=\"careerconnect-report-" + from + "-to-" + to + ".csv\"");
        exchange.sendResponseHeaders(200, bytes.length);

        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private String csvCell(String v) {
        // Quote the cell and neutralise spreadsheet formula injection.
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    private LocalDate parseDate(String raw, LocalDate fallback) {
        try {
            return raw == null || raw.isBlank() ? fallback : LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }
}
