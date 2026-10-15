package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.recruitment.PageSupport.*;

/**
 * GET  /recruiter/company-profile.html -> show the saved company profile
 * POST /recruiter/company-profile.html -> validate and save it
 */
public class RecruiterCompanyProfileHandler implements HttpHandler {

    private static final List<String> TEXT_FIELDS = List.of(
            "companyName", "tagline", "description", "industry",
            "companySize", "founded", "companyType", "website",
            "linkedin", "facebook", "twitter", "country", "state",
            "city", "postalCode", "address", "contactName",
            "designation", "contactEmail", "phone"
    );

    // Fields counted towards the "profile completion" bar.
    private static final List<String> COMPLETION_FIELDS = List.of(
            "companyName", "tagline", "description", "industry",
            "companySize", "founded", "companyType", "website",
            "country", "state", "city", "address",
            "contactName", "designation", "contactEmail", "phone"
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
                Map<String, String> q = parseQuery(exchange);
                Map<String, String> profile = CompanyProfileDAO.getProfile(session.getEmail());

                String message = "1".equals(q.get("saved"))
                        ? banner("Company profile saved.", true) : "";

                showPage(exchange, session, profile, message);

            } else if ("POST".equalsIgnoreCase(method)) {
                save(exchange, session);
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

    private void save(HttpExchange exchange, SessionManager.UserSession session)
            throws IOException, SQLException {

        Map<String, String> raw = readFormBody(exchange);
        Map<String, String> f = new HashMap<>();

        for (String field : TEXT_FIELDS) {
            f.put(field, raw.getOrDefault(field, "").trim());
        }

        String error = validate(f);

        if (error != null) {
            showPage(exchange, session, f, banner(error, false));
            return;
        }

        CompanyProfileDAO.saveProfile(session.getEmail(), f);

        redirect(exchange, "/recruiter/company-profile.html?saved=1");
    }

    private String validate(Map<String, String> f) {

        if (f.get("companyName").isEmpty()) {
            return "Company name is required.";
        }

        if (f.get("companyName").length() > 150) {
            return "Company name can be at most 150 characters.";
        }

        if (f.get("tagline").length() > 200) {
            return "Tagline can be at most 200 characters.";
        }

        if (f.get("description").length() > 5000) {
            return "Description can be at most 5000 characters.";
        }

        String founded = f.get("founded");

        if (!founded.isEmpty()) {
            try {
                int year = Integer.parseInt(founded);

                if (year < 1800 || year > Year.now().getValue()) {
                    return "Enter a realistic founding year.";
                }
            } catch (NumberFormatException e) {
                return "Founded year must be a number.";
            }
        }

        for (String urlField : List.of("website", "linkedin", "facebook", "twitter")) {
            String url = f.get(urlField);

            if (!url.isEmpty()
                    && (url.length() > 255
                    || !(url.startsWith("http://") || url.startsWith("https://")))) {
                return "Links must start with http:// or https://.";
            }
        }

        String email = f.get("contactEmail");

        if (!email.isEmpty() && (!email.contains("@") || email.length() > 150)) {
            return "Enter a valid contact email.";
        }

        if (f.get("phone").length() > 20 || f.get("postalCode").length() > 20) {
            return "Phone or postal code is too long.";
        }

        if (f.get("address").length() > 255 || f.get("state").length() > 100
                || f.get("city").length() > 100
                || f.get("contactName").length() > 100
                || f.get("designation").length() > 100) {
            return "One of the fields is too long.";
        }

        return null;
    }

    private void showPage(HttpExchange exchange,
                          SessionManager.UserSession session,
                          Map<String, String> values,
                          String message)
            throws IOException, SQLException {

        String recruiterName = UserDAO.getUserFullName(session.getEmail());
        String companyName = values.getOrDefault("companyName", "").trim();

        if (companyName.isEmpty()) {
            companyName = "Your Company";
        }

        String html = loadTemplate("/pages/recruiter/company-profile.html");

        html = html.replace("{{MESSAGE}}", message);
        html = html.replace("{{COMPANY_NAME}}", escapeHtml(companyName));
        html = html.replace("{{COMPANY_INITIALS}}", escapeHtml(getInitials(companyName)));
        html = html.replace("{{RECRUITER_INITIALS}}", escapeHtml(getInitials(recruiterName)));

        for (String field : TEXT_FIELDS) {
            html = html.replace("{{F_" + field + "}}",
                    escapeHtml(values.getOrDefault(field, "")));
        }

        for (String select : List.of("industry", "companySize", "companyType", "country")) {
            html = selectOption(html, select, values.getOrDefault(select, ""));
        }

        int filled = 0;

        for (String field : COMPLETION_FIELDS) {
            if (!values.getOrDefault(field, "").isBlank()) {
                filled++;
            }
        }

        html = html.replace("{{COMPLETION}}",
                String.valueOf(filled * 100 / COMPLETION_FIELDS.size()));

        // Preview card
        String industry = values.getOrDefault("industry", "");
        String city = values.getOrDefault("city", "");
        String state = values.getOrDefault("state", "");

        StringBuilder meta = new StringBuilder(industry);
        String place = (city + (city.isEmpty() || state.isEmpty() ? "" : ", ") + state);

        if (!place.isEmpty()) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            meta.append(place);
        }

        String tagline = values.getOrDefault("tagline", "");
        String description = values.getOrDefault("description", "");
        String previewText = !tagline.isEmpty() ? tagline : description;

        html = html.replace("{{PREVIEW_META}}",
                escapeHtml(meta.length() == 0 ? "Industry and location not set yet" : meta.toString()));
        html = html.replace("{{PREVIEW_TEXT}}",
                escapeHtml(previewText.isEmpty()
                        ? "Add a tagline and description to see how your profile will look."
                        : previewText));

        sendHtml(exchange, html);
    }

    /** Marks the matching <option> of <select name="..."> as selected. */
    private String selectOption(String html, String selectName, String chosen) {

        if (chosen == null || chosen.isBlank()) {
            return html;
        }

        Pattern selectPattern = Pattern.compile(
                "(<select[^>]*name=\"" + Pattern.quote(selectName) + "\"[^>]*>)(.*?)(</select>)",
                Pattern.DOTALL);

        Matcher m = selectPattern.matcher(html);

        if (!m.find()) {
            return html;
        }

        Pattern optionPattern = Pattern.compile("<option(?:\\s+value=\"([^\"]*)\")?>([^<]*)</option>");
        Matcher om = optionPattern.matcher(m.group(2));

        StringBuilder options = new StringBuilder();
        int last = 0;

        while (om.find()) {
            options.append(m.group(2), last, om.start());

            String optionValue = om.group(1) != null ? om.group(1) : om.group(2).trim();
            String text = om.group(2);

            if (optionValue.equals(chosen)) {
                options.append("<option")
                        .append(om.group(1) != null ? " value=\"" + om.group(1) + "\"" : "")
                        .append(" selected>").append(text).append("</option>");
            } else {
                options.append(om.group());
            }

            last = om.end();
        }

        options.append(m.group(2).substring(last));

        return html.substring(0, m.start())
                + m.group(1) + options + m.group(3)
                + html.substring(m.end());
    }
}
