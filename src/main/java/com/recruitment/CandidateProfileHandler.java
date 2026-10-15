
package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CandidateProfileHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            SessionManager.UserSession session = getSession(exchange);

            if (session == null) {
                exchange.getResponseHeaders()
                        .set("Location", "/login.html");
                exchange.sendResponseHeaders(303, -1);
                return;
            }

            if (!"CANDIDATE".equalsIgnoreCase(session.getRole())) {
                sendResponse(exchange, 403, "Access Denied");
                return;
            }

            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                showProfile(exchange, session.getEmail());
            } else if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                saveProfile(exchange, session.getEmail());
            } else {
                sendResponse(exchange, 405, "Method Not Allowed");
            }

        } catch (SQLException e) {
            e.printStackTrace();
            sendResponse(exchange, 500, "Unable to process candidate profile");
        } finally {
            exchange.close();
        }
    }

    private SessionManager.UserSession getSession(HttpExchange exchange) {
        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {
            cookie = cookie.trim();

            if (cookie.startsWith("SESSION_ID=")) {
                return SessionManager.getSession(
                        cookie.substring("SESSION_ID=".length())
                );
            }
        }

        return null;
    }

    private void showProfile(
            HttpExchange exchange,
            String email
    ) throws IOException, SQLException {

        Map<String, Object> profile =
                UserDAO.getCandidateProfile(email);

        if (profile.isEmpty()) {
            sendResponse(exchange, 404, "Candidate profile not found");
            return;
        }

        String html;

        try (InputStream input = getClass()
                .getClassLoader()
                .getResourceAsStream("pages/candidate/profile.html")) {

            if (input == null) {
                sendResponse(exchange, 404, "Profile page not found");
                return;
            }

            html = new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }

        String fullName = value(profile, "fullName");
        String savedEmail = value(profile, "email");
        String phone = value(profile, "phone");
        String course = value(profile, "course");
        String summary = value(profile, "summary");
        String skills = value(profile, "skills");
        String linkedin = value(profile, "linkedin");
        String github = value(profile, "github");

        // Update candidate information displayed on the page.
        html = html.replace("Ajinkya Temak", escapeHtml(fullName));
        html = html.replace("ajinkya@example.com", escapeHtml(savedEmail));
        html = html.replace(
                "Computer Engineering Student",
                escapeHtml(course.isBlank() ? "Candidate" : course)
        );

        // Personal information.
        html = replaceInputValue(html, "fullName", fullName);
        html = replaceInputValue(html, "email", savedEmail);
        html = replaceInputValue(html, "phone", phone);
        html = replaceInputValue(html, "linkedin", linkedin);
        html = replaceInputValue(html, "portfolio", github);

        // Restore summary and skills.
        html = replaceTextarea(html, "summary", summary);
        html = replaceTextarea(html, "skills", skills);

        // Restore saved education fields.
        String education = value(profile, "education");

        html = replaceInputValue(
                html, "degree", storedField(education, "Degree")
        );
        html = replaceInputValue(
                html, "specialization",
                storedField(education, "Specialization")
        );
        html = replaceInputValue(
                html, "college", valueOrStored(
                        profile, "college", education, "College"
                )
        );
        html = selectOption(
                html, "graduationYear",
                valueOrStored(
                        profile, "graduationYear", education, "Graduation Year"
                )
        );
        html = replaceInputValue(
                html, "cgpa", storedField(education, "CGPA")
        );
        html = selectOption(
                html, "educationLevel",
                storedField(education, "Education Level")
        );

        // Restore saved experience fields.
        String experience = value(profile, "experience");

        html = selectOption(
                html, "experienceType", storedField(experience, "Type")
        );
        html = replaceInputValue(
                html, "jobTitle", storedField(experience, "Job Title")
        );
        html = replaceInputValue(
                html, "company", storedField(experience, "Company")
        );
        html = replaceInputValue(
                html, "duration", storedField(experience, "Duration")
        );
        html = replaceTextarea(
                html, "experienceDescription",
                storedField(experience, "Description")
        );

        sendHtml(exchange, html);
    }

    private void saveProfile(
            HttpExchange exchange,
            String email
    ) throws IOException, SQLException {

        String contentType =
                exchange.getRequestHeaders().getFirst("Content-Type");

        if (contentType != null
                && contentType.toLowerCase().startsWith("multipart/form-data")) {
            sendResponse(
                    exchange,
                    400,
                    "Resume upload is not implemented yet."
            );
            return;
        }

        String body = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );

        Map<String, String> form = parseForm(body);

        Map<String, Object> existing =
                UserDAO.getCandidateProfile(email);

        if (existing.isEmpty()) {
            sendResponse(exchange, 404, "Candidate profile not found");
            return;
        }

        String fullName = submittedOrExisting(
                form, "fullName", existing, "fullName"
        );

        String phone = submittedOrExisting(
                form, "phone", existing, "phone"
        );

        String summary = submittedOrExisting(
                form, "summary", existing, "summary"
        );

        String skills = submittedOrExisting(
                form, "skills", existing, "skills"
        );

        String linkedin = submittedOrExisting(
                form, "linkedin", existing, "linkedin"
        );

        String github = submittedOrExisting(
                form, "portfolio", existing, "github"
        );

        String education = value(existing, "education");
        String experience = value(existing, "experience");

        // Save education as structured text in the existing education column.
        if (form.containsKey("degree")) {
            education =
                    "Degree: " + form.getOrDefault("degree", "") + "\n"
                            + "Specialization: "
                            + form.getOrDefault("specialization", "") + "\n"
                            + "College: " + form.getOrDefault("college", "") + "\n"
                            + "Graduation Year: "
                            + form.getOrDefault("graduationYear", "") + "\n"
                            + "CGPA: " + form.getOrDefault("cgpa", "") + "\n"
                            + "Education Level: "
                            + form.getOrDefault("educationLevel", "");
        }

        // Save experience as structured text in the existing experience column.
        if (form.containsKey("jobTitle")
                || form.containsKey("experienceType")) {
            experience =
                    "Type: " + form.getOrDefault("experienceType", "") + "\n"
                            + "Job Title: " + form.getOrDefault("jobTitle", "") + "\n"
                            + "Company: " + form.getOrDefault("company", "") + "\n"
                            + "Duration: " + form.getOrDefault("duration", "") + "\n"
                            + "Description: "
                            + form.getOrDefault("experienceDescription", "");
        }

        boolean updated = UserDAO.updateCandidateProfile(
                email,
                fullName,
                phone,
                summary,
                skills,
                education,
                experience,
                linkedin,
                github
        );

        if (!updated) {
            sendResponse(exchange, 500, "Profile could not be saved");
            return;
        }

        exchange.getResponseHeaders().set(
                "Location",
                "/candidate/profile.html?updated=1"
        );

        exchange.sendResponseHeaders(303, -1);
    }

    private Map<String, String> parseForm(String body) {
        Map<String, String> form = new HashMap<>();

        if (body == null || body.isEmpty()) {
            return form;
        }

        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0], StandardCharsets.UTF_8
            );

            String fieldValue = parts.length > 1
                    ? URLDecoder.decode(
                    parts[1], StandardCharsets.UTF_8
            )
                    : "";

            form.put(key, fieldValue);
        }

        return form;
    }

    private String submittedOrExisting(
            Map<String, String> form,
            String formKey,
            Map<String, Object> existing,
            String existingKey
    ) {
        return form.containsKey(formKey)
                ? form.get(formKey)
                : value(existing, existingKey);
    }

    private String value(
            Map<String, Object> profile,
            String key
    ) {
        Object result = profile.get(key);
        return result == null ? "" : result.toString();
    }

    private String valueOrStored(
            Map<String, Object> profile,
            String key,
            String storedText,
            String storedLabel
    ) {
        String result = value(profile, key);

        return result.isBlank()
                ? storedField(storedText, storedLabel)
                : result;
    }

    private String storedField(String text, String label) {
        if (text == null || text.isBlank()) {
            return "";
        }

        String prefix = label + ":";

        for (String line : text.split("\\R")) {
            String trimmed = line.trim();

            if (trimmed.startsWith(prefix)) {
                return trimmed.substring(prefix.length()).trim();
            }
        }

        return "";
    }

    private String replaceInputValue(
            String html,
            String id,
            String value
    ) {
        String regex =
                "(<input\\b(?=[^>]*\\bid=\"" + Pattern.quote(id)
                        + "\")[^>]*\\bvalue=\")[^\"]*(\")";

        Matcher matcher = Pattern.compile(
                regex, Pattern.DOTALL
        ).matcher(html);

        return matcher.replaceFirst(match ->
                match.group(1) + escapeHtml(value) + match.group(2)
        );
    }

    private String replaceTextarea(
            String html,
            String id,
            String value
    ) {
        String regex =
                "(<textarea\\b(?=[^>]*\\bid=\"" + Pattern.quote(id)
                        + "\")[^>]*>).*?(</textarea>)";

        Matcher matcher = Pattern.compile(
                regex, Pattern.DOTALL
        ).matcher(html);

        return matcher.replaceFirst(match ->
                match.group(1) + escapeHtml(value) + match.group(2)
        );
    }

    private String selectOption(
            String html,
            String id,
            String selectedValue
    ) {
        if (selectedValue == null || selectedValue.isBlank()) {
            return html;
        }

        String selectRegex =
                "(<select\\b(?=[^>]*\\bid=\"" + Pattern.quote(id)
                        + "\")[^>]*>)(.*?)(</select>)";

        Matcher selectMatcher = Pattern.compile(
                selectRegex, Pattern.DOTALL
        ).matcher(html);

        if (!selectMatcher.find()) {
            return html;
        }

        String options = selectMatcher.group(2);

        // Remove the previous selected attribute from all options.
        options = options.replaceAll(
                "\\s+selected(?:\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+))?",
                ""
        );

        String optionRegex = "<option\\b([^>]*)>(.*?)</option>";

        Matcher optionMatcher = Pattern.compile(
                optionRegex, Pattern.DOTALL
        ).matcher(options);

        StringBuffer updatedOptions = new StringBuffer();

        while (optionMatcher.find()) {
            String attributes = optionMatcher.group(1);
            String label = optionMatcher.group(2).trim();

            Matcher valueMatcher = Pattern.compile(
                    "\\bvalue\\s*=\\s*([\"'])(.*?)\\1",
                    Pattern.DOTALL
            ).matcher(attributes);

            String optionValue = valueMatcher.find()
                    ? valueMatcher.group(2)
                    : label;

            if (optionValue.equals(selectedValue)) {
                attributes += " selected";
            }

            optionMatcher.appendReplacement(
                    updatedOptions,
                    Matcher.quoteReplacement(
                            "<option" + attributes + ">"
                                    + label + "</option>"
                    )
            );
        }

        optionMatcher.appendTail(updatedOptions);

        String replacement =
                selectMatcher.group(1)
                        + updatedOptions
                        + selectMatcher.group(3);

        return selectMatcher.replaceFirst(
                Matcher.quoteReplacement(replacement)
        );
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

    private void sendHtml(
            HttpExchange exchange,
            String html
    ) throws IOException {

        byte[] content = html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.sendResponseHeaders(200, content.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(content);
        }
    }

    private void sendResponse(
            HttpExchange exchange,
            int status,
            String message
    ) throws IOException {

        byte[] response = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, response.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(response);
        }
    }
}
