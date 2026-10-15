package com.recruitment;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {

    private static final Map<String, UserSession> sessions =
            new ConcurrentHashMap<>();

    private static final SecureRandom secureRandom =
            new SecureRandom();


    // Store information about a logged-in user
    public static class UserSession {

        private final String email;
        private final String role;

        public UserSession(String email, String role) {
            this.email = email;
            this.role = role;
        }

        public String getEmail() {
            return email;
        }

        public String getRole() {
            return role;
        }
    }


    // Create a new session for a logged-in user
    public static String createSession(String email, String role) {

        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);

        String sessionId = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        UserSession userSession = new UserSession(email, role);

        sessions.put(sessionId, userSession);

        return sessionId;
    }


    // Retrieve session information
    public static UserSession getSession(String sessionId) {

        if (sessionId == null || sessionId.isBlank()) {
            return null;
        }

        return sessions.get(sessionId);
    }


    // Remove a session when the user logs out
    public static void removeSession(String sessionId) {

        if (sessionId != null) {
            sessions.remove(sessionId);
        }
    }

}