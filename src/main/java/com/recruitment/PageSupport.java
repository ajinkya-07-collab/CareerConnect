package com.recruitment;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Shared helper methods used by the newer handlers (settings, saved jobs,
 * company profile, admin recruiters and reports) so the same session,
 * template, form-parsing and escaping code is not copied into every class.
 */
public final class PageSupport {

    private PageSupport() {
    }

    // ---------------- SESSION ----------------

    public static SessionManager.UserSession getSession(HttpExchange exchange) {

        String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {
            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2 && parts[0].equals("SESSION_ID")) {
                return SessionManager.getSession(parts[1]);
            }
        }

        return null;
    }

    /**
     * Returns the session if the user is logged in with the required role.
     * Otherwise sends a redirect / 403 and returns null.
     */
    public static SessionManager.UserSession requireRole(
            HttpExchange exchange, String role) throws IOException {

        SessionManager.UserSession session = getSession(exchange);

        if (session == null) {
            redirect(exchange, "/login.html");
            return null;
        }

        if (!role.equalsIgnoreCase(session.getRole())) {
            sendText(exchange, 403, "403 - You are not authorized to access this page.");
            return null;
        }

        return session;
    }

    // ---------------- REQUEST PARSING ----------------

    public static Map<String, String> parseForm(String data) {

        Map<String, String> params = new HashMap<>();

        if (data == null || data.isBlank()) {
            return params;
        }

        for (String pair : data.split("&")) {
            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length > 1
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8)
                    : "";

            params.put(key, value);
        }

        return params;
    }

    public static Map<String, String> readFormBody(HttpExchange exchange)
            throws IOException {

        String body = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );

        return parseForm(body);
    }

    public static Map<String, String> parseQuery(HttpExchange exchange) {
        return parseForm(exchange.getRequestURI().getRawQuery());
    }

    // ---------------- TEMPLATES / RESPONSES ----------------

    /** Loads an HTML template from the classpath, e.g. "/pages/admin/users.html". */
    public static String loadTemplate(String path) throws IOException {

        try (InputStream in = PageSupport.class.getResourceAsStream(path)) {

            if (in == null) {
                throw new IOException("Template not found: " + path);
            }

            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static void sendHtml(HttpExchange exchange, String html)
            throws IOException {

        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set("Content-Type", "text/html; charset=UTF-8");
        exchange.getResponseHeaders()
                .set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, bytes.length);

        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    public static void sendText(HttpExchange exchange, int status, String message)
            throws IOException {

        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);

        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    public static void redirect(HttpExchange exchange, String location)
            throws IOException {

        exchange.getResponseHeaders().set("Location", location);
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    // ---------------- FORMATTING ----------------

    public static String escapeHtml(String value) {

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

    public static String value(Object o) {
        return o == null ? "" : o.toString();
    }

    public static String getInitials(String name) {

        if (name == null || name.isBlank()) {
            return "U";
        }

        String[] parts = name.trim().split("\\s+");

        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }

        return (parts[0].substring(0, 1)
                + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    public static String checked(boolean on) {
        return on ? "checked" : "";
    }

    public static String selected(boolean on) {
        return on ? "selected" : "";
    }

    /** Turns "FULL_TIME" / "full-time" into "Full Time". */
    public static String prettyEnum(String raw) {

        if (raw == null || raw.isBlank()) {
            return "";
        }

        String[] words = raw.trim().replace('_', ' ').replace('-', ' ')
                .toLowerCase().split("\\s+");

        StringBuilder sb = new StringBuilder();

        for (String w : words) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }

        return sb.toString();
    }

    /** Simple banner shown at the top of a page after a save / error. */
    public static String banner(String message, boolean success) {

        if (message == null || message.isBlank()) {
            return "";
        }

        String colours = success
                ? "bg-green-50 border-green-200 text-green-800"
                : "bg-red-50 border-red-200 text-red-800";

        return "<div class=\"mb-6 rounded-xl border px-4 py-3 text-sm font-medium "
                + colours + "\">" + escapeHtml(message) + "</div>";
    }
}
