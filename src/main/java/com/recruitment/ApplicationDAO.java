package com.recruitment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ApplicationDAO {

    public enum ApplicationResult {
        SUCCESS,
        ALREADY_APPLIED,
        CANDIDATE_NOT_FOUND,
        JOB_NOT_AVAILABLE
    }

    public static ApplicationResult applyForJob(
            String candidateEmail,
            long jobId,
            String coverLetter) throws SQLException {

        String candidateQuery = """
                SELECT user_id
                FROM users
                WHERE email = ?
                  AND role = 'CANDIDATE'
                  AND account_status = 'ACTIVE'
                """;

        String jobQuery = """
                SELECT job_id
                FROM jobs
                WHERE job_id = ?
                  AND status = 'OPEN'
                  AND (
                      application_deadline IS NULL
                      OR application_deadline >= CURRENT_DATE
                  )
                """;

        String duplicateQuery = """
                SELECT application_id
                FROM applications
                WHERE candidate_id = ?
                  AND job_id = ?
                """;

        String insertQuery = """
                INSERT INTO applications
                    (candidate_id, job_id, cover_letter)
                VALUES (?, ?, ?)
                """;

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                long candidateId;

                // 1. Find the candidate
                try (PreparedStatement ps =
                             connection.prepareStatement(candidateQuery)) {

                    ps.setString(1, candidateEmail);

                    try (ResultSet rs = ps.executeQuery()) {

                        if (!rs.next()) {
                            connection.rollback();
                            return ApplicationResult.CANDIDATE_NOT_FOUND;
                        }

                        candidateId = rs.getLong("user_id");
                    }
                }

                // 2. Check whether the job is available
                try (PreparedStatement ps =
                             connection.prepareStatement(jobQuery)) {

                    ps.setLong(1, jobId);

                    try (ResultSet rs = ps.executeQuery()) {

                        if (!rs.next()) {
                            connection.rollback();
                            return ApplicationResult.JOB_NOT_AVAILABLE;
                        }
                    }
                }

                // 3. Prevent duplicate applications
                try (PreparedStatement ps =
                             connection.prepareStatement(duplicateQuery)) {

                    ps.setLong(1, candidateId);
                    ps.setLong(2, jobId);

                    try (ResultSet rs = ps.executeQuery()) {

                        if (rs.next()) {
                            connection.rollback();
                            return ApplicationResult.ALREADY_APPLIED;
                        }
                    }
                }

                // 4. Save the application
                try (PreparedStatement ps =
                             connection.prepareStatement(insertQuery)) {

                    ps.setLong(1, candidateId);
                    ps.setLong(2, jobId);
                    ps.setString(3, coverLetter);

                    ps.executeUpdate();
                }

                connection.commit();

                return ApplicationResult.SUCCESS;

            } catch (SQLException e) {

                connection.rollback();

                // Handle a duplicate application if the database
                // rejects it because of a unique constraint.
                if ("23000".equals(e.getSQLState())) {
                    return ApplicationResult.ALREADY_APPLIED;
                }

                throw e;

            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public static List<Map<String, Object>> getApplicationsByCandidate(
            String candidateEmail) throws SQLException {

        List<Map<String, Object>> applications = new ArrayList<>();

        String sql = """
            SELECT
                a.application_id,
                a.job_id,
                a.status AS application_status,
                a.applied_at,
                j.title,
                j.company_name,
                j.location,
                j.job_type
            FROM applications a
            JOIN users u ON a.candidate_id = u.user_id
            JOIN jobs j ON a.job_id = j.job_id
            WHERE u.email = ?
              AND u.role = 'CANDIDATE'
            ORDER BY a.applied_at DESC
            """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, candidateEmail);

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {

                    Map<String, Object> application = new HashMap<>();

                    application.put("applicationId",
                            rs.getLong("application_id"));

                    application.put("jobId",
                            rs.getLong("job_id"));

                    application.put("status",
                            rs.getString("application_status"));

                    application.put("appliedAt",
                            rs.getTimestamp("applied_at"));

                    application.put("title",
                            rs.getString("title"));

                    application.put("companyName",
                            rs.getString("company_name"));

                    application.put("location",
                            rs.getString("location"));

                    application.put("jobType",
                            rs.getString("job_type"));

                    applications.add(application);
                }
            }
        }

        return applications;
    }

    public static Map<String, Integer> getApplicationSummary(
            String candidateEmail) throws SQLException {

        Map<String, Integer> summary = new HashMap<>();

        String sql = """
            SELECT
                COUNT(*) AS total,
                SUM(CASE WHEN a.status = 'UNDER_REVIEW'
                    THEN 1 ELSE 0 END) AS under_review,
                SUM(CASE WHEN a.status = 'SHORTLISTED'
                    THEN 1 ELSE 0 END) AS shortlisted,
                SUM(CASE WHEN a.status = 'REJECTED'
                    THEN 1 ELSE 0 END) AS rejected
            FROM applications a
            JOIN users u ON a.candidate_id = u.user_id
            WHERE u.email = ?
              AND u.role = 'CANDIDATE'
            """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, candidateEmail);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {

                    summary.put("total", rs.getInt("total"));
                    summary.put("underReview", rs.getInt("under_review"));
                    summary.put("shortlisted", rs.getInt("shortlisted"));
                    summary.put("rejected", rs.getInt("rejected"));
                }
            }
        }

        return summary;
    }
    public static String getCandidateName(
            String candidateEmail) throws SQLException {

        String sql = """
            SELECT full_name
            FROM users
            WHERE email = ?
              AND role = 'CANDIDATE'
            """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, candidateEmail);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    return rs.getString("full_name");
                }
            }
        }

        return "Candidate";
    }
    public static List<Map<String, Object>> getApplicationsByRecruiter(
            String recruiterEmail) throws SQLException {

        List<Map<String, Object>> applications = new ArrayList<>();

        String sql = """
        SELECT
            a.application_id,
            a.job_id,
            a.status AS application_status,
            a.applied_at,
            a.cover_letter,

            u.user_id AS candidate_id,
            u.full_name AS candidate_name,
            u.email AS candidate_email,
            u.phone AS candidate_phone,

            j.title AS job_title,
            j.company_name,
            j.location,
            j.job_type

        FROM applications a

        JOIN users u
            ON a.candidate_id = u.user_id

        JOIN jobs j
            ON a.job_id = j.job_id

        JOIN users r
            ON j.recruiter_id = r.user_id

        WHERE r.email = ?
          AND r.role = 'RECRUITER'

        ORDER BY a.applied_at DESC
        """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, recruiterEmail);

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {

                    Map<String, Object> application = new HashMap<>();

                    application.put(
                            "applicationId",
                            rs.getLong("application_id")
                    );

                    application.put(
                            "jobId",
                            rs.getLong("job_id")
                    );

                    application.put(
                            "status",
                            rs.getString("application_status")
                    );

                    application.put(
                            "appliedAt",
                            rs.getTimestamp("applied_at")
                    );

                    application.put(
                            "coverLetter",
                            rs.getString("cover_letter")
                    );

                    application.put(
                            "candidateId",
                            rs.getLong("candidate_id")
                    );

                    application.put(
                            "candidateName",
                            rs.getString("candidate_name")
                    );

                    application.put(
                            "candidateEmail",
                            rs.getString("candidate_email")
                    );

                    application.put(
                            "candidatePhone",
                            rs.getString("candidate_phone")
                    );

                    application.put(
                            "jobTitle",
                            rs.getString("job_title")
                    );

                    application.put(
                            "companyName",
                            rs.getString("company_name")
                    );

                    application.put(
                            "location",
                            rs.getString("location")
                    );

                    application.put(
                            "jobType",
                            rs.getString("job_type")
                    );

                    applications.add(application);
                }
            }
        }

        return applications;
    }

    public static boolean updateApplicationStatus(
            long applicationId,
            String recruiterEmail,
            String newStatus) throws SQLException {

        String sql = """
        UPDATE applications a
        JOIN jobs j
            ON a.job_id = j.job_id
        JOIN users r
            ON j.recruiter_id = r.user_id
        SET a.status = ?
        WHERE a.application_id = ?
          AND r.email = ?
          AND r.role = 'RECRUITER'
        """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, newStatus);
            ps.setLong(2, applicationId);
            ps.setString(3, recruiterEmail);

            return ps.executeUpdate() > 0;
        }
    }
    public static List<Map<String, Object>> getRecentApplicationsByRecruiter(
            String recruiterEmail) throws SQLException {

        List<Map<String, Object>> applications = new ArrayList<>();

        String sql = """
        SELECT
            a.application_id,
            a.status AS application_status,
            a.applied_at,

            u.full_name AS candidate_name,

            j.job_id,
            j.title AS job_title

        FROM applications a

        JOIN users u
            ON a.candidate_id = u.user_id

        JOIN jobs j
            ON a.job_id = j.job_id

        JOIN users r
            ON j.recruiter_id = r.user_id

        WHERE r.email = ?
          AND r.role = 'RECRUITER'

        ORDER BY a.applied_at DESC

        LIMIT 5
        """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, recruiterEmail);

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {

                    Map<String, Object> application = new HashMap<>();

                    application.put(
                            "applicationId",
                            rs.getLong("application_id")
                    );

                    application.put(
                            "status",
                            rs.getString("application_status")
                    );

                    application.put(
                            "appliedAt",
                            rs.getTimestamp("applied_at")
                    );

                    application.put(
                            "candidateName",
                            rs.getString("candidate_name")
                    );

                    application.put(
                            "jobId",
                            rs.getLong("job_id")
                    );

                    application.put(
                            "jobTitle",
                            rs.getString("job_title")
                    );

                    applications.add(application);
                }
            }
        }

        return applications;
    }
}