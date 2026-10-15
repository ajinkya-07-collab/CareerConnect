package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

public class JobDetailsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        try {
            long jobId = extractJobId(exchange.getRequestURI());

            if (jobId <= 0) {
                sendResponse(exchange, 400, "Invalid job ID.");
                return;
            }

            JobDAO jobDAO = new JobDAO();
            Map<String, Object> job = jobDAO.getOpenJobById(jobId);

            if (job == null) {
                sendResponse(
                        exchange,
                        404,
                        "This job is unavailable or no longer accepting applications."
                );
                return;
            }

            Path templatePath = Path.of(
                    "src/main/resources/pages/job-details.html"
            );

            String html = Files.readString(
                    templatePath,
                    StandardCharsets.UTF_8
            );

            html = populateJobDetails(html, job);

            html = html.replace(
                    "{{SAVE_JOB_BUTTON}}",
                    buildSaveButton(exchange, jobId)
            );

            exchange.getResponseHeaders().set(
                    "Content-Type",
                    "text/html; charset=UTF-8"
            );

            byte[] response = html.getBytes(StandardCharsets.UTF_8);

            exchange.sendResponseHeaders(200, response.length);

            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
            }

        } catch (IllegalArgumentException e) {
            sendResponse(exchange, 400, e.getMessage());

        } catch (SQLException e) {
            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "A database error occurred while loading the job."
            );

        } catch (IOException e) {
            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "Unable to load the job details page."
            );
        }
    }

    private long extractJobId(URI uri) {

        String query = uri.getRawQuery();

        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Missing job ID.");
        }

        for (String parameter : query.split("&")) {

            String[] parts = parameter.split("=", 2);

            if (parts.length == 2 && parts[0].equals("id")) {

                String value = URLDecoder.decode(
                        parts[1],
                        StandardCharsets.UTF_8
                );

                try {
                    long id = Long.parseLong(value);

                    if (id <= 0) {
                        throw new IllegalArgumentException("Invalid job ID.");
                    }

                    return id;

                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Invalid job ID.");
                }
            }
        }

        throw new IllegalArgumentException("Missing job ID.");
    }

    // Builds the Save Job / Saved button depending on who is viewing the page.
    private String buildSaveButton(HttpExchange exchange, long jobId)
            throws SQLException {

        String buttonClass = "mt-3 block w-full rounded-lg border "
                + "border-slate-300 px-6 py-3.5 text-center font-semibold "
                + "text-dark hover:bg-slate-50";

        SessionManager.UserSession session =
                PageSupport.getSession(exchange);

        if (session == null
                || !"CANDIDATE".equalsIgnoreCase(session.getRole())) {

            return "<a href=\"/login.html\" class=\"" + buttonClass + "\">"
                    + "♡ Save Job</a>";
        }

        boolean saved = SavedJobDAO.isSaved(session.getEmail(), jobId);

        return "<form action=\"/candidate/saved-jobs.html\" method=\"post\">"
                + "<input type=\"hidden\" name=\"action\" value=\""
                + (saved ? "remove" : "save") + "\">"
                + "<input type=\"hidden\" name=\"jobId\" value=\"" + jobId + "\">"
                + "<input type=\"hidden\" name=\"returnTo\" value=\"job\">"
                + "<button type=\"submit\" class=\"" + buttonClass + "\">"
                + (saved ? "♥ Saved – click to remove" : "♡ Save Job")
                + "</button></form>";
    }

    private String populateJobDetails(
            String html,
            Map<String, Object> job) {

        String title = getValue(job, "title");
        String company = getValue(job, "companyName");
        String department = getValue(job, "department");
        String location = getValue(job, "location");

        String jobType = formatEnum(getValue(job, "jobType"));
        String workplaceType = formatEnum(getValue(job, "workplaceType"));
        String experience = getValue(job, "experienceLevel");

        String salary = formatSalary(
                job.get("salaryMin"),
                job.get("salaryMax"),
                getValue(job, "salaryCurrency"),
                job.get("salaryNegotiable")
        );

        String skills = getValue(job, "skills");

        // Replace the job ID placeholder used by the Apply Now form.
        Object jobId = job.get("jobId");

        html = html.replace(
                "{{JOB_ID}}",
                jobId == null ? "" : jobId.toString()
        );

        html = html.replace("{{JOB_TITLE}}", escapeHtml(title));
        html = html.replace("{{COMPANY_NAME}}", escapeHtml(company));
        html = html.replace(
                "{{COMPANY_INITIAL}}",
                escapeHtml(getInitial(company))
        );
        html = html.replace("{{DEPARTMENT}}", escapeHtml(department));
        html = html.replace("{{LOCATION}}", escapeHtml(location));
        html = html.replace("{{JOB_TYPE}}", escapeHtml(jobType));
        html = html.replace("{{WORKPLACE_TYPE}}", escapeHtml(workplaceType));
        html = html.replace("{{EXPERIENCE}}", escapeHtml(experience));
        html = html.replace("{{SALARY}}", escapeHtml(salary));

        html = html.replace(
                "{{JOB_STATUS}}",
                escapeHtml(formatEnum(getValue(job, "jobStatus")))
        );

        html = html.replace(
                "{{SKILL_TAGS}}",
                createSkillTags(skills)
        );

        html = html.replace(
                "{{JOB_OVERVIEW}}",
                escapeHtml(getValue(job, "summary"))
        );

        html = html.replace(
                "{{RESPONSIBILITIES}}",
                createTextList(getValue(job, "description"))
        );

        html = html.replace(
                "{{REQUIREMENTS}}",
                createTextList(getValue(job, "requirements"))
        );

        html = html.replace(
                "{{PREFERRED_QUALIFICATIONS}}",
                createTextList(getValue(job, "preferredQualifications"))
        );

        html = html.replace(
                "{{MINIMUM_EDUCATION}}",
                escapeHtml(getValue(job, "minimumEducation"))
        );

        html = html.replace(
                "{{PREFERRED_DEGREES}}",
                escapeHtml(getValue(job, "preferredDegrees"))
        );

        html = html.replace(
                "{{VACANCIES}}",
                escapeHtml(getValue(job, "vacancies"))
        );

        html = html.replace(
                "{{POSTED_DATE}}",
                escapeHtml(formatDate(job.get("postedAt")))
        );

        html = html.replace(
                "{{APPLICATION_DEADLINE}}",
                escapeHtml(formatDate(job.get("applicationDeadline")))
        );

        html = html.replace(
                "{{CONTACT_EMAIL}}",
                escapeHtml(getValue(job, "contactEmail"))
        );

        // No company description field is currently available in the job map.
        html = html.replace(
                "{{COMPANY_DESCRIPTION}}",
                "Company information has not been provided."
        );

        // Similar jobs will be implemented separately.
        html = html.replace(
                "{{SIMILAR_JOBS}}",
                "<p class=\"mt-6 text-muted\">Explore more opportunities on the "
                        + "<a href=\"/jobs.html\" class=\"font-semibold text-brand\">"
                        + "Find Jobs</a> page.</p>"
        );

        return html;
    }

    private String getValue(
            Map<String, Object> data,
            String key) {

        Object value = data.get(key);

        if (value == null) {
            return "Not specified";
        }

        String result = value.toString().trim();

        return result.isEmpty() ? "Not specified" : result;
    }

    private String formatEnum(String value) {

        if (value == null || value.equals("Not specified")) {
            return "Not specified";
        }

        String formatted = value.replace('_', ' ').toLowerCase();

        StringBuilder result = new StringBuilder();

        for (String word : formatted.split(" ")) {

            if (!word.isEmpty()) {
                result.append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1))
                        .append(" ");
            }
        }

        return result.toString().trim();
    }

    private String formatSalary(
            Object minimum,
            Object maximum,
            String currency,
            Object negotiable) {

        boolean hasMinimum = minimum != null;
        boolean hasMaximum = maximum != null;

        String salary;

        if (!hasMinimum && !hasMaximum) {
            salary = "Not specified";

        } else {
            String currencySymbol = getCurrencySymbol(currency);

            if (hasMinimum && hasMaximum) {
                salary = currencySymbol + minimum
                        + " – "
                        + currencySymbol + maximum;

            } else if (hasMinimum) {
                salary = "From " + currencySymbol + minimum;

            } else {
                salary = "Up to " + currencySymbol + maximum;
            }
        }

        if (negotiable != null
                && negotiable.toString().equalsIgnoreCase("true")) {
            salary += " (Negotiable)";
        }

        return salary;
    }

    private String getCurrencySymbol(String currency) {

        if (currency == null || currency.equals("Not specified")) {
            return "";
        }

        return switch (currency.toUpperCase()) {
            case "INR" -> "₹";
            case "USD" -> "$";
            case "EUR" -> "€";
            case "GBP" -> "£";
            default -> currency + " ";
        };
    }

    private String formatDate(Object value) {

        if (value == null) {
            return "Not specified";
        }

        try {
            if (value instanceof LocalDate date) {
                return date.format(
                        DateTimeFormatter.ofPattern("dd MMM yyyy")
                );
            }

            if (value instanceof LocalDateTime dateTime) {
                return dateTime.format(
                        DateTimeFormatter.ofPattern("dd MMM yyyy")
                );
            }

            return value.toString();

        } catch (Exception e) {
            return value.toString();
        }
    }

    private String getInitial(String company) {

        if (company == null
                || company.isBlank()
                || company.equals("Not specified")) {
            return "C";
        }

        return company.substring(0, 1).toUpperCase();
    }

    private String createSkillTags(String skills) {

        if (skills == null
                || skills.isBlank()
                || skills.equals("Not specified")) {

            return "<span class=\"text-sm text-muted\">"
                    + "No skills specified"
                    + "</span>";
        }

        StringBuilder result = new StringBuilder();

        String[] skillArray = skills.split("[,;\\n]");

        for (String skill : skillArray) {

            String cleanSkill = skill.trim();

            if (!cleanSkill.isEmpty()) {

                result.append("""
                        <span class="rounded-full bg-blue-50 px-4 py-2 text-sm font-medium text-blue-700">
                        """)
                        .append(escapeHtml(cleanSkill))
                        .append("</span>");
            }
        }

        return result.toString();
    }

    private String createTextList(String text) {

        if (text == null
                || text.isBlank()
                || text.equals("Not specified")) {

            return "<p>Not specified.</p>";
        }

        String[] lines = text.split("\\r?\\n");

        StringBuilder result = new StringBuilder();

        result.append("<ul class=\"list-disc space-y-3 pl-5\">");

        for (String line : lines) {

            String cleanLine = line.trim();

            if (!cleanLine.isEmpty()) {

                // Remove common bullet characters if present.
                cleanLine = cleanLine.replaceFirst("^[•*\\-]\\s*", "");

                result.append("<li>")
                        .append(escapeHtml(cleanLine))
                        .append("</li>");
            }
        }

        result.append("</ul>");

        return result.toString();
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

    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String message) throws IOException {

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport"
                          content="width=device-width, initial-scale=1.0">
                    <title>CareerConnect</title>
                    <script src="https://cdn.tailwindcss.com"></script>
                </head>
                <body class="bg-gray-100 min-h-screen flex items-center justify-center">
                    <div class="bg-white p-8 rounded-xl shadow-md text-center max-w-lg">
                        <h1 class="text-2xl font-bold text-gray-800 mb-4">
                            CareerConnect
                        </h1>
                        <p class="text-gray-600 mb-6">
                """ + escapeHtml(message) + """
                        </p>
                        <a href="/jobs.html"
                           class="inline-block bg-blue-600 text-white px-5 py-2 rounded-lg hover:bg-blue-700">
                            Browse Jobs
                        </a>
                    </div>
                </body>
                </html>
                """;

        byte[] response = html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.sendResponseHeaders(statusCode, response.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(response);
        }
    }
}