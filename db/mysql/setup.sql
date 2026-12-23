-- PINPOINT: create the MySQL database and the account the app signs in with.
-- Run once as the MySQL root user (it asks for root's password):
--   "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p < db\mysql\setup.sql
-- or open this file in MySQL Workbench and run it.
-- Then set db.type=mysql in config/pinpoint.properties and start PINPOINT (run.bat / run.sh).
-- On the first start PINPOINT creates its tables (see schema.sql) and copies data/pinpoint-db.json into MySQL.
--
-- The account is created for localhost, 127.0.0.1 and ::1 (servers that skip host-name lookup match by IP).
-- The password below must match db.password in config/pinpoint.properties. It is for a local test
-- database only: change both before a real pilot.

CREATE DATABASE IF NOT EXISTS pinpoint CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'pinpoint'@'localhost' IDENTIFIED BY 'Pp-KhcvGWRmGEqQePe9mt';
ALTER USER 'pinpoint'@'localhost' IDENTIFIED BY 'Pp-KhcvGWRmGEqQePe9mt';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX ON pinpoint.* TO 'pinpoint'@'localhost';

CREATE USER IF NOT EXISTS 'pinpoint'@'127.0.0.1' IDENTIFIED BY 'Pp-KhcvGWRmGEqQePe9mt';
ALTER USER 'pinpoint'@'127.0.0.1' IDENTIFIED BY 'Pp-KhcvGWRmGEqQePe9mt';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX ON pinpoint.* TO 'pinpoint'@'127.0.0.1';

CREATE USER IF NOT EXISTS 'pinpoint'@'::1' IDENTIFIED BY 'Pp-KhcvGWRmGEqQePe9mt';
ALTER USER 'pinpoint'@'::1' IDENTIFIED BY 'Pp-KhcvGWRmGEqQePe9mt';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX ON pinpoint.* TO 'pinpoint'@'::1';
FLUSH PRIVILEGES;
