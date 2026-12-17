-- PINPOINT MySQL schema (MySQL 8). PINPOINT runs these itself on start-up when the tables are missing;
-- this copy is for reference and for creating the tables by hand.
-- Each table has readable columns plus doc (JSON), the whole record, which is what PINPOINT reads back.
-- report_officials lists the officials tagged on each report. Times are epoch milliseconds (UTC).

USE pinpoint;

CREATE TABLE IF NOT EXISTS pp_meta (
  name  VARCHAR(40) PRIMARY KEY,
  value BIGINT      NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS users (
  id          BIGINT       PRIMARY KEY,
  email       VARCHAR(254) NOT NULL,
  username    VARCHAR(60)  NULL,
  role        VARCHAR(16)  NOT NULL,
  official_id BIGINT       NULL,
  suspended   BOOLEAN      NOT NULL DEFAULT FALSE,
  created_at  BIGINT       NOT NULL,
  doc         JSON         NOT NULL,
  UNIQUE KEY uq_users_email (email),
  KEY ix_users_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS officials (
  id       BIGINT       PRIMARY KEY,
  name     VARCHAR(160) NOT NULL,
  position VARCHAR(200) NULL,
  barangay VARCHAR(60)  NULL,
  hidden   BOOLEAN      NOT NULL DEFAULT FALSE,
  doc      JSON         NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS reports (
  id                      BIGINT       PRIMARY KEY,
  code                    VARCHAR(20)  NOT NULL,
  owner_id                BIGINT       NOT NULL,
  category                VARCHAR(30)  NULL,
  title                   VARCHAR(200) NULL,
  location_text           VARCHAR(300) NULL,
  lat                     DOUBLE       NULL,
  lng                     DOUBLE       NULL,
  status                  VARCHAR(20)  NULL,
  progress                VARCHAR(20)  NULL,
  created_at              BIGINT       NULL,
  updated_at              BIGINT       NULL,
  verified_at             BIGINT       NULL,
  resolved_at             BIGINT       NULL,
  resolved_by_official_id BIGINT       NULL,
  doc                     JSON         NOT NULL,
  UNIQUE KEY uq_reports_code (code),
  KEY ix_reports_owner (owner_id),
  KEY ix_reports_stage (status, progress)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS report_officials (
  report_id   BIGINT NOT NULL,
  official_id BIGINT NOT NULL,
  PRIMARY KEY (report_id, official_id),
  KEY ix_report_officials_official (official_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS comments (
  id         BIGINT        PRIMARY KEY,
  report_id  BIGINT        NOT NULL,
  user_id    BIGINT        NOT NULL,
  text       VARCHAR(1000) NULL,
  created_at BIGINT        NULL,
  deleted    BOOLEAN       NOT NULL DEFAULT FALSE,
  doc        JSON          NOT NULL,
  KEY ix_comments_report (report_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS reactions (
  report_id  BIGINT      NOT NULL,
  user_id    BIGINT      NOT NULL,
  type       VARCHAR(20) NOT NULL,
  created_at BIGINT      NULL,
  doc        JSON        NOT NULL,
  PRIMARY KEY (report_id, user_id, type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS notifications (
  id         BIGINT      PRIMARY KEY,
  user_id    BIGINT      NOT NULL,
  type       VARCHAR(20) NULL,
  report_id  BIGINT      NULL,
  is_read    BOOLEAN     NOT NULL DEFAULT FALSE,
  created_at BIGINT      NULL,
  doc        JSON        NOT NULL,
  KEY ix_notifications_user (user_id, is_read)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS audit_log (
  id        BIGINT       PRIMARY KEY,
  at        BIGINT       NOT NULL,
  actor_id  BIGINT       NOT NULL,
  role      VARCHAR(10)  NULL,
  action    VARCHAR(30)  NOT NULL,
  report_id BIGINT       NULL,
  user_id   BIGINT       NULL,
  detail    VARCHAR(400) NULL,
  doc       JSON         NOT NULL,
  KEY ix_audit_at (at),
  KEY ix_audit_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
