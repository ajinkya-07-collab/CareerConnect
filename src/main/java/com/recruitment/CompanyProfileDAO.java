package com.recruitment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/** Database access for recruiter/company-profile.html. */
public class CompanyProfileDAO {

    /**
     * Returns the saved company profile. If the recruiter has not saved one
     * yet, the company name falls back to the latest job they posted and the
     * contact fields fall back to their account details.
     */
    public static Map<String, String> getProfile(String email)
            throws SQLException {

        Map<String, String> p = new HashMap<>();

        String userSql = """
                SELECT user_id, full_name, email, phone
                FROM users
                WHERE email = ? AND role = 'RECRUITER'
                """;

        String profileSql = "SELECT * FROM company_profiles WHERE recruiter_id = ?";

        String fallbackSql = """
                SELECT company_name FROM jobs
                WHERE recruiter_id = ?
                ORDER BY posted_at DESC LIMIT 1
                """;

        try (Connection con = DBConnection.getConnection()) {

            long id;

            try (PreparedStatement ps = con.prepareStatement(userSql)) {
                ps.setString(1, email);

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return p;
                    }
                    id = rs.getLong("user_id");
                    p.put("recruiterId", String.valueOf(id));
                    p.put("accountName", rs.getString("full_name"));
                    p.put("accountEmail", rs.getString("email"));
                    p.put("accountPhone", nz(rs.getString("phone")));
                }
            }

            boolean found = false;

            try (PreparedStatement ps = con.prepareStatement(profileSql)) {
                ps.setLong(1, id);

                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        found = true;
                        p.put("companyName", nz(rs.getString("company_name")));
                        p.put("tagline", nz(rs.getString("tagline")));
                        p.put("description", nz(rs.getString("description")));
                        p.put("industry", nz(rs.getString("industry")));
                        p.put("companySize", nz(rs.getString("company_size")));
                        p.put("founded", rs.getObject("founded_year") == null
                                ? "" : String.valueOf(rs.getInt("founded_year")));
                        p.put("companyType", nz(rs.getString("company_type")));
                        p.put("website", nz(rs.getString("website")));
                        p.put("linkedin", nz(rs.getString("linkedin_url")));
                        p.put("facebook", nz(rs.getString("facebook_url")));
                        p.put("twitter", nz(rs.getString("twitter_url")));
                        p.put("country", nz(rs.getString("country")));
                        p.put("state", nz(rs.getString("state")));
                        p.put("city", nz(rs.getString("city")));
                        p.put("postalCode", nz(rs.getString("postal_code")));
                        p.put("address", nz(rs.getString("address")));
                        p.put("contactName", nz(rs.getString("contact_name")));
                        p.put("designation", nz(rs.getString("designation")));
                        p.put("contactEmail", nz(rs.getString("contact_email")));
                        p.put("phone", nz(rs.getString("contact_phone")));
                    }
                }
            }

            p.put("saved", String.valueOf(found));

            // Fill blanks (no saved profile yet, or a row created only by the
            // Settings page) from the latest job and the account details.
            if (!found || p.getOrDefault("companyName", "").isBlank()) {
                String company = "";

                try (PreparedStatement ps = con.prepareStatement(fallbackSql)) {
                    ps.setLong(1, id);

                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            company = nz(rs.getString("company_name"));
                        }
                    }
                }

                p.put("companyName", company);
            }

            fillIfBlank(p, "contactName", p.get("accountName"));
            fillIfBlank(p, "contactEmail", p.get("accountEmail"));
            fillIfBlank(p, "phone", p.get("accountPhone"));
        }

        return p;
    }

    public static void saveProfile(String email, Map<String, String> f)
            throws SQLException {

        String sql = """
                INSERT INTO company_profiles
                    (recruiter_id, company_name, tagline, description,
                     industry, company_size, founded_year, company_type,
                     website, linkedin_url, facebook_url, twitter_url,
                     country, state, city, postal_code, address,
                     contact_name, designation, contact_email, contact_phone)
                SELECT user_id, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                       ?, ?, ?, ?, ?, ?, ?, ?, ?
                FROM users
                WHERE email = ? AND role = 'RECRUITER'
                ON DUPLICATE KEY UPDATE
                    company_name = VALUES(company_name),
                    tagline = VALUES(tagline),
                    description = VALUES(description),
                    industry = VALUES(industry),
                    company_size = VALUES(company_size),
                    founded_year = VALUES(founded_year),
                    company_type = VALUES(company_type),
                    website = VALUES(website),
                    linkedin_url = VALUES(linkedin_url),
                    facebook_url = VALUES(facebook_url),
                    twitter_url = VALUES(twitter_url),
                    country = VALUES(country),
                    state = VALUES(state),
                    city = VALUES(city),
                    postal_code = VALUES(postal_code),
                    address = VALUES(address),
                    contact_name = VALUES(contact_name),
                    designation = VALUES(designation),
                    contact_email = VALUES(contact_email),
                    contact_phone = VALUES(contact_phone)
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            int i = 1;

            ps.setString(i++, f.get("companyName"));
            ps.setString(i++, f.get("tagline"));
            ps.setString(i++, f.get("description"));
            ps.setString(i++, f.get("industry"));
            ps.setString(i++, f.get("companySize"));

            String founded = f.get("founded");

            if (founded == null || founded.isBlank()) {
                ps.setNull(i++, java.sql.Types.INTEGER);
            } else {
                ps.setInt(i++, Integer.parseInt(founded.trim()));
            }

            ps.setString(i++, f.get("companyType"));
            ps.setString(i++, f.get("website"));
            ps.setString(i++, f.get("linkedin"));
            ps.setString(i++, f.get("facebook"));
            ps.setString(i++, f.get("twitter"));
            ps.setString(i++, f.get("country"));
            ps.setString(i++, f.get("state"));
            ps.setString(i++, f.get("city"));
            ps.setString(i++, f.get("postalCode"));
            ps.setString(i++, f.get("address"));
            ps.setString(i++, f.get("contactName"));
            ps.setString(i++, f.get("designation"));
            ps.setString(i++, f.get("contactEmail"));
            ps.setString(i++, f.get("phone"));
            ps.setString(i++, email);

            ps.executeUpdate();
        }
    }

    /** Saves only the recruiter's job title (used by the Settings page). */
    public static void updateDesignation(String email, String designation)
            throws SQLException {

        String sql = """
                INSERT INTO company_profiles (recruiter_id, designation)
                SELECT user_id, ? FROM users
                WHERE email = ? AND role = 'RECRUITER'
                ON DUPLICATE KEY UPDATE designation = VALUES(designation)
                """;

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, designation);
            ps.setString(2, email);
            ps.executeUpdate();
        }
    }

    /** Company name for the sidebar of recruiter pages. */
    public static String getCompanyName(String email) throws SQLException {

        Map<String, String> p = getProfile(email);
        String name = p.getOrDefault("companyName", "");

        return name.isBlank() ? "Your Company" : name;
    }

    private static void fillIfBlank(Map<String, String> p, String key, String fallback) {
        String current = p.get(key);

        if (current == null || current.isBlank()) {
            p.put(key, fallback == null ? "" : fallback);
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
