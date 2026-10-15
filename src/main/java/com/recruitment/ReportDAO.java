package com.recruitment;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Aggregate queries for admin/reports.html. All take an inclusive date range. */
public class ReportDAO {

    private static int count(String sql, LocalDate from, LocalDate to)
            throws SQLException {

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setDate(1, Date.valueOf(from));
            ps.setDate(2, Date.valueOf(to));

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public static int newCandidates(LocalDate from, LocalDate to)
            throws SQLException {
        return count("""
                SELECT COUNT(*) FROM users
                WHERE role='CANDIDATE' AND DATE(created_at) BETWEEN ? AND ?
                """, from, to);
    }

    public static int newRecruiters(LocalDate from, LocalDate to)
            throws SQLException {
        return count("""
                SELECT COUNT(*) FROM users
                WHERE role='RECRUITER' AND DATE(created_at) BETWEEN ? AND ?
                """, from, to);
    }

    public static int jobsPosted(LocalDate from, LocalDate to)
            throws SQLException {
        return count("""
                SELECT COUNT(*) FROM jobs
                WHERE DATE(posted_at) BETWEEN ? AND ?
                """, from, to);
    }

    public static int applications(LocalDate from, LocalDate to)
            throws SQLException {
        return count("""
                SELECT COUNT(*) FROM applications
                WHERE DATE(applied_at) BETWEEN ? AND ?
                """, from, to);
    }

    /** Application status -> count, in a fixed order. */
    public static Map<String, Integer> applicationsByStatus(
            LocalDate from, LocalDate to) throws SQLException {

        Map<String, Integer> result = new LinkedHashMap<>();
        result.put("APPLIED", 0);
        result.put("UNDER_REVIEW", 0);
        result.put("SHORTLISTED", 0);
        result.put("REJECTED", 0);

        String sql = """
                SELECT status, COUNT(*) AS c FROM applications
                WHERE DATE(applied_at) BETWEEN ? AND ?
                GROUP BY status
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setDate(1, Date.valueOf(from));
            ps.setDate(2, Date.valueOf(to));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("status"), rs.getInt("c"));
                }
            }
        }

        return result;
    }

    /** Department (or "Other") -> number of jobs posted in range. */
    public static Map<String, Integer> jobsByDepartment(
            LocalDate from, LocalDate to) throws SQLException {

        Map<String, Integer> result = new LinkedHashMap<>();

        String sql = """
                SELECT COALESCE(NULLIF(department,''), 'other') AS dept,
                       COUNT(*) AS c
                FROM jobs
                WHERE DATE(posted_at) BETWEEN ? AND ?
                GROUP BY dept
                ORDER BY c DESC
                LIMIT 6
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setDate(1, Date.valueOf(from));
            ps.setDate(2, Date.valueOf(to));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("dept"), rs.getInt("c"));
                }
            }
        }

        return result;
    }

    /** Last 6 calendar months: label ("2026-10") -> [applications, jobs]. */
    public static Map<String, int[]> monthlyActivity() throws SQLException {

        Map<String, int[]> months = new LinkedHashMap<>();
        LocalDate first = LocalDate.now().withDayOfMonth(1).minusMonths(5);

        for (int i = 0; i < 6; i++) {
            months.put(first.plusMonths(i).toString().substring(0, 7),
                    new int[]{0, 0});
        }

        String appSql = """
                SELECT DATE_FORMAT(applied_at,'%Y-%m') AS m, COUNT(*) AS c
                FROM applications WHERE applied_at >= ? GROUP BY m
                """;
        String jobSql = """
                SELECT DATE_FORMAT(posted_at,'%Y-%m') AS m, COUNT(*) AS c
                FROM jobs WHERE posted_at >= ? GROUP BY m
                """;

        try (Connection con = DBConnection.getConnection()) {

            fillMonths(con, appSql, first, months, 0);
            fillMonths(con, jobSql, first, months, 1);
        }

        return months;
    }

    private static void fillMonths(
            Connection con, String sql, LocalDate first,
            Map<String, int[]> months, int slot) throws SQLException {

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(first));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int[] arr = months.get(rs.getString("m"));

                    if (arr != null) {
                        arr[slot] = rs.getInt("c");
                    }
                }
            }
        }
    }

    /** Top recruiters by jobs posted within the range. */
    public static List<Map<String, Object>> recruiterActivity(
            LocalDate from, LocalDate to) throws SQLException {

        List<Map<String, Object>> rows = new ArrayList<>();

        String sql = """
                SELECT u.full_name,
                       COALESCE(NULLIF(cp.company_name,''), '—') AS company,
                       COUNT(DISTINCT j.job_id) AS jobs_posted,
                       COUNT(a.application_id) AS apps_received,
                       COALESCE(SUM(a.status = 'SHORTLISTED'), 0) AS shortlisted
                FROM users u
                LEFT JOIN company_profiles cp ON cp.recruiter_id = u.user_id
                JOIN jobs j ON j.recruiter_id = u.user_id
                     AND DATE(j.posted_at) BETWEEN ? AND ?
                LEFT JOIN applications a ON a.job_id = j.job_id
                WHERE u.role = 'RECRUITER'
                GROUP BY u.user_id, u.full_name, cp.company_name
                ORDER BY jobs_posted DESC, apps_received DESC
                LIMIT 10
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setDate(1, Date.valueOf(from));
            ps.setDate(2, Date.valueOf(to));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> r = new HashMap<>();
                    r.put("name", rs.getString("full_name"));
                    r.put("company", rs.getString("company"));
                    r.put("jobs", rs.getInt("jobs_posted"));
                    r.put("apps", rs.getInt("apps_received"));
                    r.put("shortlisted", rs.getInt("shortlisted"));
                    rows.add(r);
                }
            }
        }

        return rows;
    }
}
