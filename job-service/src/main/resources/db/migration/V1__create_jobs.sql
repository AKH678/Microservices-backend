-- job_db: job postings and their required skills.
CREATE TABLE jobs (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    title            VARCHAR(255)  NOT NULL,
    description      VARCHAR(4000) NULL,
    company          VARCHAR(255)  NOT NULL,
    location         VARCHAR(255)  NULL,
    employment_type  VARCHAR(20)   NULL,
    min_salary       DOUBLE        NULL,
    max_salary       DOUBLE        NULL,
    employer_id      BIGINT        NOT NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    created_at       DATETIME(6)   NULL,
    updated_at       DATETIME(6)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT chk_jobs_status CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT chk_jobs_employment_type
        CHECK (employment_type IS NULL OR employment_type IN ('FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERNSHIP')),
    -- GET /api/jobs lists OPEN jobs; GET /api/jobs/employer/{id} lists by owner
    INDEX idx_jobs_status_created (status, created_at),
    INDEX idx_jobs_employer (employer_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE job_skills (
    job_id  BIGINT       NOT NULL,
    skill   VARCHAR(255) NULL,
    INDEX idx_job_skills_job (job_id),
    INDEX idx_job_skills_skill (skill),
    CONSTRAINT fk_job_skills_job FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
