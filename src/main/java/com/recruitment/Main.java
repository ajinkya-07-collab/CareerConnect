package com.recruitment;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class Main {

    public static void main(String[] args) throws IOException {

        // Create an HTTP server on port 8080
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

        // =====================================================
        // REGISTER BACKEND HANDLERS
        // =====================================================

        // Handle candidate registration POST requests
        server.createContext(
                "/register/submit",
                new RegistrationHandler()
        );

        // Handle login POST requests
        server.createContext(
                "/login/submit",
                new LoginHandler()
        );

        // Handle logout POST requests
        server.createContext(
                "/logout",
                new LogoutHandler()
        );

        // Handle recruiter job creation POST requests
        server.createContext(
                "/recruiter/jobs/create",
                new CreateJobHandler()
        );

        server.createContext("/recruiter/jobs.html", new RecruiterJobsHandler());

        server.createContext("/recruiter/post-job.html", new EditJobHandler());

        // Candidate public job listings
        server.createContext("/jobs.html", new PublicJobsHandler());

        server.createContext("/job-details.html", new JobDetailsHandler());

        server.createContext("/candidate/apply", new ApplyJobHandler());

        server.createContext(
                "/candidate/applications.html",
                new CandidateApplicationsHandler()
        );

        server.createContext(
                "/recruiter/applicants.html",
                new RecruiterApplicantsHandler()
        );

        server.createContext(
                "/recruiter/applicant-review.html",
                new RecruiterApplicantReviewHandler()
        );

        server.createContext(
                "/recruiter/update-application-status",
                new UpdateApplicationStatusHandler()
        );

        server.createContext(
                "/recruiter/dashboard.html",
                new RecruiterDashboardHandler()
        );

        server.createContext(
                "/admin/dashboard.html",
                new AdminDashboardHandler()
        );

        server.createContext(
                "/admin/jobs.html",
                new AdminJobsHandler()
        );

        server.createContext(
                "/admin/users.html",
                new AdminUsersHandler()
        );

        server.createContext(
                "/admin/update-candidate-status",
                new UpdateCandidateStatusHandler()
        );

        server.createContext(
                "/candidate/dashboard.html",
                new CandidateDashboardHandler()
        );
        server.createContext(
                "/candidate/profile.html",
                new CandidateProfileHandler()
        );

        // =====================================================
        // PAGES THAT WERE STATIC AND ARE NOW DATABASE-DRIVEN
        // =====================================================

        server.createContext(
                "/admin/recruiters.html",
                new AdminRecruitersHandler()
        );

        server.createContext(
                "/admin/reports.html",
                new AdminReportsHandler()
        );

        server.createContext(
                "/admin/settings.html",
                new AdminSettingsHandler()
        );

        server.createContext(
                "/candidate/saved-jobs.html",
                new CandidateSavedJobsHandler()
        );

        server.createContext(
                "/candidate/settings.html",
                new CandidateSettingsHandler()
        );

        server.createContext(
                "/recruiter/company-profile.html",
                new RecruiterCompanyProfileHandler()
        );

        server.createContext(
                "/recruiter/settings.html",
                new RecruiterSettingsHandler()
        );

        // Root handler should remain last
        server.createContext("/", Main::handleRequest);

        // =====================================================
        // START SERVER
        // =====================================================

        server.start();

        System.out.println("CareerConnect server started!");
        System.out.println("Open: http://localhost:8080");
    }


    private static void handleRequest(HttpExchange exchange)
            throws IOException {

        String path = exchange.getRequestURI().getPath();

        // Only allow GET requests for page resources
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendResponse(exchange, 405, "Method Not Allowed");
            return;
        }

        // Open the homepage when the root URL is requested
        if (path.equals("/")) {
            path = "/index.html";
        }

        // Prevent path traversal attempts
        if (path.contains("..")) {
            sendResponse(exchange, 400, "Invalid request path");
            return;
        }

        // =====================================================
        // PROTECT CANDIDATE, RECRUITER AND ADMIN PAGES
        // =====================================================

        String requiredRole = null;

        if (path.startsWith("/candidate/")) {
            requiredRole = "CANDIDATE";
        } else if (path.startsWith("/recruiter/")) {
            requiredRole = "RECRUITER";
        } else if (path.startsWith("/admin/")) {
            requiredRole = "ADMIN";
        }

        // Check whether the requested page requires login
        if (requiredRole != null) {

            // Get the session ID from the browser cookie
            String sessionId = getSessionId(exchange);

            // Retrieve the user's session
            SessionManager.UserSession userSession =
                    SessionManager.getSession(sessionId);

            // If the user has no valid session, redirect to login
            if (userSession == null) {
                redirectToLogin(exchange);
                return;
            }

            // Check whether the logged-in user's role is permitted
            if (!requiredRole.equals(userSession.getRole())) {

                sendResponse(
                        exchange,
                        403,
                        "403 - You are not authorized to access this page."
                );

                return;
            }
        }

        // =====================================================
        // LOAD REQUESTED RESOURCE
        // =====================================================

        String resourcePath;

        // CSS files are stored outside the pages folder
        if (path.startsWith("/static.css/")) {
            resourcePath = path.substring(1);
        } else {
            resourcePath = "pages" + path;
        }

        // Load the requested file from Maven resources
        try (InputStream input = Main.class
                .getClassLoader()
                .getResourceAsStream(resourcePath)) {

            if (input == null) {
                sendResponse(exchange, 404, "404 - Page Not Found");
                return;
            }

            byte[] content = input.readAllBytes();

            // Set the appropriate content type
            String contentType = getContentType(resourcePath);

            exchange.getResponseHeaders()
                    .set("Content-Type", contentType);

            exchange.sendResponseHeaders(200, content.length);

            try (OutputStream output = exchange.getResponseBody()) {
                output.write(content);
            }
        }
    }


    // =====================================================
    // READ SESSION ID FROM COOKIE
    // =====================================================

    private static String getSessionId(HttpExchange exchange) {

        String cookieHeader = exchange.getRequestHeaders()
                .getFirst("Cookie");

        if (cookieHeader == null || cookieHeader.isBlank()) {
            return null;
        }

        String[] cookies = cookieHeader.split(";");

        for (String cookie : cookies) {

            String trimmedCookie = cookie.trim();

            if (trimmedCookie.startsWith("SESSION_ID=")) {

                return trimmedCookie.substring(
                        "SESSION_ID=".length()
                );
            }
        }

        return null;
    }


    // =====================================================
    // REDIRECT USER TO LOGIN
    // =====================================================

    private static void redirectToLogin(HttpExchange exchange)
            throws IOException {

        exchange.getResponseHeaders()
                .set("Location", "/login.html");

        exchange.sendResponseHeaders(303, -1);

        exchange.close();
    }


    // =====================================================
    // CONTENT TYPE
    // =====================================================

    private static String getContentType(String path) {

        if (path.endsWith(".html")) {
            return "text/html; charset=UTF-8";
        }

        if (path.endsWith(".css")) {
            return "text/css; charset=UTF-8";
        }

        if (path.endsWith(".png")) {
            return "image/png";
        }

        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) {
            return "image/jpeg";
        }

        if (path.endsWith(".svg")) {
            return "image/svg+xml";
        }

        return "application/octet-stream";
    }


    // =====================================================
    // SEND TEXT RESPONSE
    // =====================================================

    private static void sendResponse(
            HttpExchange exchange,
            int statusCode,
            String message
    ) throws IOException {

        byte[] response = message.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders()
                .set("Content-Type", "text/plain; charset=UTF-8");

        exchange.sendResponseHeaders(statusCode, response.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(response);
        }
    }
}