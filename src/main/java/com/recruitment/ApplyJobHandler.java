package com.recruitment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

public class ApplyJobHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        // Accept only POST requests.
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {

            exchange.getResponseHeaders().set("Allow", "POST");

            sendResponse(
                    exchange,
                    405,
                    "Method Not Allowed",
                    "<p>Please submit the application using the form.</p>"
            );

            return;
        }

        // Step 1: Retrieve the session ID from the cookie.
        String sessionId = getSessionId(exchange);

        // Step 2: Check whether a session ID exists.
        if (sessionId == null || sessionId.isBlank()) {

            sendLoginRequired(exchange);
            return;
        }

        // Step 3: Retrieve the session.
        SessionManager.UserSession session =
                SessionManager.getSession(sessionId);

        // Step 4: If the session is invalid, show a login message.
        if (session == null) {

            // Remove the invalid session cookie from the browser.
            exchange.getResponseHeaders().add(
                    "Set-Cookie",
                    "SESSION_ID=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax"
            );

            sendLoginRequired(exchange);
            return;
        }

        // Step 5: Only candidates can apply.
        if (session.getRole() == null
                || !"CANDIDATE".equalsIgnoreCase(session.getRole())) {

            sendResponse(
                    exchange,
                    403,
                    "Candidate Account Required",
                    """
                    <p>
                        Only logged-in candidates can apply for jobs.
                    </p>

                    <p>
                        Please log in using your candidate account.
                    </p>

                    <p>
                        <a href="/login.html"
                           class="text-blue-600 font-semibold hover:underline">
                            Login as Candidate
                        </a>
                    </p>
                    """
            );

            return;
        }

        // Step 6: Read the submitted form data.
        String requestBody = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );

        Map<String, String> formData = parseFormData(requestBody);

        String jobIdValue = formData.get("jobId");

        String coverLetter = formData.getOrDefault(
                "coverLetter",
                ""
        ).trim();

        // Step 7: Validate the job ID.
        long jobId;

        try {

            if (jobIdValue == null || jobIdValue.isBlank()) {
                throw new NumberFormatException();
            }

            jobId = Long.parseLong(jobIdValue);

            if (jobId <= 0) {
                throw new NumberFormatException();
            }

        } catch (NumberFormatException e) {

            sendResponse(
                    exchange,
                    400,
                    "Invalid Job",
                    """
                    <p>
                        The job ID is invalid. Please return to the jobs page.
                    </p>
                    """
            );

            return;
        }

        // Step 8: Validate the cover letter length.
        if (coverLetter.length() > 5000) {

            sendResponse(
                    exchange,
                    400,
                    "Invalid Cover Letter",
                    """
                    <p>
                        The cover letter cannot exceed 5000 characters.
                    </p>
                    """
            );

            return;
        }

        // Step 9: Submit the application.
        try {

            ApplicationDAO.ApplicationResult result =
                    ApplicationDAO.applyForJob(
                            session.getEmail(),
                            jobId,
                            coverLetter
                    );

            switch (result) {

                case SUCCESS:

                    sendResponse(
                            exchange,
                            200,
                            "Application Submitted",
                            """
                            <p>
                                Your application has been submitted successfully.
                            </p>

                            <p>
                                <a href="/candidate/applications.html"
                                   class="text-blue-600 font-semibold hover:underline">
                                    View My Applications
                                </a>
                            </p>

                            <p>
                                <a href="/jobs.html"
                                   class="text-blue-600 font-semibold hover:underline">
                                    Browse More Jobs
                                </a>
                            </p>
                            """
                    );

                    break;

                case ALREADY_APPLIED:

                    sendResponse(
                            exchange,
                            409,
                            "Already Applied",
                            """
                            <p>
                                You have already applied for this job.
                            </p>

                            <p>
                                <a href="/candidate/applications.html"
                                   class="text-blue-600 font-semibold hover:underline">
                                    View My Applications
                                </a>
                            </p>

                            <p>
                                <a href="/jobs.html"
                                   class="text-blue-600 font-semibold hover:underline">
                                    Browse Jobs
                                </a>
                            </p>
                            """
                    );

                    break;

                case CANDIDATE_NOT_FOUND:

                    sendResponse(
                            exchange,
                            403,
                            "Candidate Not Found",
                            """
                            <p>
                                Your candidate account could not be verified.
                            </p>

                            <p>
                                Please log in again using your candidate account.
                            </p>

                            <p>
                                <a href="/login.html"
                                   class="text-blue-600 font-semibold hover:underline">
                                    Login
                                </a>
                            </p>
                            """
                    );

                    break;

                case JOB_NOT_AVAILABLE:

                    sendResponse(
                            exchange,
                            404,
                            "Job Not Available",
                            """
                            <p>
                                This job is no longer available for applications.
                            </p>

                            <p>
                                <a href="/jobs.html"
                                   class="text-blue-600 font-semibold hover:underline">
                                    Browse Available Jobs
                                </a>
                            </p>
                            """
                    );

                    break;
            }

        } catch (SQLException e) {

            e.printStackTrace();

            sendResponse(
                    exchange,
                    500,
                    "Application Error",
                    """
                    <p>
                        Something went wrong while submitting your application.
                        Please try again later.
                    </p>
                    """
            );
        }
    }

    // Display a clear login-required page.
    private void sendLoginRequired(HttpExchange exchange)
            throws IOException {

        sendResponse(
                exchange,
                401,
                "Login Required",
                """
                <p>
                    You must log in as a candidate before applying for a job.
                </p>

                <p>
                    You can browse jobs and view job details without logging in.
                </p>

                <div class="flex flex-col sm:flex-row
                            justify-center gap-3 mt-6">

                    <a href="/login.html"
                       class="inline-block bg-blue-600 text-white
                              px-6 py-3 rounded-lg hover:bg-blue-700">
                        Login to Apply
                    </a>

                    <a href="/register.html"
                       class="inline-block border border-gray-300
                              text-gray-700 px-6 py-3 rounded-lg
                              hover:bg-gray-50">
                        Create Account
                    </a>

                </div>

                <p class="mt-4">
                    <a href="/jobs.html"
                       class="text-blue-600 font-semibold hover:underline">
                        Continue Browsing Jobs
                    </a>
                </p>
                """
        );
    }

    // Extract SESSION_ID from the request cookie.
    private String getSessionId(HttpExchange exchange) {

        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null || cookieHeader.isBlank()) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {

            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2
                    && "SESSION_ID".equals(parts[0])) {

                return parts[1];
            }
        }

        return null;
    }

    // Convert form-urlencoded data into a map.
    private Map<String, String> parseFormData(String requestBody) {

        Map<String, String> formData = new HashMap<>();

        if (requestBody == null || requestBody.isBlank()) {
            return formData;
        }

        for (String pair : requestBody.split("&")) {

            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0],
                    StandardCharsets.UTF_8
            );

            String value = parts.length > 1
                    ? URLDecoder.decode(
                    parts[1],
                    StandardCharsets.UTF_8
            )
                    : "";

            formData.put(key, value);
        }

        return formData;
    }

    // Send an HTML response.
    private void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String title,
            String message) throws IOException {

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport"
                          content="width=device-width, initial-scale=1.0">

                    <title>%s - CareerConnect</title>

                    <script src="https://cdn.tailwindcss.com"></script>
                </head>

                <body class="bg-gray-100 min-h-screen flex items-center
                             justify-center p-6">

                    <div class="bg-white rounded-xl shadow-md p-8
                                max-w-lg w-full text-center">

                        <h1 class="text-2xl font-bold text-gray-800 mb-4">
                            %s
                        </h1>

                        <div class="text-gray-600 space-y-4">
                            %s
                        </div>

                        <a href="/jobs.html"
                           class="inline-block mt-6 bg-blue-600 text-white
                                  px-6 py-3 rounded-lg hover:bg-blue-700">
                            Back to Jobs
                        </a>

                    </div>

                </body>
                </html>
                """.formatted(
                escapeHtml(title),
                escapeHtml(title),
                message
        );

        byte[] response = html.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "text/html; charset=UTF-8"
        );

        exchange.getResponseHeaders().set(
                "X-Content-Type-Options",
                "nosniff"
        );

        exchange.getResponseHeaders().set(
                "Cache-Control",
                "no-store"
        );

        exchange.sendResponseHeaders(statusCode, response.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response);
        }
    }

    // Escape text before inserting it into HTML.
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
}