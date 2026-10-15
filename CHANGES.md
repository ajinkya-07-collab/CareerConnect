# CareerConnect – what changed

## 1. Set up the database
Run `database/schema.sql` once (MySQL). It creates your 4 existing tables
(columns taken from your DAOs) plus 4 new ones:
`saved_jobs`, `company_profiles`, `user_preferences`, `platform_settings`.
If your 4 existing tables already exist, only run the "NEW TABLES" part.

## 2. Pages that were still static -> now dynamic
| Page | New handler | New DAO |
|---|---|---|
| admin/recruiters.html | AdminRecruitersHandler | RecruiterAdminDAO |
| admin/reports.html | AdminReportsHandler | ReportDAO |
| admin/settings.html | AdminSettingsHandler | SettingsDAO |
| candidate/saved-jobs.html | CandidateSavedJobsHandler | SavedJobDAO |
| candidate/settings.html | CandidateSettingsHandler | SettingsDAO |
| recruiter/company-profile.html | RecruiterCompanyProfileHandler | CompanyProfileDAO |
| recruiter/settings.html | RecruiterSettingsHandler | SettingsDAO, CompanyProfileDAO |

New shared helper: `PageSupport.java` (session check, templates, escaping, form parsing).

## 3. Existing files edited
- `Main.java` – 7 new `createContext(...)` lines.
- `JobDetailsHandler.java` + `job-details.html` – working Save Job / Saved button.
- The 7 HTML templates above – fake data replaced by `{{PLACEHOLDERS}}`, forms now post to real URLs,
  stray ``` markdown fences removed, Logout turned into a POST form.

## 4. Not changed (but worth knowing)
- `CandidateApplicationsHandler`, `CandidateDashboardHandler`, `EditJobHandler`, `JobDetailsHandler`
  read their HTML with `Path.of("src/main/resources/...")`, so they only work when the app is started
  from the project root. The new handlers load templates from the classpath.
- Sidebar Logout on the other admin/recruiter pages is still a plain link to login.html (it does not end the session).
- `DBConnection.java` still has the DB password in source.
