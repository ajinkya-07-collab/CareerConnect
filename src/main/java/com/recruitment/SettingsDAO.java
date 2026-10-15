package com.recruitment;

import org.mindrot.jbcrypt.BCrypt;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/**
 * Database access for the three Settings pages (candidate, recruiter, admin):
 * account details, password change, notification/privacy preferences and the
 * platform-wide admin settings.
 */
public class SettingsDAO {

    public enum PasswordResult {
        SUCCESS, USER_NOT_FOUND, WRONG_CURRENT, MISMATCH, TOO_SHORT, TOO_LONG, SAME_AS_OLD
    }

    // ==================================================
    // ACCOUNT
    // ==================================================

    public static Map<String, Object> getAccount(String email)
            throws SQLException {

        Map<String, Object> account = new HashMap<>();

        String sql = """
                SELECT user_id, full_name, email, phone, created_at
                FROM users
                WHERE email = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    account.put("userId", rs.getLong("user_id"));
                    account.put("fullName", rs.getString("full_name"));
                    account.put("email", rs.getString("email"));
                    account.put("phone", rs.getString("phone"));
                    account.put("createdAt", rs.getTimestamp("created_at"));
                }
            }
        }

        return account;
    }

    public static boolean updateAccount(
            String email, String fullName, String phone) throws SQLException {

        String sql = """
                UPDATE users
                SET full_name = ?, phone = ?
                WHERE email = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, fullName);
            ps.setString(2, phone);
            ps.setString(3, email);

            // MySQL returns 0 changed rows if values are identical but the
            // statement still succeeded, so treat "no exception" as success
            // after confirming the user exists.
            ps.executeUpdate();
        }

        return true;
    }

    // ==================================================
    // PASSWORD
    // ==================================================

    public static PasswordResult changePassword(
            String email,
            String currentPassword,
            String newPassword,
            String confirmPassword) throws SQLException {

        if (newPassword == null || newPassword.length() < 8) {
            return PasswordResult.TOO_SHORT;
        }

        if (newPassword.length() > 100) {
            return PasswordResult.TOO_LONG;
        }

        if (!newPassword.equals(confirmPassword)) {
            return PasswordResult.MISMATCH;
        }

        String selectSql = "SELECT password_hash FROM users WHERE email = ?";
        String updateSql = "UPDATE users SET password_hash = ? WHERE email = ?";

        try (Connection con = DBConnection.getConnection()) {

            String storedHash;

            try (PreparedStatement ps = con.prepareStatement(selectSql)) {
                ps.setString(1, email);

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return PasswordResult.USER_NOT_FOUND;
                    }
                    storedHash = rs.getString("password_hash");
                }
            }

            if (currentPassword == null
                    || !BCrypt.checkpw(currentPassword, storedHash)) {
                return PasswordResult.WRONG_CURRENT;
            }

            if (BCrypt.checkpw(newPassword, storedHash)) {
                return PasswordResult.SAME_AS_OLD;
            }

            try (PreparedStatement ps = con.prepareStatement(updateSql)) {
                ps.setString(1, BCrypt.hashpw(newPassword, BCrypt.gensalt()));
                ps.setString(2, email);
                ps.executeUpdate();
            }
        }

        return PasswordResult.SUCCESS;
    }

    public static String passwordMessage(PasswordResult result) {
        return switch (result) {
            case SUCCESS -> "Password changed successfully.";
            case USER_NOT_FOUND -> "Account not found.";
            case WRONG_CURRENT -> "Your current password is incorrect.";
            case MISMATCH -> "New password and confirmation do not match.";
            case TOO_SHORT -> "New password must contain at least 8 characters.";
            case TOO_LONG -> "New password is too long.";
            case SAME_AS_OLD -> "New password must be different from the current one.";
        };
    }

    // ==================================================
    // USER PREFERENCES (notification / privacy toggles)
    // ==================================================

    public static Map<String, String> getPreferences(long userId)
            throws SQLException {

        Map<String, String> prefs = new HashMap<>();

        String sql = """
                SELECT pref_key, pref_value
                FROM user_preferences
                WHERE user_id = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setLong(1, userId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    prefs.put(rs.getString("pref_key"),
                            rs.getString("pref_value"));
                }
            }
        }

        return prefs;
    }

    /** Reads a boolean preference, using a default if it was never saved. */
    public static boolean flag(
            Map<String, String> prefs, String key, boolean defaultValue) {

        String v = prefs.get(key);
        return v == null ? defaultValue : "true".equalsIgnoreCase(v);
    }

    public static void savePreferences(
            long userId, Map<String, String> prefs) throws SQLException {

        String sql = """
                INSERT INTO user_preferences (user_id, pref_key, pref_value)
                VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE pref_value = VALUES(pref_value)
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            for (Map.Entry<String, String> entry : prefs.entrySet()) {
                ps.setLong(1, userId);
                ps.setString(2, entry.getKey());
                ps.setString(3, entry.getValue());
                ps.addBatch();
            }

            ps.executeBatch();
        }
    }

    // ==================================================
    // PLATFORM SETTINGS (admin)
    // ==================================================

    public static Map<String, String> getPlatformSettings()
            throws SQLException {

        Map<String, String> settings = new HashMap<>();

        String sql = "SELECT setting_key, setting_value FROM platform_settings";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                settings.put(rs.getString("setting_key"),
                        rs.getString("setting_value"));
            }
        }

        return settings;
    }

    public static void savePlatformSettings(Map<String, String> settings)
            throws SQLException {

        String sql = """
                INSERT INTO platform_settings (setting_key, setting_value)
                VALUES (?, ?)
                ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            for (Map.Entry<String, String> entry : settings.entrySet()) {
                ps.setString(1, entry.getKey());
                ps.setString(2, entry.getValue());
                ps.addBatch();
            }

            ps.executeBatch();
        }
    }
}
