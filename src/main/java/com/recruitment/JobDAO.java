package com.recruitment;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashMap;

public class JobDAO {

    public static boolean createJob(
            String recruiterEmail,
            String title,
            String companyName,
            String department,
            String jobType,
            String workplaceType,
            String experienceLevel,
            int vacancies,
            String country,
            String state,
            String city,
            BigDecimal salaryMin,
            BigDecimal salaryMax,
            String salaryCurrency,
            boolean salaryNegotiable,
            String summary,
            String responsibilities,
            String requirements,
            String preferredQualifications,
            String skills,
            String minimumEducation,
            String preferredDegrees,
            LocalDate applicationDeadline,
            String contactEmail,
            String jobStatus
    ) throws SQLException {

        String recruiterQuery =
                "SELECT user_id FROM users " +
                        "WHERE email = ? AND role = 'RECRUITER' " +
                        "AND account_status = 'ACTIVE'";

        String insertQuery =
                "INSERT INTO jobs (" +
                        "recruiter_id, title, company_name, department, " +
                        "job_type, workplace_type, experience_level, vacancies, " +
                        "location, country, state, city, salary_min, salary_max, " +
                        "salary_currency, salary_negotiable, summary, description, " +
                        "requirements, preferred_qualifications, skills, " +
                        "minimum_education, preferred_degrees, application_deadline, " +
                        "contact_email, status" +
                        ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, " +
                        "?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection connection = DBConnection.getConnection()) {

            long recruiterId;

            try (PreparedStatement recruiterStatement =
                         connection.prepareStatement(recruiterQuery)) {

                recruiterStatement.setString(1, recruiterEmail);

                try (ResultSet resultSet =
                             recruiterStatement.executeQuery()) {

                    if (!resultSet.next()) {
                        return false;
                    }

                    recruiterId =
                            resultSet.getLong("user_id");
                }
            }

            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 insertQuery,
                                 Statement.RETURN_GENERATED_KEYS)) {

                int index = 1;

                statement.setLong(index++, recruiterId);
                statement.setString(index++, title);
                statement.setString(index++, companyName);
                statement.setString(index++, department);
                statement.setString(index++, jobType);
                statement.setString(index++, workplaceType);
                statement.setString(index++, experienceLevel);
                statement.setInt(index++, vacancies);

                String location = city;

                if (state != null && !state.isBlank()) {
                    location += ", " + state;
                }

                if (country != null && !country.isBlank()) {
                    location += ", " + country;
                }

                statement.setString(index++, location);
                statement.setString(index++, country);
                statement.setString(index++, state);
                statement.setString(index++, city);

                if (salaryMin == null) {
                    statement.setNull(
                            index++,
                            java.sql.Types.DECIMAL
                    );
                } else {
                    statement.setBigDecimal(
                            index++,
                            salaryMin
                    );
                }

                if (salaryMax == null) {
                    statement.setNull(
                            index++,
                            java.sql.Types.DECIMAL
                    );
                } else {
                    statement.setBigDecimal(
                            index++,
                            salaryMax
                    );
                }

                statement.setString(
                        index++,
                        salaryCurrency
                );

                statement.setBoolean(
                        index++,
                        salaryNegotiable
                );

                statement.setString(
                        index++,
                        summary
                );

                String description =
                        summary +
                                "\n\nResponsibilities:\n" +
                                responsibilities;

                statement.setString(
                        index++,
                        description
                );

                statement.setString(
                        index++,
                        requirements
                );

                statement.setString(
                        index++,
                        preferredQualifications
                );

                statement.setString(
                        index++,
                        skills
                );

                statement.setString(
                        index++,
                        minimumEducation
                );

                statement.setString(
                        index++,
                        preferredDegrees
                );

                if (applicationDeadline == null) {

                    statement.setNull(
                            index++,
                            java.sql.Types.DATE
                    );

                } else {

                    statement.setDate(
                            index++,
                            Date.valueOf(
                                    applicationDeadline
                            )
                    );
                }

                statement.setString(
                        index++,
                        contactEmail
                );

                statement.setString(
                        index++,
                        jobStatus
                );

                int rowsInserted =
                        statement.executeUpdate();

                return rowsInserted > 0;
            }
        }
    }


    // ==================================================
    // GET JOBS BY RECRUITER
    // ==================================================

    public static List<Job> getJobsByRecruiter(
            String recruiterEmail)
            throws SQLException {

        List<Job> jobs =
                new ArrayList<>();

        String query =
                "SELECT j.job_id, j.title, j.company_name, j.location, " +
                        "j.job_type, j.salary_min, j.salary_max, " +
                        "j.salary_currency, j.status, j.posted_at, " +
                        "j.application_deadline, " +
                        "(SELECT COUNT(*) FROM applications a " +
                        " WHERE a.job_id = j.job_id) AS applicants_count " +
                        "FROM jobs j " +
                        "JOIN users u ON j.recruiter_id = u.user_id " +
                        "WHERE u.email = ? AND u.role = 'RECRUITER' " +
                        "ORDER BY j.posted_at DESC";

        try (Connection connection =
                     DBConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(query)) {

            statement.setString(
                    1,
                    recruiterEmail
            );

            try (ResultSet resultSet =
                         statement.executeQuery()) {

                while (resultSet.next()) {

                    Job job =
                            new Job();

                    job.setJobId(
                            resultSet.getLong(
                                    "job_id"
                            )
                    );

                    job.setTitle(
                            resultSet.getString(
                                    "title"
                            )
                    );

                    job.setCompanyName(
                            resultSet.getString(
                                    "company_name"
                            )
                    );

                    job.setLocation(
                            resultSet.getString(
                                    "location"
                            )
                    );

                    job.setJobType(
                            resultSet.getString(
                                    "job_type"
                            )
                    );

                    job.setSalaryMin(
                            resultSet.getBigDecimal(
                                    "salary_min"
                            )
                    );

                    job.setSalaryMax(
                            resultSet.getBigDecimal(
                                    "salary_max"
                            )
                    );

                    job.setSalaryCurrency(
                            resultSet.getString(
                                    "salary_currency"
                            )
                    );

                    job.setStatus(
                            resultSet.getString(
                                    "status"
                            )
                    );

                    java.sql.Timestamp postedAt =
                            resultSet.getTimestamp(
                                    "posted_at"
                            );

                    if (postedAt != null) {

                        job.setPostedAt(
                                postedAt.toLocalDateTime()
                        );
                    }

                    java.sql.Date deadline =
                            resultSet.getDate(
                                    "application_deadline"
                            );

                    if (deadline != null) {

                        job.setApplicationDeadline(
                                deadline.toLocalDate()
                        );
                    }

                    job.setApplicantsCount(
                            resultSet.getInt(
                                    "applicants_count"
                            )
                    );

                    jobs.add(job);
                }
            }
        }

        return jobs;
    }


    // ==================================================
    // TOTAL JOBS FOR RECRUITER
    // ==================================================

    public static int getTotalJobs(
            String recruiterEmail)
            throws SQLException {

        return getJobCount(
                recruiterEmail,
                null
        );
    }


    // ==================================================
    // JOBS BY STATUS
    // ==================================================

    public static int getJobsByStatus(
            String recruiterEmail,
            String status)
            throws SQLException {

        return getJobCount(
                recruiterEmail,
                status
        );
    }


    // ==================================================
    // SHARED JOB COUNT
    // ==================================================

    private static int getJobCount(
            String recruiterEmail,
            String status)
            throws SQLException {

        String query =
                "SELECT COUNT(*) " +
                        "FROM jobs j " +
                        "JOIN users u " +
                        "ON j.recruiter_id = u.user_id " +
                        "WHERE u.email = ? " +
                        "AND u.role = 'RECRUITER'";

        if (status != null) {

            query +=
                    " AND j.status = ?";
        }

        try (Connection connection =
                     DBConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(query)) {

            statement.setString(
                    1,
                    recruiterEmail
            );

            if (status != null) {

                statement.setString(
                        2,
                        status
                );
            }

            try (ResultSet resultSet =
                         statement.executeQuery()) {

                if (resultSet.next()) {

                    return resultSet.getInt(1);
                }
            }
        }

        return 0;
    }


    // ==================================================
    // TOTAL APPLICANTS
    // ==================================================

    public static int getTotalApplicants(
            String recruiterEmail)
            throws SQLException {

        String query =
                "SELECT COUNT(*) " +
                        "FROM applications a " +
                        "JOIN jobs j " +
                        "ON a.job_id = j.job_id " +
                        "JOIN users u " +
                        "ON j.recruiter_id = u.user_id " +
                        "WHERE u.email = ? " +
                        "AND u.role = 'RECRUITER'";

        try (Connection connection =
                     DBConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(query)) {

            statement.setString(
                    1,
                    recruiterEmail
            );

            try (ResultSet resultSet =
                         statement.executeQuery()) {

                if (resultSet.next()) {

                    return resultSet.getInt(1);
                }
            }
        }

        return 0;
    }


    // ==================================================
    // UPDATE EXISTING JOB
    // ==================================================

    public static boolean updateJob(
            long jobId,
            String recruiterEmail,
            String title,
            String companyName,
            String department,
            String jobType,
            String workplaceType,
            String experienceLevel,
            int vacancies,
            String country,
            String state,
            String city,
            BigDecimal salaryMin,
            BigDecimal salaryMax,
            String salaryCurrency,
            boolean salaryNegotiable,
            String summary,
            String responsibilities,
            String requirements,
            String preferredQualifications,
            String skills,
            String minimumEducation,
            String preferredDegrees,
            LocalDate applicationDeadline,
            String contactEmail,
            String jobStatus
    ) throws SQLException {

        String query =
                "UPDATE jobs j " +
                        "JOIN users u " +
                        "ON j.recruiter_id = u.user_id " +
                        "SET j.title = ?, " +
                        "j.company_name = ?, " +
                        "j.department = ?, " +
                        "j.job_type = ?, " +
                        "j.workplace_type = ?, " +
                        "j.experience_level = ?, " +
                        "j.vacancies = ?, " +
                        "j.location = ?, " +
                        "j.country = ?, " +
                        "j.state = ?, " +
                        "j.city = ?, " +
                        "j.salary_min = ?, " +
                        "j.salary_max = ?, " +
                        "j.salary_currency = ?, " +
                        "j.salary_negotiable = ?, " +
                        "j.summary = ?, " +
                        "j.description = ?, " +
                        "j.requirements = ?, " +
                        "j.preferred_qualifications = ?, " +
                        "j.skills = ?, " +
                        "j.minimum_education = ?, " +
                        "j.preferred_degrees = ?, " +
                        "j.application_deadline = ?, " +
                        "j.contact_email = ?, " +
                        "j.status = ? " +
                        "WHERE j.job_id = ? " +
                        "AND u.email = ? " +
                        "AND u.role = 'RECRUITER'";

        try (Connection connection =
                     DBConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(query)) {

            int index = 1;

            statement.setString(
                    index++,
                    title
            );

            statement.setString(
                    index++,
                    companyName
            );

            statement.setString(
                    index++,
                    department
            );

            statement.setString(
                    index++,
                    jobType
            );

            statement.setString(
                    index++,
                    workplaceType
            );

            statement.setString(
                    index++,
                    experienceLevel
            );

            statement.setInt(
                    index++,
                    vacancies
            );

            String location = city;

            if (state != null &&
                    !state.isBlank()) {

                location +=
                        ", " + state;
            }

            if (country != null &&
                    !country.isBlank()) {

                location +=
                        ", " + country;
            }

            statement.setString(
                    index++,
                    location
            );

            statement.setString(
                    index++,
                    country
            );

            statement.setString(
                    index++,
                    state
            );

            statement.setString(
                    index++,
                    city
            );

            if (salaryMin == null) {

                statement.setNull(
                        index++,
                        java.sql.Types.DECIMAL
                );

            } else {

                statement.setBigDecimal(
                        index++,
                        salaryMin
                );
            }

            if (salaryMax == null) {

                statement.setNull(
                        index++,
                        java.sql.Types.DECIMAL
                );

            } else {

                statement.setBigDecimal(
                        index++,
                        salaryMax
                );
            }

            statement.setString(
                    index++,
                    salaryCurrency
            );

            statement.setBoolean(
                    index++,
                    salaryNegotiable
            );

            statement.setString(
                    index++,
                    summary
            );

            String description =
                    summary +
                            "\n\nResponsibilities:\n" +
                            responsibilities;

            statement.setString(
                    index++,
                    description
            );

            statement.setString(
                    index++,
                    requirements
            );

            statement.setString(
                    index++,
                    preferredQualifications
            );

            statement.setString(
                    index++,
                    skills
            );

            statement.setString(
                    index++,
                    minimumEducation
            );

            statement.setString(
                    index++,
                    preferredDegrees
            );

            if (applicationDeadline == null) {

                statement.setNull(
                        index++,
                        java.sql.Types.DATE
                );

            } else {

                statement.setDate(
                        index++,
                        Date.valueOf(
                                applicationDeadline
                        )
                );
            }

            statement.setString(
                    index++,
                    contactEmail
            );

            statement.setString(
                    index++,
                    jobStatus
            );

            statement.setLong(
                    index++,
                    jobId
            );

            statement.setString(
                    index,
                    recruiterEmail
            );

            int rowsUpdated =
                    statement.executeUpdate();

            return rowsUpdated > 0;
        }
    }


    // ==================================================
    // GET JOB BY ID FOR RECRUITER
    // ==================================================

    public static Map<String, Object> getJobByIdForRecruiter(
            long jobId,
            String recruiterEmail) {

        String sql = """
        SELECT
            j.job_id,
            j.title,
            j.company_name,
            j.department,
            j.job_type,
            j.workplace_type,
            j.experience_level,
            j.vacancies,
            j.country,
            j.state,
            j.city,
            j.salary_currency,
            j.salary_min,
            j.salary_max,
            j.salary_negotiable,
            j.description,
            j.requirements,
            j.preferred_qualifications,
            j.skills,
            j.minimum_education,
            j.preferred_degrees,
            j.application_deadline,
            j.status,
            j.contact_email
        FROM jobs j
        JOIN users u
            ON j.recruiter_id = u.user_id
        WHERE j.job_id = ?
          AND u.email = ?
          AND u.role = 'RECRUITER'
        """;

        try (Connection con =
                     DBConnection.getConnection();

             PreparedStatement ps =
                     con.prepareStatement(sql)) {

            ps.setLong(
                    1,
                    jobId
            );

            ps.setString(
                    2,
                    recruiterEmail
            );

            try (ResultSet rs =
                         ps.executeQuery()) {

                if (rs.next()) {

                    Map<String, Object> job =
                            new LinkedHashMap<>();

                    job.put(
                            "jobId",
                            rs.getLong("job_id")
                    );

                    job.put(
                            "jobTitle",
                            rs.getString("title")
                    );

                    job.put(
                            "companyName",
                            rs.getString("company_name")
                    );

                    job.put(
                            "department",
                            rs.getString("department")
                    );

                    job.put(
                            "employmentType",
                            rs.getString("job_type")
                    );

                    job.put(
                            "workMode",
                            rs.getString("workplace_type")
                    );

                    job.put(
                            "experience",
                            rs.getString("experience_level")
                    );

                    job.put(
                            "vacancies",
                            rs.getInt("vacancies")
                    );

                    job.put(
                            "country",
                            rs.getString("country")
                    );

                    job.put(
                            "state",
                            rs.getString("state")
                    );

                    job.put(
                            "city",
                            rs.getString("city")
                    );

                    job.put(
                            "currency",
                            rs.getString("salary_currency")
                    );

                    job.put(
                            "salaryMin",
                            rs.getBigDecimal("salary_min")
                    );

                    job.put(
                            "salaryMax",
                            rs.getBigDecimal("salary_max")
                    );

                    job.put(
                            "salaryNegotiable",
                            rs.getBoolean(
                                    "salary_negotiable"
                            )
                    );

                    job.put(
                            "description",
                            rs.getString("description")
                    );

                    job.put(
                            "requirements",
                            rs.getString("requirements")
                    );

                    job.put(
                            "preferred",
                            rs.getString(
                                    "preferred_qualifications"
                            )
                    );

                    job.put(
                            "skills",
                            rs.getString("skills")
                    );

                    job.put(
                            "education",
                            rs.getString(
                                    "minimum_education"
                            )
                    );

                    job.put(
                            "degrees",
                            rs.getString(
                                    "preferred_degrees"
                            )
                    );

                    job.put(
                            "deadline",
                            rs.getDate(
                                    "application_deadline"
                            )
                    );

                    job.put(
                            "jobStatus",
                            rs.getString("status")
                    );

                    job.put(
                            "contactEmail",
                            rs.getString("contact_email")
                    );

                    return job;
                }
            }

        } catch (SQLException e) {

            e.printStackTrace();
        }

        return null;
    }


    // ==================================================
    // RETRIEVE OPEN JOBS FOR CANDIDATES
    // ==================================================

    public static List<Job> getOpenJobs()
            throws SQLException {

        List<Job> jobs =
                new ArrayList<>();

        String query =
                "SELECT job_id, title, company_name, location, " +
                        "job_type, workplace_type, experience_level, " +
                        "salary_min, salary_max, salary_currency, " +
                        "status, posted_at, application_deadline " +
                        "FROM jobs " +
                        "WHERE status = 'OPEN' " +
                        "AND (application_deadline IS NULL " +
                        "OR application_deadline >= CURDATE()) " +
                        "ORDER BY posted_at DESC";

        try (Connection connection =
                     DBConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(query);

             ResultSet resultSet =
                     statement.executeQuery()) {

            while (resultSet.next()) {

                Job job =
                        new Job();

                job.setJobId(
                        resultSet.getLong("job_id")
                );

                job.setTitle(
                        resultSet.getString("title")
                );

                job.setCompanyName(
                        resultSet.getString("company_name")
                );

                job.setLocation(
                        resultSet.getString("location")
                );

                job.setJobType(
                        resultSet.getString("job_type")
                );

                job.setWorkplaceType(
                        resultSet.getString("workplace_type")
                );

                job.setExperienceLevel(
                        resultSet.getString(
                                "experience_level"
                        )
                );

                job.setSalaryMin(
                        resultSet.getBigDecimal(
                                "salary_min"
                        )
                );

                job.setSalaryMax(
                        resultSet.getBigDecimal(
                                "salary_max"
                        )
                );

                job.setSalaryCurrency(
                        resultSet.getString(
                                "salary_currency"
                        )
                );

                job.setStatus(
                        resultSet.getString(
                                "status"
                        )
                );

                java.sql.Timestamp postedAt =
                        resultSet.getTimestamp(
                                "posted_at"
                        );

                if (postedAt != null) {

                    job.setPostedAt(
                            postedAt.toLocalDateTime()
                    );
                }

                java.sql.Date deadline =
                        resultSet.getDate(
                                "application_deadline"
                        );

                if (deadline != null) {

                    job.setApplicationDeadline(
                            deadline.toLocalDate()
                    );
                }

                jobs.add(job);
            }
        }

        return jobs;
    }


    // ==================================================
    // RETRIEVE OPEN JOB BY ID
    // ==================================================

    public static Map<String, Object> getOpenJobById(
            long jobId)
            throws SQLException {

        String sql = """
        SELECT
            job_id,
            title,
            company_name,
            department,
            job_type,
            workplace_type,
            experience_level,
            vacancies,
            location,
            salary_min,
            salary_max,
            salary_currency,
            salary_negotiable,
            summary,
            description,
            requirements,
            preferred_qualifications,
            skills,
            minimum_education,
            preferred_degrees,
            application_deadline,
            posted_at,
            contact_email
        FROM jobs
        WHERE job_id = ?
          AND status = 'OPEN'
          AND (
              application_deadline IS NULL
              OR application_deadline >= CURDATE()
          )
        """;

        try (Connection con =
                     DBConnection.getConnection();

             PreparedStatement ps =
                     con.prepareStatement(sql)) {

            ps.setLong(
                    1,
                    jobId
            );

            try (ResultSet rs =
                         ps.executeQuery()) {

                if (rs.next()) {

                    Map<String, Object> job =
                            new LinkedHashMap<>();

                    job.put(
                            "jobId",
                            rs.getLong("job_id")
                    );

                    job.put(
                            "title",
                            rs.getString("title")
                    );

                    job.put(
                            "companyName",
                            rs.getString("company_name")
                    );

                    job.put(
                            "department",
                            rs.getString("department")
                    );

                    job.put(
                            "jobType",
                            rs.getString("job_type")
                    );

                    job.put(
                            "workplaceType",
                            rs.getString(
                                    "workplace_type"
                            )
                    );

                    job.put(
                            "experienceLevel",
                            rs.getString(
                                    "experience_level"
                            )
                    );

                    job.put(
                            "vacancies",
                            rs.getInt("vacancies")
                    );

                    job.put(
                            "location",
                            rs.getString("location")
                    );

                    job.put(
                            "salaryMin",
                            rs.getBigDecimal("salary_min")
                    );

                    job.put(
                            "salaryMax",
                            rs.getBigDecimal("salary_max")
                    );

                    job.put(
                            "salaryCurrency",
                            rs.getString(
                                    "salary_currency"
                            )
                    );

                    job.put(
                            "salaryNegotiable",
                            rs.getBoolean(
                                    "salary_negotiable"
                            )
                    );

                    job.put(
                            "summary",
                            rs.getString("summary")
                    );

                    job.put(
                            "description",
                            rs.getString("description")
                    );

                    job.put(
                            "requirements",
                            rs.getString("requirements")
                    );

                    job.put(
                            "preferredQualifications",
                            rs.getString(
                                    "preferred_qualifications"
                            )
                    );

                    job.put(
                            "skills",
                            rs.getString("skills")
                    );

                    job.put(
                            "minimumEducation",
                            rs.getString(
                                    "minimum_education"
                            )
                    );

                    job.put(
                            "preferredDegrees",
                            rs.getString(
                                    "preferred_degrees"
                            )
                    );

                    job.put(
                            "applicationDeadline",
                            rs.getDate(
                                    "application_deadline"
                            )
                    );

                    job.put(
                            "postedAt",
                            rs.getTimestamp(
                                    "posted_at"
                            )
                    );

                    job.put(
                            "contactEmail",
                            rs.getString(
                                    "contact_email"
                            )
                    );

                    return job;
                }
            }
        }

        return null;
    }


    // ==================================================
    // RECRUITER DASHBOARD STATISTICS
    // ==================================================

    public static Map<String, Object>
    getRecruiterDashboardStats(
            String recruiterEmail)
            throws SQLException {

        Map<String, Object> stats =
                new HashMap<>();

        String sql = """
        SELECT
            COUNT(DISTINCT j.job_id)
                AS total_jobs,

            COUNT(
                DISTINCT CASE
                    WHEN j.status = 'OPEN'
                    THEN j.job_id
                END
            ) AS active_jobs,

            COUNT(a.application_id)
                AS total_applications,

            COUNT(
                CASE
                    WHEN a.status = 'SHORTLISTED'
                    THEN 1
                END
            ) AS shortlisted,

            COUNT(
                CASE
                    WHEN a.status = 'UNDER_REVIEW'
                    THEN 1
                END
            ) AS pending_review

        FROM users r

        LEFT JOIN jobs j
            ON j.recruiter_id = r.user_id

        LEFT JOIN applications a
            ON a.job_id = j.job_id

        WHERE r.email = ?
          AND r.role = 'RECRUITER'
        """;

        try (Connection con =
                     DBConnection.getConnection();

             PreparedStatement ps =
                     con.prepareStatement(sql)) {

            ps.setString(
                    1,
                    recruiterEmail
            );

            try (ResultSet rs =
                         ps.executeQuery()) {

                if (rs.next()) {

                    stats.put(
                            "totalJobs",
                            rs.getInt("total_jobs")
                    );

                    stats.put(
                            "activeJobs",
                            rs.getInt("active_jobs")
                    );

                    stats.put(
                            "totalApplications",
                            rs.getInt(
                                    "total_applications"
                            )
                    );

                    stats.put(
                            "shortlisted",
                            rs.getInt("shortlisted")
                    );

                    stats.put(
                            "pendingReview",
                            rs.getInt(
                                    "pending_review"
                            )
                    );
                }
            }
        }

        return stats;
    }


    // ==================================================
    // RECRUITER RECENT JOBS
    // ==================================================

    public static List<Map<String, Object>>
    getRecentJobsForRecruiter(
            String recruiterEmail)
            throws SQLException {

        List<Map<String, Object>> jobs =
                new ArrayList<>();

        String sql = """
        SELECT
            j.job_id,
            j.title,
            j.company_name,
            j.location,
            j.job_type,
            j.status,
            j.posted_at,

            (
                SELECT COUNT(*)
                FROM applications a
                WHERE a.job_id = j.job_id
            ) AS applicant_count

        FROM jobs j

        JOIN users r
            ON j.recruiter_id = r.user_id

        WHERE r.email = ?
          AND r.role = 'RECRUITER'

        ORDER BY j.posted_at DESC

        LIMIT 5
        """;

        try (Connection con =
                     DBConnection.getConnection();

             PreparedStatement ps =
                     con.prepareStatement(sql)) {

            ps.setString(
                    1,
                    recruiterEmail
            );

            try (ResultSet rs =
                         ps.executeQuery()) {

                while (rs.next()) {

                    Map<String, Object> job =
                            new HashMap<>();

                    job.put(
                            "jobId",
                            rs.getLong("job_id")
                    );

                    job.put(
                            "title",
                            rs.getString("title")
                    );

                    job.put(
                            "companyName",
                            rs.getString(
                                    "company_name"
                            )
                    );

                    job.put(
                            "location",
                            rs.getString(
                                    "location"
                            )
                    );

                    job.put(
                            "jobType",
                            rs.getString(
                                    "job_type"
                            )
                    );

                    job.put(
                            "status",
                            rs.getString(
                                    "status"
                            )
                    );

                    job.put(
                            "postedAt",
                            rs.getTimestamp(
                                    "posted_at"
                            )
                    );

                    job.put(
                            "applicantCount",
                            rs.getInt(
                                    "applicant_count"
                            )
                    );

                    jobs.add(job);
                }
            }
        }

        return jobs;
    }


    // ==================================================
    // ADMIN - RECENT JOBS
    // ==================================================

    public static List<Map<String, Object>>
    getRecentJobsForAdmin()
            throws SQLException {

        List<Map<String, Object>> jobs =
                new ArrayList<>();

        String sql = """
        SELECT
            j.job_id,
            j.title,
            j.company_name,
            j.location,
            j.posted_at,
            j.status,

            (
                SELECT COUNT(*)
                FROM applications a
                WHERE a.job_id = j.job_id
            ) AS applicant_count

        FROM jobs j

        ORDER BY j.posted_at DESC

        LIMIT 5
        """;

        try (Connection con =
                     DBConnection.getConnection();

             PreparedStatement ps =
                     con.prepareStatement(sql);

             ResultSet rs =
                     ps.executeQuery()) {

            while (rs.next()) {

                Map<String, Object> job =
                        new HashMap<>();

                job.put(
                        "jobId",
                        rs.getLong("job_id")
                );

                job.put(
                        "title",
                        rs.getString("title")
                );

                job.put(
                        "companyName",
                        rs.getString(
                                "company_name"
                        )
                );

                job.put(
                        "location",
                        rs.getString(
                                "location"
                        )
                );

                job.put(
                        "postedAt",
                        rs.getTimestamp(
                                "posted_at"
                        )
                );

                job.put(
                        "status",
                        rs.getString(
                                "status"
                        )
                );

                job.put(
                        "applicantCount",
                        rs.getInt(
                                "applicant_count"
                        )
                );

                jobs.add(job);
            }
        }

        return jobs;
    }


    // ==================================================
    // ADMIN - JOB STATISTICS
    // ==================================================

    public static Map<String, Object>
    getAdminJobStats()
            throws SQLException {

        Map<String, Object> stats =
                new HashMap<>();

        String totalJobsSql = """
        SELECT COUNT(*)
        FROM jobs
        """;

        String publishedJobsSql = """
        SELECT COUNT(*)
        FROM jobs
        WHERE status = 'OPEN'
        """;

        String pendingJobsSql = """
        SELECT COUNT(*)
        FROM jobs
        WHERE status = 'DRAFT'
        """;

        /*
         * Current jobs.status ENUM contains:
         * OPEN, CLOSED, DRAFT
         *
         * There is currently no REJECTED status.
         * Therefore rejectedJobs is 0 for now.
         */

        try (Connection con =
                     DBConnection.getConnection()) {

            try (PreparedStatement ps =
                         con.prepareStatement(
                                 totalJobsSql);

                 ResultSet rs =
                         ps.executeQuery()) {

                if (rs.next()) {

                    stats.put(
                            "totalJobs",
                            rs.getInt(1)
                    );
                }
            }


            try (PreparedStatement ps =
                         con.prepareStatement(
                                 publishedJobsSql);

                 ResultSet rs =
                         ps.executeQuery()) {

                if (rs.next()) {

                    stats.put(
                            "publishedJobs",
                            rs.getInt(1)
                    );
                }
            }


            try (PreparedStatement ps =
                         con.prepareStatement(
                                 pendingJobsSql);

                 ResultSet rs =
                         ps.executeQuery()) {

                if (rs.next()) {

                    stats.put(
                            "pendingJobs",
                            rs.getInt(1)
                    );
                }
            }
        }

        stats.put(
                "rejectedJobs",
                0
        );

        return stats;
    }


    // ==================================================
    // ADMIN - ALL JOBS
    // ==================================================

    public static List<Map<String, Object>>
    getAllJobsForAdmin()
            throws SQLException {

        List<Map<String, Object>> jobs =
                new ArrayList<>();

        String sql = """
        SELECT
            j.job_id,
            j.title,
            j.company_name,
            j.location,
            j.job_type,
            j.experience_level,
            j.posted_at,
            j.status,

            (
                SELECT COUNT(*)
                FROM applications a
                WHERE a.job_id = j.job_id
            ) AS applicant_count

        FROM jobs j

        ORDER BY j.posted_at DESC
        """;

        try (Connection con =
                     DBConnection.getConnection();

             PreparedStatement ps =
                     con.prepareStatement(sql);

             ResultSet rs =
                     ps.executeQuery()) {

            while (rs.next()) {

                Map<String, Object> job =
                        new HashMap<>();

                job.put(
                        "jobId",
                        rs.getLong("job_id")
                );

                job.put(
                        "title",
                        rs.getString("title")
                );

                job.put(
                        "companyName",
                        rs.getString(
                                "company_name"
                        )
                );

                job.put(
                        "location",
                        rs.getString(
                                "location"
                        )
                );

                job.put(
                        "jobType",
                        rs.getString(
                                "job_type"
                        )
                );

                job.put(
                        "experienceLevel",
                        rs.getString(
                                "experience_level"
                        )
                );

                job.put(
                        "postedAt",
                        rs.getTimestamp(
                                "posted_at"
                        )
                );

                job.put(
                        "status",
                        rs.getString(
                                "status"
                        )
                );

                job.put(
                        "applicantCount",
                        rs.getInt(
                                "applicant_count"
                        )
                );

                jobs.add(job);
            }
        }

        return jobs;
    }
    // ==================================================
// ADMIN - FILTER JOBS
// ==================================================

    public static List<Map<String, Object>> getFilteredJobsForAdmin(
            String keyword,
            String status,
            String jobType)
            throws SQLException {

        List<Map<String, Object>> jobs =
                new ArrayList<>();

        StringBuilder sql = new StringBuilder("""
        SELECT
            j.job_id,
            j.title,
            j.company_name,
            j.location,
            j.job_type,
            j.experience_level,
            j.posted_at,
            j.status,

            (
                SELECT COUNT(*)
                FROM applications a
                WHERE a.job_id = j.job_id
            ) AS applicant_count

        FROM jobs j
        WHERE 1 = 1
        """);

        List<String> parameters =
                new ArrayList<>();


        // Keyword filter
        if (keyword != null && !keyword.isBlank()) {

            sql.append("""
            AND (
                j.title LIKE ?
                OR j.company_name LIKE ?
                OR j.location LIKE ?
            )
            """);

            String searchKeyword =
                    "%" + keyword.trim() + "%";

            parameters.add(searchKeyword);
            parameters.add(searchKeyword);
            parameters.add(searchKeyword);
        }


        // Status filter
        if (status != null && !status.isBlank()) {

            sql.append(
                    " AND j.status = ? "
            );

            parameters.add(status);
        }


        // Job type filter
        if (jobType != null && !jobType.isBlank()) {

            sql.append(
                    " AND j.job_type = ? "
            );

            parameters.add(jobType);
        }


        sql.append("""
        ORDER BY j.posted_at DESC
        """);


        try (Connection con =
                     DBConnection.getConnection();

             PreparedStatement ps =
                     con.prepareStatement(
                             sql.toString())) {

            int index = 1;

            for (String parameter : parameters) {

                ps.setString(
                        index++,
                        parameter
                );
            }


            try (ResultSet rs =
                         ps.executeQuery()) {

                while (rs.next()) {

                    Map<String, Object> job =
                            new HashMap<>();


                    job.put(
                            "jobId",
                            rs.getLong("job_id")
                    );

                    job.put(
                            "title",
                            rs.getString("title")
                    );

                    job.put(
                            "companyName",
                            rs.getString(
                                    "company_name"
                            )
                    );

                    job.put(
                            "location",
                            rs.getString("location")
                    );

                    job.put(
                            "jobType",
                            rs.getString("job_type")
                    );

                    job.put(
                            "experienceLevel",
                            rs.getString(
                                    "experience_level"
                            )
                    );

                    job.put(
                            "postedAt",
                            rs.getTimestamp(
                                    "posted_at"
                            )
                    );

                    job.put(
                            "status",
                            rs.getString("status")
                    );

                    job.put(
                            "applicantCount",
                            rs.getInt(
                                    "applicant_count"
                            )
                    );


                    jobs.add(job);
                }
            }
        }


        return jobs;
    }

}