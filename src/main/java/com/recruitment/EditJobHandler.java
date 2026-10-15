package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EditJobHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.getResponseHeaders().set("Allow", "GET");
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        // ---------------------------------------------
        // 1. VERIFY RECRUITER SESSION
        // ---------------------------------------------

        String sessionId = getSessionId(exchange);

        SessionManager.UserSession userSession =
                SessionManager.getSession(sessionId);

        if (userSession == null ||
                !"RECRUITER".equalsIgnoreCase(userSession.getRole())) {

            redirect(exchange, "/login.html");
            return;
        }

        // ---------------------------------------------
        // 2. READ JOB ID
        // ---------------------------------------------

        String jobIdValue = getQueryParameter(
                exchange.getRequestURI().getRawQuery(), "id");

        /*
         * IMPORTANT:
         *
         * /recruiter/post-job.html
         *          -> CREATE NEW JOB
         *
         * /recruiter/post-job.html?id=5
         *          -> EDIT EXISTING JOB
         */

        // No ID = open blank create form
        if (jobIdValue == null || jobIdValue.isBlank()) {

            Path path = Path.of(
                    "src/main/resources/pages/recruiter/post-job.html");

            String html = Files.readString(
                    path, StandardCharsets.UTF_8);

            sendHtml(exchange, 200, html);
            return;
        }

        // ---------------------------------------------
        // 3. PARSE JOB ID
        // ---------------------------------------------

        long jobId;

        try {

            jobId = Long.parseLong(jobIdValue);

            if (jobId <= 0) {
                sendResponse(exchange, 400, "Invalid job ID.");
                return;
            }

        } catch (NumberFormatException e) {

            sendResponse(exchange, 400, "Invalid job ID.");
            return;
        }

        // ---------------------------------------------
        // 4. FETCH JOB
        // ---------------------------------------------

        Map<String, Object> job =
                JobDAO.getJobByIdForRecruiter(
                        jobId,
                        userSession.getEmail());

        if (job == null) {

            sendResponse(
                    exchange,
                    404,
                    "Job not found or you do not have permission to edit it."
            );

            return;
        }

        // ---------------------------------------------
        // 5. LOAD HTML TEMPLATE
        // ---------------------------------------------

        try {

            Path path = Path.of(
                    "src/main/resources/pages/recruiter/post-job.html");

            String html = Files.readString(
                    path,
                    StandardCharsets.UTF_8);

            // -----------------------------------------
            // CHANGE PAGE TEXT
            // -----------------------------------------

            html = html.replace(
                    "Create a New Job Posting",
                    "Edit Job Posting");

            html = html.replace(
                    "Provide the details below to create your job listing.",
                    "Update the information below and save your changes.");

            html = html.replace(
                    "Post a Job</h1>",
                    "Edit Job</h1>");

            // -----------------------------------------
            // SET JOB ID
            // -----------------------------------------

            html = html.replace(
                    "id=\"job-id\" name=\"jobId\" value=\"\"",
                    "id=\"job-id\" name=\"jobId\" value=\"" +
                            escapeHtml(
                                    String.valueOf(job.get("jobId"))
                            ) +
                            "\""
            );

            // -----------------------------------------
            // TEXT INPUTS
            // -----------------------------------------

            html = setInputValue(
                    html,
                    "job-title",
                    job.get("jobTitle"));

            html = setInputValue(
                    html,
                    "company-name",
                    job.get("companyName"));

            html = setInputValue(
                    html,
                    "vacancies",
                    job.get("vacancies"));

            html = setInputValue(
                    html,
                    "country",
                    job.get("country"));

            html = setInputValue(
                    html,
                    "state",
                    job.get("state"));

            html = setInputValue(
                    html,
                    "city",
                    job.get("city"));

            html = setInputValue(
                    html,
                    "salary-min",
                    job.get("salaryMin"));

            html = setInputValue(
                    html,
                    "salary-max",
                    job.get("salaryMax"));

            html = setInputValue(
                    html,
                    "skills",
                    job.get("skills"));

            html = setInputValue(
                    html,
                    "degrees",
                    job.get("degrees"));

            html = setInputValue(
                    html,
                    "contact-email",
                    job.get("contactEmail"));

            // -----------------------------------------
            // TEXTAREAS
            // -----------------------------------------

            String description =
                    stringValue(job.get("description"));

            html = setTextareaValue(
                    html,
                    "summary",
                    extractSection(
                            description,
                            "Summary:"));

            html = setTextareaValue(
                    html,
                    "responsibilities",
                    extractSection(
                            description,
                            "Responsibilities:"));

            html = setTextareaValue(
                    html,
                    "requirements",
                    job.get("requirements"));

            html = setTextareaValue(
                    html,
                    "preferred",
                    job.get("preferred"));

            // -----------------------------------------
            // SELECT FIELDS
            // -----------------------------------------

            html = selectOption(
                    html,
                    "department",
                    stringValue(
                            job.get("department")));

            html = selectOption(
                    html,
                    "employment-type",
                    stringValue(
                            job.get("employmentType"))
                            .toLowerCase());

            html = selectOption(
                    html,
                    "work-mode",
                    stringValue(
                            job.get("workMode"))
                            .toLowerCase());

            html = selectOption(
                    html,
                    "experience",
                    stringValue(
                            job.get("experience")));

            html = selectOption(
                    html,
                    "currency",
                    stringValue(
                            job.get("currency")));

            html = selectOption(
                    html,
                    "education",
                    stringValue(
                            job.get("education")));

            html = selectOption(
                    html,
                    "job-status",
                    stringValue(
                            job.get("jobStatus"))
                            .equalsIgnoreCase("OPEN")
                            ? "active"
                            : "draft");

            // -----------------------------------------
            // DEADLINE
            // -----------------------------------------

            Object deadline = job.get("deadline");

            if (deadline != null) {

                html = setInputValue(
                        html,
                        "deadline",
                        deadline.toString());
            }

            // -----------------------------------------
            // SALARY NEGOTIABLE
            // -----------------------------------------

            if (Boolean.TRUE.equals(
                    job.get("salaryNegotiable"))) {

                html = checkCheckbox(
                        html,
                        "salary-negotiable");
            }

            // -----------------------------------------
            // UPDATE BUTTON
            // -----------------------------------------

            html = html.replace(
                    "<span id=\"submit-button-text\">Save Job</span>",
                    "<span id=\"submit-button-text\">Update Job</span>");

            sendHtml(exchange, 200, html);

        } catch (IOException e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "Unable to load the edit form.");
        }
    }

    // =================================================
    // QUERY PARAMETER
    // =================================================

    private String getQueryParameter(
            String query,
            String name) {

        if (query == null || query.isBlank()) {
            return null;
        }

        for (String parameter : query.split("&")) {

            String[] parts =
                    parameter.split("=", 2);

            String key =
                    URLDecoder.decode(
                            parts[0],
                            StandardCharsets.UTF_8);

            if (key.equals(name)
                    && parts.length == 2) {

                return URLDecoder.decode(
                        parts[1],
                        StandardCharsets.UTF_8);
            }
        }

        return null;
    }

    // =================================================
    // SET INPUT VALUE
    // =================================================

    private String setInputValue(
            String html,
            String id,
            Object value) {

        String pattern =
                "<input(?=[^>]*\\bid=\"" +
                        Pattern.quote(id) +
                        "\")[^>]*>";

        Matcher matcher =
                Pattern.compile(pattern)
                        .matcher(html);

        if (!matcher.find()) {
            return html;
        }

        String tag = matcher.group();

        String escapedValue =
                escapeHtml(
                        stringValue(value));

        if (Pattern.compile(
                        "\\bvalue=\"[^\"]*\"")
                .matcher(tag)
                .find()) {

            tag = tag.replaceFirst(
                    "\\bvalue=\"[^\"]*\"",
                    Matcher.quoteReplacement(
                            "value=\"" +
                                    escapedValue +
                                    "\""));
        } else {

            tag = tag.replaceFirst(
                    "\\s*/?>$",
                    Matcher.quoteReplacement(
                            " value=\"" +
                                    escapedValue +
                                    "\">"));
        }

        return html.substring(
                0,
                matcher.start())
                + tag
                + html.substring(
                matcher.end());
    }

    // =================================================
    // SET TEXTAREA VALUE
    // =================================================

    private String setTextareaValue(
            String html,
            String id,
            Object value) {

        String pattern =
                "(<textarea(?=[^>]*\\bid=\"" +
                        Pattern.quote(id) +
                        "\")[^>]*>)(.*?)(</textarea>)";

        Matcher matcher =
                Pattern.compile(
                                pattern,
                                Pattern.DOTALL)
                        .matcher(html);

        if (!matcher.find()) {
            return html;
        }

        String replacement =
                matcher.group(1)
                        + escapeHtml(
                        stringValue(value))
                        + matcher.group(3);

        return html.substring(
                0,
                matcher.start())
                + replacement
                + html.substring(
                matcher.end());
    }

    // =================================================
    // SELECT OPTION
    // =================================================

    private String selectOption(
            String html,
            String selectId,
            String selectedValue) {

        String pattern =
                "(<select(?=[^>]*\\bid=\"" +
                        Pattern.quote(selectId) +
                        "\")[^>]*>)(.*?)(</select>)";

        Matcher matcher =
                Pattern.compile(
                                pattern,
                                Pattern.DOTALL)
                        .matcher(html);

        if (!matcher.find()) {
            return html;
        }

        String opening =
                matcher.group(1);

        String options =
                matcher.group(2);

        String closing =
                matcher.group(3);

        // Remove previous selected attributes
        options = options.replaceAll(
                "\\s+selected(?:=\"selected\")?",
                "");

        String optionPattern =
                "<option\\s+value=\"" +
                        Pattern.quote(selectedValue) +
                        "\"";

        Matcher optionMatcher =
                Pattern.compile(optionPattern)
                        .matcher(options);

        if (optionMatcher.find()) {

            int insertPosition =
                    optionMatcher.end();

            options =
                    options.substring(
                            0,
                            insertPosition)
                            + " selected"
                            + options.substring(
                            insertPosition);
        }

        String replacement =
                opening
                        + options
                        + closing;

        return html.substring(
                0,
                matcher.start())
                + replacement
                + html.substring(
                matcher.end());
    }

    // =================================================
    // CHECK CHECKBOX
    // =================================================

    private String checkCheckbox(
            String html,
            String id) {

        String pattern =
                "<input(?=[^>]*\\bid=\"" +
                        Pattern.quote(id) +
                        "\")[^>]*>";

        Matcher matcher =
                Pattern.compile(pattern)
                        .matcher(html);

        if (!matcher.find()) {
            return html;
        }

        String tag =
                matcher.group();

        if (!tag.contains(" checked")) {

            tag = tag.replaceFirst(
                    "\\s*/?>$",
                    Matcher.quoteReplacement(
                            " checked>"));
        }

        return html.substring(
                0,
                matcher.start())
                + tag
                + html.substring(
                matcher.end());
    }

    // =================================================
    // EXTRACT DESCRIPTION SECTION
    // =================================================

    private String extractSection(
            String description,
            String heading) {

        if (description == null
                || description.isBlank()) {

            return "";
        }

        int start =
                description.indexOf(heading);

        if (start == -1) {

            return heading.equals("Summary:")
                    ? description
                    : "";
        }

        start += heading.length();

        int end =
                description.length();

        if (heading.equals("Summary:")) {

            int next =
                    description.indexOf(
                            "Responsibilities:",
                            start);

            if (next != -1) {
                end = next;
            }
        }

        return description
                .substring(start, end)
                .trim();
    }

    // =================================================
    // STRING VALUE
    // =================================================

    private String stringValue(Object value) {

        return value == null
                ? ""
                : value.toString();
    }

    // =================================================
    // ESCAPE HTML
    // =================================================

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

    // =================================================
    // SESSION ID
    // =================================================

    private String getSessionId(
            HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders()
                        .getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie :
                cookieHeader.split(";")) {

            String[] parts =
                    cookie.trim()
                            .split("=", 2);

            if (parts.length == 2
                    && parts[0]
                    .equals("SESSION_ID")) {

                return parts[1];
            }
        }

        return null;
    }

    // =================================================
    // REDIRECT
    // =================================================

    private void redirect(
            HttpExchange exchange,
            String location)
            throws IOException {

        exchange.getResponseHeaders()
                .set("Location", location);

        exchange.sendResponseHeaders(
                302,
                -1);

        exchange.close();
    }

    // =================================================
    // SEND HTML
    // =================================================

    private void sendHtml(
            HttpExchange exchange,
            int statusCode,
            String html)
            throws IOException {

        byte[] response =
                html.getBytes(
                        StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set(
                        "Content-Type",
                        "text/html; charset=UTF-8");

        exchange.sendResponseHeaders(
                statusCode,
                response.length);

        try (OutputStream os =
                     exchange.getResponseBody()) {

            os.write(response);
        }
    }

    // =================================================
    // SEND ERROR
    // =================================================

    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String message)
            throws IOException {

        byte[] response =
                message.getBytes(
                        StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set(
                        "Content-Type",
                        "text/plain; charset=UTF-8");

        exchange.sendResponseHeaders(
                statusCode,
                response.length);

        try (OutputStream os =
                     exchange.getResponseBody()) {

            os.write(response);
        }
    }
}