package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

import static com.recruitment.PageSupport.*;

/**
 * GET  /candidate/settings.html -> settings page
 * POST /candidate/settings.html -> save a section (hidden field "section")
 */
public class CandidateSettingsHandler implements HttpHandler {

    // preference name -> default when the candidate never saved anything
    private static final Map<String, Boolean> NOTIFICATION_DEFAULTS = Map.of(
            "jobAlerts", true,
            "applicationUpdates", true,
            "recruiterMessages", true,
            "platformNews", false
    );

    private static final Map<String, Boolean> PRIVACY_DEFAULTS = Map.of(
            "profileVisibility", true,
            "contactVisibility", false
    );

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        try {
            SessionManager.UserSession session = requireRole(exchange, "CANDIDATE");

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

        String name = value(account.get("fullName"));

        String html = loadTemplate("/pages/candidate/settings.html");

        html = html.replace("{{MESSAGE}}", banner(message, success));
        html = html.replace("{{CANDIDATE_NAME}}", escapeHtml(name));
        html = html.replace("{{CANDIDATE_NAME_VALUE}}", escapeHtml(name));
        html = html.replace("{{CANDIDATE_INITIALS}}", escapeHtml(getInitials(name)));
        html = html.replace("{{CANDIDATE_EMAIL}}", escapeHtml(value(account.get("email"))));
        html = html.replace("{{CANDIDATE_PHONE}}", escapeHtml(value(account.get("phone"))));

        html = applyPrefs(html, prefs, NOTIFICATION_DEFAULTS);
        html = applyPrefs(html, prefs, PRIVACY_DEFAULTS);

        sendHtml(exchange, html);
    }

    private String applyPrefs(String html, Map<String, String> prefs,
                              Map<String, Boolean> defaults) {

        for (Map.Entry<String, Boolean> e : defaults.entrySet()) {
            html = html.replace("{{PREF_" + e.getKey() + "}}",
                    checked(SettingsDAO.flag(prefs, e.getKey(), e.getValue())));
        }

        return html;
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
                String name = form.getOrDefault("accountName", "").trim();
                String phone = form.getOrDefault("accountPhone", "").trim();

                if (name.isEmpty() || name.length() > 100) {
                    message = "Enter a name of up to 100 characters.";
                    success = false;
                } else if (phone.length() > 15) {
                    message = "Phone number can be at most 15 characters.";
                    success = false;
                } else {
                    SettingsDAO.updateAccount(session.getEmail(), name, phone);
                    message = "Account information updated.";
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

        // An unchecked checkbox is simply absent from the submitted form.
        for (String key : keys.keySet()) {
            prefs.put(key, String.valueOf(form.containsKey(key)));
        }

        SettingsDAO.savePreferences(userId, prefs);
    }
}
