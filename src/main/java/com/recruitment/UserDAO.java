package com.recruitment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;

import org.mindrot.jbcrypt.BCrypt;

public class UserDAO {

    // ==================================================
    // REGISTER CANDIDATE
    // ==================================================

    public boolean registerCandidate(
            String fullName,
            String email,
            String password,
            String phone,
            String education,
            String course,
            String college,
            int graduationYear,
            String experience
    ) throws SQLException {

        String hashedPassword = BCrypt.hashpw(
                password, BCrypt.gensalt()
        );

        String userSql = """
                INSERT INTO users
                (full_name, email, password_hash, phone, role)
                VALUES (?, ?, ?, ?, ?)
                """;

        String profileSql = """
                INSERT INTO candidate_profiles
                (candidate_id, education, course, college,
                 graduation_year, experience)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                long candidateId;

                try (PreparedStatement userStatement =
                             connection.prepareStatement(
                                     userSql,
                                     PreparedStatement.RETURN_GENERATED_KEYS
                             )) {

                    userStatement.setString(1, fullName);
                    userStatement.setString(2, email);
                    userStatement.setString(3, hashedPassword);
                    userStatement.setString(4, phone);
                    userStatement.setString(5, "CANDIDATE");

                    int rowsInserted = userStatement.executeUpdate();

                    if (rowsInserted == 0) {
                        connection.rollback();
                        return false;
                    }

                    try (ResultSet generatedKeys =
                                 userStatement.getGeneratedKeys()) {

                        if (!generatedKeys.next()) {
                            connection.rollback();
                            return false;
                        }

                        candidateId = generatedKeys.getLong(1);
                    }
                }

                try (PreparedStatement profileStatement =
                             connection.prepareStatement(profileSql)) {

                    profileStatement.setLong(1, candidateId);
                    profileStatement.setString(2, education);
                    profileStatement.setString(3, course);
                    profileStatement.setString(4, college);
                    profileStatement.setInt(5, graduationYear);
                    profileStatement.setString(6, experience);

                    int profileInserted =
                            profileStatement.executeUpdate();

                    if (profileInserted == 0) {
                        connection.rollback();
                        return false;
                    }
                }

                connection.commit();
                return true;

            } catch (SQLException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    // ==================================================
    // VALIDATE LOGIN
    // ==================================================

    public boolean validateLogin(
            String email,
            String password,
            String role
    ) throws SQLException {

        String sql = """
                SELECT password_hash, role, account_status
                FROM users
                WHERE email = ?
                """;

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, email);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {

                    String storedPassword =
                            resultSet.getString("password_hash");

                    String storedRole =
                            resultSet.getString("role");

                    String accountStatus =
                            resultSet.getString("account_status");

                    boolean passwordMatches =
                            BCrypt.checkpw(password, storedPassword);

                    boolean roleMatches =
                            storedRole.equalsIgnoreCase(role);

                    boolean accountIsActive =
                            "ACTIVE".equalsIgnoreCase(accountStatus);

                    return passwordMatches
                            && roleMatches
                            && accountIsActive;
                }
            }
        }

        return false;
    }

    // ==================================================
    // CREATE ADMIN
    // ==================================================

    public boolean createAdmin(
            String fullName,
            String email,
            String password,
            String phone
    ) throws SQLException {

        String passwordHash = BCrypt.hashpw(
                password, BCrypt.gensalt()
        );

        String sql = """
                INSERT INTO users
                (full_name, email, password_hash, phone,
                 role, account_status)
                VALUES (?, ?, ?, ?, 'ADMIN', 'ACTIVE')
                """;

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, fullName);
            statement.setString(2, email);
            statement.setString(3, passwordHash);
            statement.setString(4, phone);

            return statement.executeUpdate() == 1;
        }
    }

    // ==================================================
    // CREATE RECRUITER
    // ==================================================

    public boolean createRecruiter(
            String fullName,
            String email,
            String password,
            String phone
    ) throws SQLException {

        String passwordHash = BCrypt.hashpw(
                password, BCrypt.gensalt()
        );

        String sql = """
                INSERT INTO users
                (full_name, email, password_hash, phone,
                 role, account_status)
                VALUES (?, ?, ?, ?, 'RECRUITER', 'ACTIVE')
                """;

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, fullName);
            statement.setString(2, email);
            statement.setString(3, passwordHash);
            statement.setString(4, phone);

            return statement.executeUpdate() == 1;
        }
    }

    // ==================================================
    // GET RECRUITER DETAILS
    // ==================================================

    public static Map<String, Object> getRecruiterDetails(
            String recruiterEmail
    ) throws SQLException {

        Map<String, Object> recruiter = new HashMap<>();

        String sql = """
                SELECT user_id, full_name, email
                FROM users
                WHERE email = ?
                  AND role = 'RECRUITER'
                  AND account_status = 'ACTIVE'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, recruiterEmail);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    recruiter.put("userId", rs.getLong("user_id"));
                    recruiter.put("fullName", rs.getString("full_name"));
                    recruiter.put("email", rs.getString("email"));
                }
            }
        }

        return recruiter;
    }

    // ==================================================
    // GET USER FULL NAME
    // ==================================================

    public static String getUserFullName(String email)
            throws SQLException {

        String sql = """
                SELECT full_name
                FROM users
                WHERE email = ?
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("full_name");
                }
            }
        }

        return null;
    }

    // ==================================================
    // GET CANDIDATE PROFILE
    // ==================================================

    public static Map<String, Object> getCandidateProfile(
            String email
    ) throws SQLException {

        Map<String, Object> profile = new HashMap<>();

        String sql = """
                SELECT
                    u.user_id,
                    u.full_name,
                    u.email,
                    u.phone,
                    cp.headline,
                    cp.professional_summary,
                    cp.skills,
                    cp.education,
                    cp.experience,
                    cp.resume_path,
                    cp.linkedin_url,
                    cp.github_url,
                    cp.course,
                    cp.college,
                    cp.graduation_year
                FROM users u
                LEFT JOIN candidate_profiles cp
                    ON cp.candidate_id = u.user_id
                WHERE u.email = ?
                  AND u.role = 'CANDIDATE'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    profile.put("userId", rs.getLong("user_id"));
                    profile.put("fullName", rs.getString("full_name"));
                    profile.put("email", rs.getString("email"));
                    profile.put("phone", rs.getString("phone"));
                    profile.put("headline", rs.getString("headline"));
                    profile.put(
                            "summary",
                            rs.getString("professional_summary")
                    );
                    profile.put("skills", rs.getString("skills"));
                    profile.put("education", rs.getString("education"));
                    profile.put("experience", rs.getString("experience"));
                    profile.put("resumePath", rs.getString("resume_path"));
                    profile.put("linkedin", rs.getString("linkedin_url"));
                    profile.put("github", rs.getString("github_url"));
                    profile.put("course", rs.getString("course"));
                    profile.put("college", rs.getString("college"));
                    profile.put(
                            "graduationYear",
                            rs.getString("graduation_year")
                    );
                }
            }
        }

        return profile;
    }

    // ==================================================
    // UPDATE CANDIDATE PROFILE
    // ==================================================

    public static boolean updateCandidateProfile(
            String email,
            String fullName,
            String phone,
            String summary,
            String skills,
            String education,
            String experience,
            String linkedin,
            String github
    ) throws SQLException {

        String userSql = """
                UPDATE users
                SET full_name = ?, phone = ?
                WHERE email = ?
                  AND role = 'CANDIDATE'
                """;

        String profileSql = """
                INSERT INTO candidate_profiles
                    (candidate_id, professional_summary, skills,
                     education, experience, linkedin_url, github_url)
                SELECT user_id, ?, ?, ?, ?, ?, ?
                FROM users
                WHERE email = ?
                  AND role = 'CANDIDATE'
                ON DUPLICATE KEY UPDATE
                    professional_summary =
                        VALUES(professional_summary),
                    skills = VALUES(skills),
                    education = VALUES(education),
                    experience = VALUES(experience),
                    linkedin_url = VALUES(linkedin_url),
                    github_url = VALUES(github_url)
                """;

        try (Connection con = DBConnection.getConnection()) {

            con.setAutoCommit(false);

            try {
                int userRows;

                try (PreparedStatement ps =
                             con.prepareStatement(userSql)) {

                    ps.setString(1, fullName);
                    ps.setString(2, phone);
                    ps.setString(3, email);

                    userRows = ps.executeUpdate();
                }

                if (userRows == 0) {
                    con.rollback();
                    return false;
                }

                try (PreparedStatement ps =
                             con.prepareStatement(profileSql)) {

                    ps.setString(1, summary);
                    ps.setString(2, skills);
                    ps.setString(3, education);
                    ps.setString(4, experience);
                    ps.setString(5, linkedin);
                    ps.setString(6, github);
                    ps.setString(7, email);

                    ps.executeUpdate();
                }

                con.commit();
                return true;

            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }

    // ==================================================
    // ADMIN DASHBOARD STATISTICS
    // ==================================================

    public static Map<String, Object> getAdminDashboardStats()
            throws SQLException {

        Map<String, Object> stats = new HashMap<>();

        String candidateSql = """
                SELECT COUNT(*) AS total
                FROM users
                WHERE role = 'CANDIDATE'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(candidateSql);
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                stats.put("totalCandidates", rs.getInt("total"));
            }
        }

        String recruiterSql = """
                SELECT COUNT(*) AS total
                FROM users
                WHERE role = 'RECRUITER'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(recruiterSql);
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                stats.put("totalRecruiters", rs.getInt("total"));
            }
        }

        String jobsSql = """
                SELECT COUNT(*) AS total
                FROM jobs
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(jobsSql);
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                stats.put("totalJobs", rs.getInt("total"));
            }
        }

        String applicationsSql = """
                SELECT COUNT(*) AS total
                FROM applications
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps =
                     con.prepareStatement(applicationsSql);
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                stats.put("totalApplications", rs.getInt("total"));
            }
        }

        String pendingJobsSql = """
                SELECT COUNT(*) AS total
                FROM jobs
                WHERE status = 'DRAFT'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps =
                     con.prepareStatement(pendingJobsSql);
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                stats.put("pendingJobs", rs.getInt("total"));
            }
        }

        String pendingRecruitersSql = """
                SELECT COUNT(*) AS total
                FROM users
                WHERE role = 'RECRUITER'
                  AND account_status = 'PENDING'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps =
                     con.prepareStatement(pendingRecruitersSql);
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                stats.put("pendingRecruiters", rs.getInt("total"));
            }
        }

        stats.put("reportedJobs", 0);

        return stats;
    }

    // ==================================================
    // ADMIN - GET ALL CANDIDATES
    // ==================================================

    public static List<Map<String, Object>> getAllCandidates()
            throws SQLException {

        List<Map<String, Object>> candidates = new ArrayList<>();

        String sql = """
                SELECT
                    u.user_id,
                    u.full_name,
                    u.email,
                    u.created_at,
                    u.account_status,
                    (
                        SELECT COUNT(*)
                        FROM applications a
                        WHERE a.candidate_id = u.user_id
                    ) AS application_count
                FROM users u
                WHERE u.role = 'CANDIDATE'
                ORDER BY u.created_at DESC
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Map<String, Object> candidate = new HashMap<>();

                candidate.put("userId", rs.getLong("user_id"));
                candidate.put("fullName", rs.getString("full_name"));
                candidate.put("email", rs.getString("email"));
                candidate.put("createdAt", rs.getTimestamp("created_at"));
                candidate.put(
                        "accountStatus",
                        rs.getString("account_status")
                );
                candidate.put(
                        "applicationCount",
                        rs.getInt("application_count")
                );

                candidates.add(candidate);
            }
        }

        return candidates;
    }

    // ==================================================
    // ADMIN - FILTER CANDIDATES
    // ==================================================

    public static List<Map<String, Object>> getFilteredCandidates(
            String search,
            String status,
            String sort
    ) throws SQLException {

        List<Map<String, Object>> candidates = new ArrayList<>();

        StringBuilder sql = new StringBuilder("""
                SELECT
                    u.user_id,
                    u.full_name,
                    u.email,
                    u.created_at,
                    u.account_status,
                    (
                        SELECT COUNT(*)
                        FROM applications a
                        WHERE a.candidate_id = u.user_id
                    ) AS application_count
                FROM users u
                WHERE u.role = 'CANDIDATE'
                """);

        List<String> parameters = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            sql.append("""
                    AND (
                        u.full_name LIKE ?
                        OR u.email LIKE ?
                    )
                    """);

            String keyword = "%" + search.trim() + "%";
            parameters.add(keyword);
            parameters.add(keyword);
        }

        if (status != null && !status.isBlank()) {

            String databaseStatus = null;

            if (status.equalsIgnoreCase("active")) {
                databaseStatus = "ACTIVE";
            } else if (status.equalsIgnoreCase("pending")) {
                databaseStatus = "PENDING";
            } else if (status.equalsIgnoreCase("suspended")) {
                databaseStatus = "BLOCKED";
            }

            if (databaseStatus != null) {
                sql.append(" AND u.account_status = ? ");
                parameters.add(databaseStatus);
            }
        }

        if ("oldest".equalsIgnoreCase(sort)) {
            sql.append(" ORDER BY u.created_at ASC");
        } else if ("name".equalsIgnoreCase(sort)) {
            sql.append(" ORDER BY u.full_name ASC");
        } else {
            sql.append(" ORDER BY u.created_at DESC");
        }

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps =
                     con.prepareStatement(sql.toString())) {

            int index = 1;

            for (String parameter : parameters) {
                ps.setString(index++, parameter);
            }

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {
                    Map<String, Object> candidate = new HashMap<>();

                    candidate.put("userId", rs.getLong("user_id"));
                    candidate.put("fullName", rs.getString("full_name"));
                    candidate.put("email", rs.getString("email"));
                    candidate.put("createdAt", rs.getTimestamp("created_at"));
                    candidate.put(
                            "accountStatus",
                            rs.getString("account_status")
                    );
                    candidate.put(
                            "applicationCount",
                            rs.getInt("application_count")
                    );

                    candidates.add(candidate);
                }
            }
        }

        return candidates;
    }

    // ==================================================
    // ADMIN - UPDATE CANDIDATE STATUS
    // ==================================================

    public static boolean updateCandidateStatus(
            long userId,
            String status
    ) throws SQLException {

        if (!status.equals("ACTIVE")
                && !status.equals("PENDING")
                && !status.equals("BLOCKED")) {
            return false;
        }

        String sql = """
                UPDATE users
                SET account_status = ?
                WHERE user_id = ?
                  AND role = 'CANDIDATE'
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, status);
            ps.setLong(2, userId);

            return ps.executeUpdate() == 1;
        }
    }
}