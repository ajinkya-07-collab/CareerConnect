package com.recruitment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin-side queries for managing recruiter accounts. */
public class RecruiterAdminDAO {

    public static List<Map<String, Object>> getFilteredRecruiters(
            String search, String status, String sort) throws SQLException {

        List<Map<String, Object>> list = new ArrayList<>();

        StringBuilder sql = new StringBuilder("""
                SELECT
                    u.user_id, u.full_name, u.email, u.created_at,
                    u.account_status,
                    COALESCE(
                        NULLIF(cp.company_name, ''),
                        (SELECT j.company_name FROM jobs j
                          WHERE j.recruiter_id = u.user_id
                          ORDER BY j.posted_at DESC LIMIT 1),
                        'Not provided') AS company,
                    (SELECT COUNT(*) FROM jobs j
                      WHERE j.recruiter_id = u.user_id) AS job_count
                FROM users u
                LEFT JOIN company_profiles cp ON cp.recruiter_id = u.user_id
                WHERE u.role = 'RECRUITER'
                """);

        List<String> params = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            sql.append(" AND (u.full_name LIKE ? OR u.email LIKE ?"
                    + " OR cp.company_name LIKE ?) ");
            String like = "%" + search.trim() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }

        String dbStatus = toDbStatus(status);

        if (dbStatus != null) {
            sql.append(" AND u.account_status = ? ");
            params.add(dbStatus);
        }

        if ("oldest".equalsIgnoreCase(sort)) {
            sql.append(" ORDER BY u.created_at ASC");
        } else if ("name".equalsIgnoreCase(sort)) {
            sql.append(" ORDER BY u.full_name ASC");
        } else {
            sql.append(" ORDER BY u.created_at DESC");
        }

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> r = new HashMap<>();
                    r.put("userId", rs.getLong("user_id"));
                    r.put("fullName", rs.getString("full_name"));
                    r.put("email", rs.getString("email"));
                    r.put("createdAt", rs.getTimestamp("created_at"));
                    r.put("accountStatus", rs.getString("account_status"));
                    r.put("company", rs.getString("company"));
                    r.put("jobCount", rs.getInt("job_count"));
                    list.add(r);
                }
            }
        }

        return list;
    }

    /** Returns total / active / pending / blocked counts. */
    public static Map<String, Integer> getStats() throws SQLException {

        Map<String, Integer> stats = new HashMap<>();
        stats.put("total", 0);
        stats.put("active", 0);
        stats.put("pending", 0);
        stats.put("blocked", 0);

        String sql = """
                SELECT account_status, COUNT(*) AS c
                FROM users
                WHERE role = 'RECRUITER'
                GROUP BY account_status
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            int total = 0;

            while (rs.next()) {
                int c = rs.getInt("c");
                total += c;

                switch (rs.getString("account_status")) {
                    case "ACTIVE" -> stats.put("active", c);
                    case "PENDING" -> stats.put("pending", c);
                    case "BLOCKED" -> stats.put("blocked", c);
                    default -> { }
                }
            }

            stats.put("total", total);
        }

        return stats;
    }

    public static boolean updateStatus(long userId, String status)
            throws SQLException {

        if (!status.equals("ACTIVE")
                && !status.equals("PENDING")
                && !status.equals("BLOCKED")) {
            return false;
        }

        String sql = """
                UPDATE users SET account_status = ?
                WHERE user_id = ? AND role = 'RECRUITER'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, status);
            ps.setLong(2, userId);

            return ps.executeUpdate() == 1;
        }
    }

    private static String toDbStatus(String status) {

        if (status == null) {
            return null;
        }

        return switch (status.toLowerCase()) {
            case "active", "verified" -> "ACTIVE";
            case "pending" -> "PENDING";
            case "suspended", "blocked" -> "BLOCKED";
            default -> null;
        };
    }
}
