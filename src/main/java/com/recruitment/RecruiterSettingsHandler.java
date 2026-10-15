package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

import static com.recruitment.PageSupport.*;

/**
 * GET  /recruiter/settings.html -> settings page
 * POST /recruiter/settings.html -> save a section (hidden field "section")
 */
public class RecruiterSettingsHandler implements HttpHandler {

    private static final Map<String, Boolean> NOTIFICATION_DEFAULTS = Map.of(
            "newApplications", true,
            "candidateUpdates", true,
            "jobReminders", true,
            "platformAnnouncements", false
    );

    private static final Map<String, Boolean> PRIVACY_DEFAULTS = Map.of(
            "companyVisibility", true,
            "displayContact", false
    );

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        try {
            SessionManager.UserSession session = requireRole(exchange, "RECRUITER");

            if (session == null) {
                return;
            }

            String method = exchange.getRequestMethod();

            if ("GET".equalsIgnoreCase(method)) {
                showPage(exchange, session, null, false);
            } else if ("POST".equalsIgnoreCase(method)) {
                saveSection(exchange, session);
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
                          SessionManager.UserSession session,
                          String message, boolean success)
            throws IOException, SQLException {

        Map<String, Object> account = SettingsDAO.getAccount(session.getEmail());
        long userId = ((Number) account.get("userId")).longValue();
        Map<String, String> prefs = SettingsDAO.getPreferences(userId);
        Map<String, String> company = CompanyProfileDAO.getProfile(session.getEmail());

        String fullName = value(account.get("fullName")).trim();
        int space = fullName.indexOf(' ');
        String first = space < 0 ? fullName : fullName.substring(0, space);
        String last = space < 0 ? "" : fullName.substring(space + 1).trim();

        String companyName = company.getOrDefault("companyName", "");

        if (companyName.isBlank()) {
            companyName = "Your Company";
        }

        String html = loadTemplate("/pages/recruiter/settings.html");

        html = html.replace("{{MESSAGE}}", banner(message, success));
        html = html.replace("{{COMPANY_NAME}}", escapeHtml(companyName));
        html = html.replace("{{COMPANY_INITIALS}}", escapeHtml(getInitials(companyName)));
        html = html.replace("{{RECRUITER_NAME}}", escapeHtml(fullName));
        html = html.replace("{{RECRUITER_INITIALS}}", escapeHtml(getInitials(fullName)));
        html = html.replace("{{FIRST_NAME}}", escapeHtml(first));
        html = html.replace("{{LAST_NAME}}", escapeHtml(last));
        html = html.replace("{{RECRUITER_EMAIL}}", escapeHtml(value(account.get("email"))));
        html = html.replace("{{PHONE}}", escapeHtml(value(account.get("phone"))));
        html = html.replace("{{DESIGNATION}}", escapeHtml(company.getOrDefault("designation", "")));

        for (Map.Entry<String, Boolean> e : NOTIFICATION_DEFAULTS.entrySet()) {
            html = html.replace("{{PREF_" + e.getKey() + "}}",
                    checked(SettingsDAO.flag(prefs, e.getKey(), e.getValue())));
        }

        for (Map.Entry<String, Boolean> e : PRIVACY_DEFAULTS.entrySet()) {
            html = html.replace("{{PREF_" + e.getKey() + "}}",
                    checked(SettingsDAO.flag(prefs, e.getKey(), e.getValue())));
        }

        sendHtml(exchange, html);
    }

    private void saveSection(HttpExchange exchange,
                             SessionManager.UserSession session)
            throws IOException, SQLException {

        Map<String, String> form = readFormBody(exchange);
        String section = form.getOrDefault("section", "");

        String message;
        boolean success = true;

        switch (section) {

            case "account" -> {
                String first = form.getOrDefault("firstName", "").trim();
                String last = form.getOrDefault("lastName", "").trim();
                String phone = form.getOrDefault("phone", "").trim();
                String designation = form.getOrDefault("designation", "").trim();
                String fullName = (first + " " + last).trim();

                if (first.isEmpty() || fullName.length() > 100) {
                    message = "Enter a first name (full name up to 100 characters).";
                    success = false;
                } else if (phone.length() > 15 || designation.length() > 100) {
                    message = "Phone (max 15) or designation (max 100) is too long.";
                    success = false;
                } else {
                    SettingsDAO.updateAccount(session.getEmail(), fullName, phone);
                    CompanyProfileDAO.updateDesignation(session.getEmail(), designation);
                    message = "Account details updated.";
                }
            }

            case "password" -> {
                SettingsDAO.PasswordResult result = SettingsDAO.changePassword(
                        session.getEmail(),
                        form.get("currentPassword"),
                        form.get("newPassword"),
                        form.get("confirmPassword"));

                success = result == SettingsDAO.PasswordResult.SUCCESS;
                message = SettingsDAO.passwordMessage(result);
            }

            case "notifications" -> {
                savePrefs(session, form, NOTIFICATION_DEFAULTS);
                message = "Notification preferences saved.";
            }

            case "privacy" -> {
                savePrefs(session, form, PRIVACY_DEFAULTS);
                message = "Privacy settings saved.";
            }

            default -> {
                message = "Unknown settings section.";
                success = false;
            }
        }

        showPage(exchange, session, message, success);
    }

    private void savePrefs(SessionManager.UserSession session,
                           Map<String, String> form,
                           Map<String, Boolean> keys) throws SQLException {

        long userId = ((Number) SettingsDAO
                .getAccount(session.getEmail()).get("userId")).longValue();

        Map<String, String> prefs = new HashMap<>();

        for (String key : keys.keySet()) {
            prefs.put(key, String.valueOf(form.containsKey(key)));
        }

        SettingsDAO.savePreferences(userId, prefs);
    }
}
