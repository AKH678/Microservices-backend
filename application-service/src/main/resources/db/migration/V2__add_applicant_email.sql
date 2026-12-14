-- Lets employers contact applicants. Copied from the caller's verified JWT (X-User-Email) at apply time.
ALTER TABLE job_applications ADD COLUMN applicant_email VARCHAR(255) NULL AFTER applicant_id;
