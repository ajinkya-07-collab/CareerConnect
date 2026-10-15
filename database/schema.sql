-- =====================================================================
-- CareerConnect - complete MySQL schema
-- Run once:  mysql -u root -p < database/schema.sql
-- Tables 1-4 match the columns your existing DAOs already use.
-- Tables 5-8 are NEW (needed by the pages that were still static).
-- =====================================================================

CREATE DATABASE IF NOT EXISTS careerconnect
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE careerconnect;

-- 1. USERS ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    user_id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name       VARCHAR(100) NOT NULL,
    email           VARCHAR(150) NOT NULL UNIQUE,
    password_hash   VARCHAR(100) NOT NULL,
    phone           VARCHAR(15),
    role            ENUM('CANDIDATE','RECRUITER','ADMIN') NOT NULL,
    account_status  ENUM('ACTIVE','PENDING','BLOCKED') NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_users_role_status (role, account_status)
) ENGINE=InnoDB;

-- 2. CANDIDATE PROFILES -----------------------------------------------
CREATE TABLE IF NOT EXISTS candidate_profiles (
    candidate_id          BIGINT PRIMARY KEY,
    headline              VARCHAR(200),
    professional_summary  TEXT,
    skills                TEXT,
    education             VARCHAR(150),
    course                VARCHAR(100),
    college               VARCHAR(150),
    graduation_year       INT,
    experience            VARCHAR(100),
    resume_path           VARCHAR(255),
    linkedin_url          VARCHAR(255),
    github_url            VARCHAR(255),
    FOREIGN KEY (candidate_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 3. JOBS ---------------------------------------------------------------
CREATE TABLE IF NOT EXISTS jobs (
    job_id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    recruiter_id            BIGINT NOT NULL,
    title                   VARCHAR(150) NOT NULL,
    company_name            VARCHAR(150) NOT NULL,
    department              VARCHAR(100),
    job_type                VARCHAR(30),
    workplace_type          VARCHAR(30),
    experience_level        VARCHAR(50),
    vacancies               INT DEFAULT 1,
    location                VARCHAR(255),
    country                 VARCHAR(100),
    state                   VARCHAR(100),
    city                    VARCHAR(100),
    salary_min              DECIMAL(12,2),
    salary_max              DECIMAL(12,2),
    salary_currency         VARCHAR(10),
    salary_negotiable       BOOLEAN DEFAULT FALSE,
    summary                 TEXT,
    description             TEXT,
    requirements            TEXT,
    preferred_qualifications TEXT,
    skills                  TEXT,
    minimum_education       VARCHAR(100),
    preferred_degrees       VARCHAR(255),
    application_deadline    DATE,
    contact_email           VARCHAR(150),
    status                  VARCHAR(20) NOT NULL DEFAULT 'DRAFT',   -- DRAFT | OPEN | CLOSED
    posted_at               TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (recruiter_id) REFERENCES users(user_id) ON DELETE CASCADE,
    INDEX idx_jobs_status (status),
    INDEX idx_jobs_recruiter (recruiter_id)
) ENGINE=InnoDB;

-- 4. APPLICATIONS -------------------------------------------------------
CREATE TABLE IF NOT EXISTS applications (
    application_id  BIGINT AUTO_INCREMENT PRIMARY KEY,
    candidate_id    BIGINT NOT NULL,
    job_id          BIGINT NOT NULL,
    cover_letter    TEXT,
    status          VARCHAR(20) NOT NULL DEFAULT 'APPLIED',  -- APPLIED | UNDER_REVIEW | SHORTLISTED | REJECTED
    applied_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_candidate_job (candidate_id, job_id),
    FOREIGN KEY (candidate_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (job_id)       REFERENCES jobs(job_id)  ON DELETE CASCADE
) ENGINE=InnoDB;

-- ===================== NEW TABLES ====================================

-- 5. SAVED JOBS (candidate/saved-jobs.html) ------------------------------
CREATE TABLE IF NOT EXISTS saved_jobs (
    saved_id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    candidate_id  BIGINT NOT NULL,
    job_id        BIGINT NOT NULL,
    saved_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_saved (candidate_id, job_id),
    FOREIGN KEY (candidate_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (job_id)       REFERENCES jobs(job_id)  ON DELETE CASCADE
) ENGINE=InnoDB;

-- 6. COMPANY PROFILES (recruiter/company-profile.html) -------------------
CREATE TABLE IF NOT EXISTS company_profiles (
    recruiter_id   BIGINT PRIMARY KEY,
    company_name   VARCHAR(150),
    tagline        VARCHAR(200),
    description    TEXT,
    industry       VARCHAR(100),
    company_size   VARCHAR(50),
    founded_year   INT,
    company_type   VARCHAR(50),
    website        VARCHAR(255),
    linkedin_url   VARCHAR(255),
    facebook_url   VARCHAR(255),
    twitter_url    VARCHAR(255),
    country        VARCHAR(100),
    state          VARCHAR(100),
    city           VARCHAR(100),
    postal_code    VARCHAR(20),
    address        VARCHAR(255),
    contact_name   VARCHAR(100),
    designation    VARCHAR(100),
    contact_email  VARCHAR(150),
    contact_phone  VARCHAR(20),
    updated_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                   ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (recruiter_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 7. USER PREFERENCES (notification + privacy toggles on all 3 settings pages)
CREATE TABLE IF NOT EXISTS user_preferences (
    user_id     BIGINT NOT NULL,
    pref_key    VARCHAR(60) NOT NULL,
    pref_value  VARCHAR(255) NOT NULL,
    PRIMARY KEY (user_id, pref_key),
    FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 8. PLATFORM SETTINGS (admin/settings.html) ------------------------------
CREATE TABLE IF NOT EXISTS platform_settings (
    setting_key    VARCHAR(60) PRIMARY KEY,
    setting_value  VARCHAR(255) NOT NULL
) ENGINE=InnoDB;

INSERT IGNORE INTO platform_settings (setting_key, setting_value) VALUES
    ('platformName',  'CareerConnect'),
    ('supportEmail',  'support@careerconnect.com'),
    ('jobApproval',   'automatic');
