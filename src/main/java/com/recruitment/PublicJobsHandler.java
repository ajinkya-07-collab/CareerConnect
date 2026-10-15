package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PublicJobsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        try {
            Map<String, String> params =
                    parseQuery(exchange.getRequestURI().getRawQuery());

            String keyword = params.getOrDefault("keyword", "").trim();
            String location = params.getOrDefault("location", "").trim();

            String type = params.getOrDefault("type", "").trim();
            String experience = params.getOrDefault("experience", "").trim();
            String workMode = params.getOrDefault("workMode", "").trim();

            List<Job> jobs = JobDAO.getOpenJobs();
            List<Job> filteredJobs = new ArrayList<>();

            for (Job job : jobs) {

                boolean matchesKeyword =
                        keyword.isEmpty()
                                || containsIgnoreCase(job.getTitle(), keyword)
                                || containsIgnoreCase(job.getCompanyName(), keyword);

                boolean matchesLocation =
                        location.isEmpty()
                                || containsIgnoreCase(job.getLocation(), location);

                boolean matchesType =
                        type.isEmpty()
                                || matchesJobType(job.getJobType(), type);

                boolean matchesExperience =
                        experience.isEmpty()
                                || matchesExperienceLevel(job, experience);

                boolean matchesWorkMode =
                        workMode.isEmpty()
                                || matchesWorkMode(job, workMode);

                if (matchesKeyword
                        && matchesLocation
                        && matchesType
                        && matchesExperience
                        && matchesWorkMode) {

                    filteredJobs.add(job);
                }
            }

            String html = loadJobsPage();

            /*
             * Change navbar depending on login status.
             */
            html = updateNavbarForSession(exchange, html);

            html = html.replace(
                    "<!-- JOB_LISTINGS_PLACEHOLDER -->",
                    createJobCards(filteredJobs)
            );

            html = html.replace(
                    "Showing sample job listings",
                    "Showing " + filteredJobs.size() + " job listing(s)"
            );

            html = html.replace(
                    "value=\"\" id=\"keyword\"",
                    "value=\"" + escapeHtml(keyword) + "\" id=\"keyword\""
            );

            html = html.replace(
                    "value=\"\" id=\"location\"",
                    "value=\"" + escapeHtml(location) + "\" id=\"location\""
            );

            sendResponse(exchange, 200, html);

        } catch (SQLException e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "Database error while loading jobs.");

        } catch (Exception e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "Unable to load jobs.");
        }
    }

    // =========================================================
    // NAVBAR SESSION HANDLING
    // =========================================================

    private String updateNavbarForSession(
            HttpExchange exchange,
            String html) {

        String sessionId = getSessionId(exchange);

        if (sessionId == null || sessionId.isBlank()) {
            return html;
        }

        SessionManager.UserSession userSession =
                SessionManager.getSession(sessionId);

        if (userSession == null) {
            return html;
        }

        /*
         * Only candidates get candidate-specific navigation.
         * Recruiter and Admin keep the public navbar.
         */
        if (!"CANDIDATE".equalsIgnoreCase(userSession.getRole())) {
            return html;
        }

        // -----------------------------------------------------
        // Change Logo
        // -----------------------------------------------------

        html = html.replace(
                "<a href=\"index.html\" class=\"flex items-center gap-2\">",
                "<a href=\"/candidate/dashboard.html\" class=\"flex items-center gap-2\">"
        );

        // -----------------------------------------------------
        // Change Navigation Links
        // -----------------------------------------------------

        String publicNavigation = """
            <!-- Navigation links -->
            <div class="hidden items-center gap-8 md:flex">

                <a href="/candidate/dashboard.html"
                   class="font-medium text-slate-600 hover:text-brand">
                    Dashboard
                </a>

                <a href="/jobs.html"
                   class="font-semibold text-brand">
                    Find Jobs
                </a>

                <a href="/candidate/applications.html"
                   class="font-medium text-slate-600 hover:text-brand">
                    My Applications
                </a>

                <a href="/candidate/profile.html"
                   class="font-medium text-slate-600 hover:text-brand">
                    My Profile
                </a>

            </div>
            """;

        html = replaceNavigationSection(
                html,
                publicNavigation
        );

        // -----------------------------------------------------
        // Change Login/Register Buttons
        // -----------------------------------------------------

        String candidateAuthentication = """
            <!-- Authentication buttons -->
            <div class="flex items-center gap-3">

                <a href="/candidate/dashboard.html"
                   class="hidden rounded-lg px-4 py-2 font-semibold text-dark hover:bg-slate-100 sm:inline-block">
                    Dashboard
                </a>

                <form action="/logout" method="POST">
                    <button
                            type="submit"
                            class="rounded-lg bg-red-600 px-5 py-2.5 font-semibold text-white hover:bg-red-700">
                        Logout
                    </button>
                </form>

            </div>
            """;

        html = replaceAuthenticationSection(
                html,
                candidateAuthentication
        );

        // -----------------------------------------------------
        // Change CTA for logged-in candidate
        // -----------------------------------------------------

        html = html.replace(
                """
                <a href="register.html"
                   class="mt-7 inline-block rounded-lg bg-white px-7 py-3 font-bold text-brand hover:bg-blue-50">
                    Create Your Account
                </a>
                """,
                """
                <a href="/candidate/applications.html"
                   class="mt-7 inline-block rounded-lg bg-white px-7 py-3 font-bold text-brand hover:bg-blue-50">
                    My Applications
                </a>
                """
        );

        // -----------------------------------------------------
        // Change footer candidate links
        // -----------------------------------------------------

        html = html.replace(
                "<a href=\"register.html\" class=\"hover:text-white\">Create Account</a>",
                "<a href=\"/candidate/profile.html\" class=\"hover:text-white\">My Profile</a>"
        );

        html = html.replace(
                "<a href=\"login.html\" class=\"hover:text-white\">Candidate Login</a>",
                "<a href=\"/candidate/applications.html\" class=\"hover:text-white\">My Applications</a>"
        );

        return html;
    }

    // =========================================================
    // GET SESSION ID
    // =========================================================

    private String getSessionId(HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null || cookieHeader.isBlank()) {
            return null;
        }

        String[] cookies = cookieHeader.split(";");

        for (String cookie : cookies) {

            String trimmedCookie = cookie.trim();

            if (trimmedCookie.startsWith("SESSION_ID=")) {

                return trimmedCookie.substring(
                        "SESSION_ID=".length()
                );
            }
        }

        return null;
    }

    // =========================================================
    // REPLACE NAVIGATION SECTION
    // =========================================================

    private String replaceNavigationSection(
            String html,
            String replacement) {

        String startMarker = "<!-- Navigation links -->";
        String endMarker = "<!-- Authentication buttons -->";

        int start = html.indexOf(startMarker);
        int end = html.indexOf(endMarker);

        if (start == -1 || end == -1 || start >= end) {
            return html;
        }

        return html.substring(0, start)
                + replacement
                + "\n\n        "
                + html.substring(end);
    }

    // =========================================================
    // REPLACE AUTHENTICATION SECTION
    // =========================================================

    private String replaceAuthenticationSection(
            String html,
            String replacement) {

        String startMarker = "<!-- Authentication buttons -->";
        String endMarker = "</nav>";

        int start = html.indexOf(startMarker);
        int end = html.indexOf(endMarker, start);

        if (start == -1 || end == -1 || start >= end) {
            return html;
        }

        return html.substring(0, start)
                + replacement
                + "\n    "
                + html.substring(end);
    }

    // =========================================================
    // LOAD JOBS PAGE
    // =========================================================

    private String loadJobsPage() throws IOException {

        java.nio.file.Path path =
                java.nio.file.Paths.get(
                        "src/main/resources/pages/jobs.html"
                );

        return java.nio.file.Files.readString(
                path,
                StandardCharsets.UTF_8
        );
    }

    // =========================================================
    // CREATE JOB CARDS
    // =========================================================

    private String createJobCards(List<Job> jobs) {

        if (jobs.isEmpty()) {

            return """
                <div class="rounded-2xl border border-slate-200 bg-white p-8 text-center">
                    <h3 class="text-xl font-bold text-dark">No jobs found</h3>
                    <p class="mt-2 text-muted">
                        Try changing your keyword or location.
                    </p>
                </div>
                """;
        }

        StringBuilder cards = new StringBuilder();

        for (Job job : jobs) {

            String title =
                    escapeHtml(job.getTitle());

            String company =
                    escapeHtml(job.getCompanyName());

            String location =
                    escapeHtml(job.getLocation());

            String jobType =
                    escapeHtml(formatJobType(job.getJobType()));

            String salary =
                    formatSalary(job);

            cards.append("""
                <article class="job-card rounded-2xl border border-slate-200 bg-white p-6">
                    <div class="flex flex-col justify-between gap-5 sm:flex-row">

                        <div class="flex gap-4">

                            <div class="flex h-14 w-14 shrink-0 items-center justify-center rounded-xl bg-blue-100 text-xl font-extrabold text-blue-700">
                                %s
                            </div>

                            <div>

                                <h3 class="text-xl font-bold text-dark">
                                    %s
                                </h3>

                                <p class="mt-1 font-medium text-slate-600">
                                    %s
                                </p>

                                <div class="mt-3 flex flex-wrap gap-2 text-sm text-slate-500">
                                    <span>📍 %s</span>
                                    <span>•</span>
                                    <span>%s</span>
                                </div>

                            </div>

                        </div>

                        <div class="sm:text-right">

                            <p class="text-lg font-bold text-dark">
                                %s
                            </p>

                            <p class="mt-1 text-sm text-slate-500">
                                Salary range
                            </p>

                        </div>

                    </div>

                    <div class="mt-5 flex flex-wrap items-center justify-end gap-4 border-t border-slate-100 pt-5">

                        <a href="/job-details.html?id=%d"
                           class="rounded-lg bg-brand px-5 py-2.5 font-semibold text-white hover:bg-brandDark">
                            View Details →
                        </a>

                    </div>

                </article>
                """.formatted(
                    firstLetter(title),
                    title,
                    company,
                    location,
                    jobType,
                    salary,
                    job.getJobId()
            ));
        }

        return cards.toString();
    }

    // =========================================================
    // FORMAT SALARY
    // =========================================================

    private String formatSalary(Job job) {

        if (job.getSalaryMin() == null
                && job.getSalaryMax() == null) {

            return "Not specified";
        }

        String currency =
                job.getSalaryCurrency() == null
                        ? ""
                        : job.getSalaryCurrency() + " ";

        String min =
                job.getSalaryMin() == null
                        ? ""
                        : job.getSalaryMin().toPlainString();

        String max =
                job.getSalaryMax() == null
                        ? ""
                        : job.getSalaryMax().toPlainString();

        if (!min.isEmpty() && !max.isEmpty()) {

            return escapeHtml(
                    currency + min + " - " + max
            );
        }

        return escapeHtml(
                currency + (min.isEmpty() ? max : min)
        );
    }

    // =========================================================
    // FORMAT JOB TYPE
    // =========================================================

    private String formatJobType(String type) {

        if (type == null) {
            return "";
        }

        return switch (type.toUpperCase()) {

            case "FULL_TIME" -> "Full-time";

            case "PART_TIME" -> "Part-time";

            case "INTERNSHIP" -> "Internship";

            case "CONTRACT" -> "Contract";

            default -> type;
        };
    }

    // =========================================================
    // MATCH JOB TYPE
    // =========================================================

    private boolean matchesJobType(
            String jobType,
            String selectedType) {

        if (jobType == null) {
            return false;
        }

        String normalizedType =
                jobType.toUpperCase()
                        .replace("-", "_");

        String normalizedSelected =
                selectedType.toUpperCase()
                        .replace("-", "_");

        return normalizedType.equals(
                normalizedSelected
        );
    }

    // =========================================================
    // MATCH EXPERIENCE
    // =========================================================

    private boolean matchesExperienceLevel(
            Job job,
            String selectedExperience) {

        String actualExperience =
                job.getExperienceLevel();

        if (actualExperience == null) {
            return false;
        }

        actualExperience =
                actualExperience.trim().toLowerCase();

        selectedExperience =
                selectedExperience.trim().toLowerCase();

        return switch (selectedExperience) {

            case "fresher" ->
                    actualExperience.contains("fresher");

            case "entry level" ->
                    actualExperience.contains("entry")
                            || actualExperience.contains("0-1")
                            || actualExperience.contains("0-2");

            case "1-3 years" ->
                    actualExperience.contains("1-3")
                            || actualExperience.contains("1 - 3");

            case "3+ years" ->
                    actualExperience.contains("3+")
                            || actualExperience.contains("3 or more")
                            || actualExperience.contains("3 years");

            default ->
                    actualExperience.equals(
                            selectedExperience
                    );
        };
    }

    // =========================================================
    // MATCH WORK MODE
    // =========================================================

    private boolean matchesWorkMode(
            Job job,
            String selectedWorkMode) {

        String actualWorkMode =
                job.getWorkplaceType();

        if (actualWorkMode == null) {
            return false;
        }

        actualWorkMode =
                actualWorkMode.trim().toLowerCase();

        selectedWorkMode =
                selectedWorkMode.trim().toLowerCase();

        return switch (selectedWorkMode) {

            case "on-site", "onsite" ->
                    actualWorkMode.equals("onsite")
                            || actualWorkMode.equals("on-site");

            case "remote" ->
                    actualWorkMode.equals("remote");

            case "hybrid" ->
                    actualWorkMode.equals("hybrid");

            default ->
                    actualWorkMode.equals(
                            selectedWorkMode
                    );
        };
    }

    // =========================================================
    // FIRST LETTER
    // =========================================================

    private String firstLetter(String value) {

        if (value == null || value.isBlank()) {
            return "J";
        }

        return escapeHtml(
                value.substring(0, 1).toUpperCase()
        );
    }

    // =========================================================
    // CASE-INSENSITIVE SEARCH
    // =========================================================

    private boolean containsIgnoreCase(
            String text,
            String search) {

        return text != null
                && text.toLowerCase()
                .contains(search.toLowerCase());
    }

    // =========================================================
    // PARSE QUERY
    // =========================================================

    private Map<String, String> parseQuery(
            String query) {

        Map<String, String> params =
                new java.util.HashMap<>();

        if (query == null || query.isBlank()) {
            return params;
        }

        for (String pair : query.split("&")) {

            String[] parts =
                    pair.split("=", 2);

            String key =
                    URLDecoder.decode(
                            parts[0],
                            StandardCharsets.UTF_8
                    );

            String value =
                    parts.length > 1
                            ? URLDecoder.decode(
                            parts[1],
                            StandardCharsets.UTF_8
                    )
                            : "";

            params.put(key, value);
        }

        return params;
    }

    // =========================================================
    // ESCAPE HTML
    // =========================================================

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

    // =========================================================
    // SEND RESPONSE
    // =========================================================

    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String response
    ) throws IOException {

        byte[] bytes =
                response.getBytes(
                        StandardCharsets.UTF_8
                );

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.sendResponseHeaders(
                statusCode,
                bytes.length
        );

        try (OutputStream output =
                     exchange.getResponseBody()) {

            output.write(bytes);
        }
    }
}