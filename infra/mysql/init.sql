-- Database-per-service: each microservice owns its own MySQL database.
-- Runs once, the first time the MySQL container starts with an empty data volume.
-- Tables are created by each service's Flyway migrations, not here.
CREATE DATABASE IF NOT EXISTS auth_db         CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS job_db          CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS application_db  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS notification_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- The application user (created by the image from MYSQL_USER) gets access to these databases only.
GRANT ALL PRIVILEGES ON auth_db.*         TO 'jobportal'@'%';
GRANT ALL PRIVILEGES ON job_db.*          TO 'jobportal'@'%';
GRANT ALL PRIVILEGES ON application_db.*  TO 'jobportal'@'%';
GRANT ALL PRIVILEGES ON notification_db.* TO 'jobportal'@'%';
FLUSH PRIVILEGES;
