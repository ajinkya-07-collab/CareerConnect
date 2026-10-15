package com.recruitment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Database access for the candidate "Saved Jobs" feature. */
public class SavedJobDAO {

    private static long candidateId(Connection con, String email)
            throws SQLException {

        String sql = """
                SELECT user_id FROM users
                WHERE email = ? AND role = 'CANDIDATE'
                """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : -1;
            }
        }
    }

    public static boolean saveJob(String email, long jobId)
            throws SQLException {

        String sql = """
                INSERT IGNORE INTO saved_jobs (candidate_id, job_id)
                SELECT ?, job_id FROM jobs WHERE job_id = ?
                """;

        try (Connection con = DBConnection.getConnection()) {

            long id = candidateId(con, email);

            if (id < 0) {
                return false;
            }

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setLong(1, id);
                ps.setLong(2, jobId);
                ps.executeUpdate();
                return true;
            }
        }
    }

    public static boolean removeJob(String email, long jobId)
            throws SQLException {

        String sql = """
                DELETE sj FROM saved_jobs sj
                JOIN users u ON u.user_id = sj.candidate_id
                WHERE u.email = ? AND sj.job_id = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email);
            ps.setLong(2, jobId);

            return ps.executeUpdate() > 0;
        }
    }

    public static boolean isSaved(String email, long jobId)
            throws SQLException {

        String sql = """
                SELECT 1 FROM saved_jobs sj
                JOIN users u ON u.user_id = sj.candidate_id
                WHERE u.email = ? AND sj.job_id = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email);
            ps.setLong(2, jobId);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public static boolean hasApplied(String email, long jobId)
            throws SQLException {

        String sql = """
                SELECT 1 FROM applications a
                JOIN users u ON u.user_id = a.candidate_id
                WHERE u.email = ? AND a.job_id = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email);
            ps.setLong(2, jobId);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Saved jobs for one candidate, optionally filtered.
     * jobType / workMode are compared after normalising "full-time" and
     * "FULL_TIME" to the same form.
     */
    public static List<Map<String, Object>> getSavedJobs(
            String email, String search, String jobType, String workMode)
            throws SQLException {

        List<Map<String, Object>> jobs = new ArrayList<>();

        StringBuilder sql = new StringBuilder("""
                SELECT
                    j.job_id, j.title, j.company_name, j.location,
                    j.job_type, j.workplace_type, j.salary_min, j.salary_max,
                    j.salary_currency, j.summary, j.skills, j.status,
                    j.application_deadline, sj.saved_at,
                    (SELECT COUNT(*) FROM applications a
                      WHERE a.job_id = j.job_id
                        AND a.candidate_id = u.user_id) AS already_applied
                FROM saved_jobs sj
                JOIN users u ON u.user_id = sj.candidate_id
                JOIN jobs  j ON j.job_id  = sj.job_id
                WHERE u.email = ?
                """);

        List<String> params = new ArrayList<>();
        params.add(email);

        if (search != null && !search.isBlank()) {
            sql.append(" AND (j.title LIKE ? OR j.company_name LIKE ?"
                    + " OR j.skills LIKE ? OR j.location LIKE ?) ");
            String like = "%" + search.trim() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }

        if (jobType != null && !jobType.isBlank()) {
            sql.append(" AND UPPER(REPLACE(j.job_type,'-','_')) = ? ");
            params.add(jobType.trim().toUpperCase().replace('-', '_'));
        }

        if (workMode != null && !workMode.isBlank()) {
            sql.append(" AND UPPER(REPLACE(j.workplace_type,'-','_')) = ? ");
            params.add(workMode.trim().toUpperCase().replace('-', '_'));
        }

        sql.append(" ORDER BY sj.saved_at DESC");

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> job = new HashMap<>();
                    job.put("jobId", rs.getLong("job_id"));
                    job.put("title", rs.getString("title"));
                    job.put("companyName", rs.getString("company_name"));
                    job.put("location", rs.getString("location"));
                    job.put("jobType", rs.getString("job_type"));
                    job.put("workplaceType", rs.getString("workplace_type"));
                    job.put("salaryMin", rs.getBigDecimal("salary_min"));
                    job.put("salaryMax", rs.getBigDecimal("salary_max"));
                    job.put("salaryCurrency", rs.getString("salary_currency"));
                    job.put("summary", rs.getString("summary"));
                    job.put("skills", rs.getString("skills"));
                    job.put("status", rs.getString("status"));
                    job.put("deadline", rs.getDate("application_deadline"));
                    job.put("savedAt", rs.getTimestamp("saved_at"));
                    job.put("applied", rs.getInt("already_applied") > 0);
                    jobs.add(job);
                }
            }
        }

        return jobs;
    }

    /** Totals for the three summary cards: [total, fullTime, internship]. */
    public static int[] getCounts(String email) throws SQLException {

        String sql = """
                SELECT
                    COUNT(*) AS total,
                    COALESCE(SUM(UPPER(REPLACE(j.job_type,'-','_'))
                                 = 'FULL_TIME'), 0) AS full_time,
                    COALESCE(SUM(UPPER(REPLACE(j.job_type,'-','_'))
                                 = 'INTERNSHIP'), 0) AS internship
                FROM saved_jobs sj
                JOIN users u ON u.user_id = sj.candidate_id
                JOIN jobs  j ON j.job_id  = sj.job_id
                WHERE u.email = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new int[]{
                            rs.getInt("total"),
                            rs.getInt("full_time"),
                            rs.getInt("internship")
                    };
                }
            }
        }

        return new int[]{0, 0, 0};
    }
}
