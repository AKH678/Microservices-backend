-- application_db: one row per (job, applicant). job_title and employer_id are copied from
-- job-service at apply time (database-per-service: no cross-database joins or foreign keys).
CREATE TABLE job_applications (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    job_id        BIGINT        NOT NULL,
    job_title     VARCHAR(255)  NULL,
    employer_id   BIGINT        NULL,
    applicant_id  BIGINT        NOT NULL,
    resume_url    VARCHAR(1000) NULL,
    cover_letter  VARCHAR(2000) NULL,
    status        VARCHAR(20)   NOT NULL DEFAULT 'APPLIED',
    applied_at    DATETIME(6)   NULL,
    updated_at    DATETIME(6)   NULL,
    PRIMARY KEY (id),
    -- one application per job per applicant; also serves lookups by job_id
    CONSTRAINT uk_job_applications_job_applicant UNIQUE (job_id, applicant_id),
    CONSTRAINT chk_job_applications_status
        CHECK (status IN ('APPLIED', 'UNDER_REVIEW', 'ACCEPTED', 'REJECTED')),
    INDEX idx_job_applications_applicant (applicant_id),
    INDEX idx_job_applications_employer (employer_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
