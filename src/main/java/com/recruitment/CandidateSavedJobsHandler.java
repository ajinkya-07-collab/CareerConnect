package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.recruitment.PageSupport.*;

/**
 * GET  /candidate/saved-jobs.html                        -> saved jobs list
 * POST /candidate/saved-jobs.html  action=save|remove    -> save / unsave a job
 *      jobId=<id>  returnTo=job (go back to job details) | list (default)
 */
public class CandidateSavedJobsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        try {
            SessionManager.UserSession session = requireRole(exchange, "CANDIDATE");

            if (session == null) {
                return;
            }

            String method = exchange.getRequestMethod();

            if ("GET".equalsIgnoreCase(method)) {
                showPage(exchange, session);
            } else if ("POST".equalsIgnoreCase(method)) {
                handleAction(exchange, session);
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

    // ---------------------------------------------------------------

    private void showPage(HttpExchange exchange,
                          SessionManager.UserSession session)
            throws IOException, SQLException {

        Map<String, String> q = parseQuery(exchange);

        String search = q.getOrDefault("search", "").trim();
        String jobType = q.getOrDefault("jobType", "").trim().toLowerCase();
        String workMode = q.getOrDefault("workMode", "").trim().toLowerCase();

        List<Map<String, Object>> jobs = SavedJobDAO.getSavedJobs(
                session.getEmail(), search, jobType, workMode);

        int[] counts = SavedJobDAO.getCounts(session.getEmail());

        String name = UserDAO.getUserFullName(session.getEmail());

        if (name == null || name.isBlank()) {
            name = "Candidate";
        }

        String html = loadTemplate("/pages/candidate/saved-jobs.html");

        html = html.replace("{{CANDIDATE_NAME}}", escapeHtml(name));
        html = html.replace("{{CANDIDATE_INITIALS}}", escapeHtml(getInitials(name)));
        html = html.replace("{{TOTAL_SAVED}}", String.valueOf(counts[0]));
        html = html.replace("{{FULL_TIME_SAVED}}", String.valueOf(counts[1]));
        html = html.replace("{{INTERNSHIP_SAVED}}", String.valueOf(counts[2]));
        html = html.replace("{{SHOWN_COUNT}}", String.valueOf(jobs.size()));
        html = html.replace("{{SEARCH}}", escapeHtml(search));

        html = html.replace("{{TYPE_ALL_SELECTED}}", selected(jobType.isEmpty()));
        html = html.replace("{{TYPE_FULL_TIME_SELECTED}}", selected(jobType.equals("full-time")));
        html = html.replace("{{TYPE_INTERNSHIP_SELECTED}}", selected(jobType.equals("internship")));
        html = html.replace("{{TYPE_PART_TIME_SELECTED}}", selected(jobType.equals("part-time")));
        html = html.replace("{{TYPE_CONTRACT_SELECTED}}", selected(jobType.equals("contract")));

        html = html.replace("{{MODE_ALL_SELECTED}}", selected(workMode.isEmpty()));
        html = html.replace("{{MODE_ONSITE_SELECTED}}", selected(workMode.equals("onsite")));
        html = html.replace("{{MODE_HYBRID_SELECTED}}", selected(workMode.equals("hybrid")));
        html = html.replace("{{MODE_REMOTE_SELECTED}}", selected(workMode.equals("remote")));

        String message = "";
        if ("saved".equals(q.get("msg"))) {
            message = banner("Job saved.", true);
        } else if ("removed".equals(q.get("msg"))) {
            message = banner("Job removed from your saved list.", true);
        }
        html = html.replace("{{MESSAGE}}", message);

        html = html.replace("{{SAVED_JOB_CARDS}}", buildCards(jobs));

        sendHtml(exchange, html);
    }

    private String buildCards(List<Map<String, Object>> jobs) {

        if (jobs.isEmpty()) {
            return """
                    <div class="text-center py-10">
                        <p class="font-semibold text-gray-800">No saved jobs found</p>
                        <p class="text-sm text-muted mt-2">
                            Browse jobs and tap "Save Job" to keep them here.
                        </p>
                        <a href="/jobs.html"
                           class="inline-block mt-4 bg-brand hover:bg-brandDark text-white px-5 py-2.5 rounded-lg font-semibold text-sm">
                            Browse Jobs
                        </a>
                    </div>
                    """;
        }

        SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy");
        StringBuilder sb = new StringBuilder();

        for (Map<String, Object> job : jobs) {

            long jobId = ((Number) job.get("jobId")).longValue();
            String title = value(job.get("title"));
            String company = value(job.get("companyName"));
            String status = value(job.get("status"));
            boolean applied = Boolean.TRUE.equals(job.get("applied"));
            boolean open = "OPEN".equalsIgnoreCase(status);

            String badge;
            String badgeClass;

            if (applied) {
                badge = "Applied";
                badgeClass = "bg-blue-100 text-blue-700";
            } else if (!open) {
                badge = "No longer open";
                badgeClass = "bg-gray-100 text-gray-600";
            } else {
                badge = "Open";
                badgeClass = "bg-green-100 text-green-700";
            }

            StringBuilder tags = new StringBuilder();

            for (String skill : value(job.get("skills")).split(",")) {
                if (!skill.isBlank()) {
                    tags.append("<span class=\"bg-gray-100 text-gray-600 text-xs px-3 py-1.5 rounded-md\">")
                            .append(escapeHtml(skill.trim())).append("</span>");
                }
            }

            String applyButton = (open && !applied)
                    ? "<a href=\"/job-details.html?id=" + jobId + "\" class=\"px-4 py-2 rounded-lg bg-brand hover:bg-brandDark text-white text-sm font-semibold text-center\">Apply Now</a>"
                    : "";

            Object savedAt = job.get("savedAt");

            sb.append("""
                    <article class="border border-gray-200 rounded-xl p-5 hover:border-indigo-200 hover:shadow-sm transition">
                        <div class="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-4">
                            <div class="flex items-start gap-4">
                                <div class="w-12 h-12 shrink-0 rounded-xl bg-indigo-100 text-brand flex items-center justify-center font-bold">%s</div>
                                <div>
                                    <h3 class="text-lg font-bold text-dark">%s</h3>
                                    <p class="text-sm text-muted mt-1">%s</p>
                                    <div class="flex flex-wrap gap-x-4 gap-y-2 mt-3 text-sm text-gray-600">
                                        <span>⌖ %s</span>
                                        <span>%s</span>
                                        <span>%s</span>
                                        <span>%s</span>
                                    </div>
                                </div>
                            </div>
                            <span class="self-start text-xs font-semibold %s px-3 py-1 rounded-full">%s</span>
                        </div>

                        <p class="text-sm text-gray-600 leading-6 mt-4">%s</p>

                        <div class="flex flex-wrap gap-2 mt-4">%s</div>

                        <div class="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 mt-5 pt-4 border-t border-gray-100">
                            <p class="text-xs text-muted">Saved on %s</p>
                            <div class="flex flex-wrap gap-3">
                                <a href="/job-details.html?id=%d"
                                   class="px-4 py-2 rounded-lg border border-gray-300 text-gray-700 hover:bg-gray-50 text-sm font-semibold text-center">
                                    View Details
                                </a>
                                %s
                                <form action="/candidate/saved-jobs.html" method="post"
                                      onsubmit="return confirm('Remove this job from your saved list?');">
                                    <input type="hidden" name="action" value="remove">
                                    <input type="hidden" name="jobId" value="%d">
                                    <button type="submit"
                                            class="px-4 py-2 rounded-lg border border-red-200 text-red-500 hover:bg-red-50 text-sm font-semibold">
                                        Remove
                                    </button>
                                </form>
                            </div>
                        </div>
                    </article>
                    """.formatted(
                    escapeHtml(company.isEmpty() ? "?" : company.substring(0, 1).toUpperCase()),
                    escapeHtml(title),
                    escapeHtml(company),
                    escapeHtml(value(job.get("location"))),
                    escapeHtml(formatSalary(job)),
                    escapeHtml(prettyEnum(value(job.get("jobType")))),
                    escapeHtml(prettyEnum(value(job.get("workplaceType")))),
                    badgeClass,
                    badge,
                    escapeHtml(shorten(value(job.get("summary")), 220)),
                    tags,
                    savedAt == null ? "" : dateFormat.format(savedAt),
                    jobId,
                    applyButton,
                    jobId));
        }

        return sb.toString();
    }

    // ---------------------------------------------------------------

    private void handleAction(HttpExchange exchange,
                              SessionManager.UserSession session)
            throws IOException, SQLException {

        Map<String, String> form = readFormBody(exchange);

        long jobId;

        try {
            jobId = Long.parseLong(form.getOrDefault("jobId", ""));
        } catch (NumberFormatException e) {
            sendText(exchange, 400, "Invalid job ID.");
            return;
        }

        String action = form.getOrDefault("action", "");
        boolean backToJob = "job".equals(form.get("returnTo"));

        String msg;

        if ("save".equals(action)) {
            if (!SavedJobDAO.saveJob(session.getEmail(), jobId)) {
                sendText(exchange, 400, "Unable to save this job.");
                return;
            }
            msg = "saved";
        } else if ("remove".equals(action)) {
            SavedJobDAO.removeJob(session.getEmail(), jobId);
            msg = "removed";
        } else {
            sendText(exchange, 400, "Unknown action.");
            return;
        }

        if (backToJob) {
            redirect(exchange, "/job-details.html?id=" + jobId + "&saved="
                    + ("saved".equals(msg) ? "1" : "0"));
        } else {
            redirect(exchange, "/candidate/saved-jobs.html?msg=" + msg);
        }
    }

    // ---------------------------------------------------------------

    private String formatSalary(Map<String, Object> job) {

        BigDecimal min = (BigDecimal) job.get("salaryMin");
        BigDecimal max = (BigDecimal) job.get("salaryMax");

        if (min == null && max == null) {
            return "Salary not specified";
        }

        String symbol = switch (value(job.get("salaryCurrency")).toUpperCase()) {
            case "INR" -> "₹";
            case "USD" -> "$";
            case "EUR" -> "€";
            default -> "";
        };

        if (min != null && max != null) {
            return symbol + min.stripTrailingZeros().toPlainString()
                    + " – " + symbol + max.stripTrailingZeros().toPlainString();
        }

        return min != null
                ? "From " + symbol + min.stripTrailingZeros().toPlainString()
                : "Up to " + symbol + max.stripTrailingZeros().toPlainString();
    }

    private String shorten(String text, int max) {

        String t = text == null ? "" : text.replaceAll("\\s+", " ").trim();

        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
