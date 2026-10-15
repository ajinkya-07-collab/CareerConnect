package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

public class CreateJobHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        // Only POST requests are allowed.
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            sendResponse(exchange, 405,
                    "Method Not Allowed. Please submit the job form.");
            return;
        }

        // --------------------------------------------------
        // 1. CHECK RECRUITER SESSION
        // --------------------------------------------------

        String sessionId = getSessionId(exchange);

        SessionManager.UserSession userSession =
                SessionManager.getSession(sessionId);

        if (userSession == null) {
            redirect(exchange, "/login.html");
            return;
        }

        if (!"RECRUITER".equalsIgnoreCase(userSession.getRole())) {
            sendResponse(exchange, 403,
                    "Access denied. Only recruiters can manage jobs.");
            return;
        }

        // --------------------------------------------------
        // 2. READ FORM DATA
        // --------------------------------------------------

        Map<String, String> formData;

        try {
            String requestBody = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
            );

            formData = parseFormData(requestBody);

        } catch (Exception e) {
            sendResponse(exchange, 400, "Invalid form data.");
            return;
        }

        // --------------------------------------------------
        // 3. EXTRACT FORM FIELDS
        // --------------------------------------------------

        String jobIdText = getValue(formData, "jobId");

        String title = getValue(formData, "jobTitle");
        String companyName = getValue(formData, "companyName");
        String department = getValue(formData, "department");

        String employmentType = getValue(formData, "employmentType");
        String workMode = getValue(formData, "workMode");
        String experience = getValue(formData, "experience");

        String vacanciesText = getValue(formData, "vacancies");

        String country = getValue(formData, "country");
        String state = getValue(formData, "state");
        String city = getValue(formData, "city");

        String currency = getValue(formData, "currency");
        String salaryMinText = getValue(formData, "salaryMin");
        String salaryMaxText = getValue(formData, "salaryMax");

        boolean salaryNegotiable =
                "yes".equalsIgnoreCase(
                        getValue(formData, "salaryNegotiable")
                );

        String summary = getValue(formData, "summary");
        String responsibilities =
                getValue(formData, "responsibilities");

        String requirements = getValue(formData, "requirements");
        String preferred = getValue(formData, "preferred");

        String skills = getValue(formData, "skills");
        String education = getValue(formData, "education");
        String degrees = getValue(formData, "degrees");

        String deadlineText = getValue(formData, "deadline");
        String jobStatus = getValue(formData, "jobStatus");
        String contactEmail = getValue(formData, "contactEmail");

        // --------------------------------------------------
        // 4. VALIDATE REQUIRED FIELDS
        // --------------------------------------------------

        if (title.isBlank()
                || companyName.isBlank()
                || employmentType.isBlank()
                || workMode.isBlank()
                || experience.isBlank()
                || vacanciesText.isBlank()
                || country.isBlank()
                || city.isBlank()
                || summary.isBlank()
                || responsibilities.isBlank()
                || requirements.isBlank()
                || skills.isBlank()
                || deadlineText.isBlank()) {

            sendResponse(exchange, 400,
                    "Please fill in all required fields.");
            return;
        }

        if (title.length() > 150 || companyName.length() > 150) {
            sendResponse(exchange, 400,
                    "Job title and company name must not exceed 150 characters.");
            return;
        }

        // --------------------------------------------------
        // 5. CONVERT FORM VALUES
        // --------------------------------------------------

        int vacancies;
        BigDecimal salaryMin;
        BigDecimal salaryMax;
        LocalDate applicationDeadline;

        try {
            vacancies = Integer.parseInt(vacanciesText);

            if (vacancies < 1) {
                sendResponse(exchange, 400,
                        "Number of vacancies must be at least 1.");
                return;
            }

            salaryMin = parseOptionalDecimal(salaryMinText);
            salaryMax = parseOptionalDecimal(salaryMaxText);

            if (salaryMin != null && salaryMax != null
                    && salaryMin.compareTo(salaryMax) > 0) {

                sendResponse(exchange, 400,
                        "Minimum salary cannot exceed maximum salary.");
                return;
            }

            if ((salaryMin != null && salaryMin.signum() < 0)
                    || (salaryMax != null && salaryMax.signum() < 0)) {

                sendResponse(exchange, 400,
                        "Salary cannot be negative.");
                return;
            }

            applicationDeadline = LocalDate.parse(deadlineText);

            if (applicationDeadline.isBefore(LocalDate.now())) {
                sendResponse(exchange, 400,
                        "Application deadline cannot be in the past.");
                return;
            }

        } catch (NumberFormatException | DateTimeParseException e) {
            sendResponse(exchange, 400,
                    "Please enter valid vacancy, salary, and deadline values.");
            return;
        }

        // --------------------------------------------------
        // 6. CONVERT EMPLOYMENT TYPE
        // --------------------------------------------------

        String jobType;

        switch (employmentType.toLowerCase()) {

            case "full-time":
                jobType = "FULL_TIME";
                break;

            case "part-time":
                jobType = "PART_TIME";
                break;

            case "internship":
                jobType = "INTERNSHIP";
                break;

            case "contract":
                jobType = "CONTRACT";
                break;

            default:
                sendResponse(exchange, 400,
                        "Invalid employment type.");
                return;
        }

        // --------------------------------------------------
        // 7. CONVERT WORKPLACE TYPE
        // --------------------------------------------------

        String workplaceType;

        switch (workMode.toLowerCase()) {

            case "onsite":
                workplaceType = "ONSITE";
                break;

            case "remote":
                workplaceType = "REMOTE";
                break;

            case "hybrid":
                workplaceType = "HYBRID";
                break;

            default:
                sendResponse(exchange, 400,
                        "Invalid work mode.");
                return;
        }

        // --------------------------------------------------
        // 8. CONVERT JOB STATUS
        // --------------------------------------------------

        String databaseStatus;

        switch (jobStatus.toLowerCase()) {

            case "draft":
                databaseStatus = "DRAFT";
                break;

            case "active":
                databaseStatus = "OPEN";
                break;

            default:
                sendResponse(exchange, 400,
                        "Invalid job publishing status.");
                return;
        }

        // --------------------------------------------------
        // 9. CREATE OR UPDATE JOB
        // --------------------------------------------------

        try {

            boolean saved;

            if (jobIdText.isBlank()) {

                // ------------------------------------------
                // CREATE A NEW JOB
                // ------------------------------------------

                saved = JobDAO.createJob(
                        userSession.getEmail(),
                        title,
                        companyName,
                        department,
                        jobType,
                        workplaceType,
                        experience,
                        vacancies,
                        country,
                        state,
                        city,
                        salaryMin,
                        salaryMax,
                        currency,
                        salaryNegotiable,
                        summary,
                        responsibilities,
                        requirements,
                        preferred,
                        skills,
                        education,
                        degrees,
                        applicationDeadline,
                        contactEmail,
                        databaseStatus
                );

            } else {

                // ------------------------------------------
                // UPDATE AN EXISTING JOB
                // ------------------------------------------

                long jobId;

                try {
                    jobId = Long.parseLong(jobIdText);

                    if (jobId <= 0) {
                        sendResponse(exchange, 400, "Invalid job ID.");
                        return;
                    }

                } catch (NumberFormatException e) {
                    sendResponse(exchange, 400, "Invalid job ID.");
                    return;
                }

                saved = JobDAO.updateJob(
                        jobId,
                        userSession.getEmail(),
                        title,
                        companyName,
                        department,
                        jobType,
                        workplaceType,
                        experience,
                        vacancies,
                        country,
                        state,
                        city,
                        salaryMin,
                        salaryMax,
                        currency,
                        salaryNegotiable,
                        summary,
                        responsibilities,
                        requirements,
                        preferred,
                        skills,
                        education,
                        degrees,
                        applicationDeadline,
                        contactEmail,
                        databaseStatus
                );
            }

            // ----------------------------------------------
            // HANDLE RESULT
            // ----------------------------------------------

            if (saved) {
                redirect(exchange, "/recruiter/jobs.html");
            } else {
                sendResponse(exchange, 404,
                        "Unable to save the job. It may not exist or may not belong to your account.");
            }

        } catch (SQLException e) {
            e.printStackTrace();

            sendResponse(exchange, 500,
                    "A database error occurred while saving the job.");
        }
    }

    // --------------------------------------------------
    // HELPER METHODS
    // --------------------------------------------------

    private static Map<String, String> parseFormData(String body) {

        Map<String, String> data = new HashMap<>();

        if (body == null || body.isBlank()) {
            return data;
        }

        String[] pairs = body.split("&");

        for (String pair : pairs) {

            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0],
                    StandardCharsets.UTF_8
            );

            String value = "";

            if (parts.length > 1) {
                value = URLDecoder.decode(
                        parts[1],
                        StandardCharsets.UTF_8
                );
            }

            data.put(key, value);
        }

        return data;
    }

    private static String getValue(
            Map<String, String> data,
            String key) {

        String value = data.get(key);

        return value == null ? "" : value.trim();
    }

    private static BigDecimal parseOptionalDecimal(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return new BigDecimal(value.trim());
    }

    private static String getSessionId(HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {

            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2
                    && parts[0].equals("SESSION_ID")) {
                return parts[1];
            }
        }

        return null;
    }

    private static void redirect(
            HttpExchange exchange,
            String location) throws IOException {

        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    private static void sendResponse(
            HttpExchange exchange,
            int status,
            String message) throws IOException {

        byte[] response = (
                "<!DOCTYPE html>" +
                        "<html><head><meta charset='UTF-8'>" +
                        "<title>CareerConnect</title></head>" +
                        "<body style='font-family:Arial,sans-serif;padding:40px'>" +
                        "<h2>CareerConnect</h2>" +
                        "<p>" + message + "</p>" +
                        "<p><a href='/recruiter/post-job.html'>Return to Post a Job</a></p>" +
                        "</body></html>"
        ).getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }
}