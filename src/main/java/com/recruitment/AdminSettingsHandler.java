package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

import static com.recruitment.PageSupport.*;

/**
 * GET  /admin/settings.html  -> show settings
 * POST /admin/settings.html  -> save one section (hidden field "section")
 */
public class AdminSettingsHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        try {
            SessionManager.UserSession session = requireRole(exchange, "ADMIN");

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
        Map<String, String> platform = SettingsDAO.getPlatformSettings();

        String name = value(account.get("fullName"));

        String html = loadTemplate("/pages/admin/settings.html");

        html = html.replace("{{MESSAGE}}", banner(message, success));
        html = html.replace("{{ADMIN_NAME}}", escapeHtml(name));
        html = html.replace("{{ADMIN_NAME_VALUE}}", escapeHtml(name));
        html = html.replace("{{ADMIN_INITIALS}}", escapeHtml(getInitials(name)));
        html = html.replace("{{ADMIN_EMAIL}}", escapeHtml(value(account.get("email"))));
        html = html.replace("{{ADMIN_PHONE}}", escapeHtml(value(account.get("phone"))));

        html = html.replace("{{NOTIFY_RECRUITERS}}",
                checked(SettingsDAO.flag(prefs, "notifyRecruiters", true)));
        html = html.replace("{{NOTIFY_JOBS}}",
                checked(SettingsDAO.flag(prefs, "notifyJobs", true)));
        html = html.replace("{{NOTIFY_REPORTS}}",
                checked(SettingsDAO.flag(prefs, "notifyReports", false)));

        String approval = platform.getOrDefault("jobApproval", "automatic");

        html = html.replace("{{PLATFORM_NAME}}",
                escapeHtml(platform.getOrDefault("platformName", "CareerConnect")));
        html = html.replace("{{SUPPORT_EMAIL}}",
                escapeHtml(platform.getOrDefault("supportEmail", "")));
        html = html.replace("{{APPROVAL_MANUAL}}", selected(approval.equals("manual")));
        html = html.replace("{{APPROVAL_AUTO}}", selected(!approval.equals("manual")));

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

            case "profile" -> {
                String name = form.getOrDefault("adminName", "").trim();
                String phone = form.getOrDefault("adminPhone", "").trim();

                if (name.isEmpty() || name.length() > 100) {
                    message = "Enter a name of up to 100 characters.";
                    success = false;
                } else if (phone.length() > 15) {
                    message = "Phone number can be at most 15 characters.";
                    success = false;
                } else {
                    SettingsDAO.updateAccount(session.getEmail(), name, phone);
                    message = "Profile updated.";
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
                long userId = ((Number) SettingsDAO
                        .getAccount(session.getEmail()).get("userId")).longValue();

                Map<String, String> prefs = new HashMap<>();
                prefs.put("notifyRecruiters", String.valueOf(form.containsKey("recruiterNotifications")));
                prefs.put("notifyJobs", String.valueOf(form.containsKey("jobNotifications")));
                prefs.put("notifyReports", String.valueOf(form.containsKey("reportNotifications")));

                SettingsDAO.savePreferences(userId, prefs);
                message = "Notification preferences saved.";
            }

            case "platform" -> {
                String platformName = form.getOrDefault("platformName", "").trim();
                String supportEmail = form.getOrDefault("supportEmail", "").trim();
                String approval = form.getOrDefault("jobApproval", "automatic");

                if (platformName.isEmpty() || platformName.length() > 100) {
                    message = "Platform name is required (max 100 characters).";
                    success = false;
                } else if (supportEmail.length() > 150
                        || (!supportEmail.isEmpty() && !supportEmail.contains("@"))) {
                    message = "Enter a valid support email address.";
                    success = false;
                } else {
                    Map<String, String> settings = new HashMap<>();
                    settings.put("platformName", platformName);
                    settings.put("supportEmail", supportEmail);
                    settings.put("jobApproval", approval.equals("manual") ? "manual" : "automatic");

                    SettingsDAO.savePlatformSettings(settings);
                    message = "Platform settings saved.";
                }
            }

            default -> {
                message = "Unknown settings section.";
                success = false;
            }
        }

        showPage(exchange, session, message, success);
    }
}
