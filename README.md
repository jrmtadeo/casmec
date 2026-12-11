# CASMEC

CASMEC is a Java 17 Swing hospital-management record system backed by MySQL 8. The desktop client is written in Java; the database is defined in `database/schema.sql`.

Download the complete package, including the database schema, from the
[CASMEC v1.0.0 release](https://github.com/jrmtadeo/casmec/releases/tag/v1.0.0).

## Database setup

1. Install MySQL Server 8. Run the schema as a MySQL administrator from this folder:

   ```cmd
   mysql -u root -p < database\schema.sql
   ```

2. Create a dedicated application login in MySQL with only the permissions the app uses:

   ```sql
   CREATE USER 'casmec_app'@'localhost' IDENTIFIED BY 'replace-with-a-strong-password';
   GRANT SELECT, INSERT, UPDATE ON casmec.* TO 'casmec_app'@'localhost';
   ```

3. Copy `casmec.properties.example` to `casmec.properties` and set `db.username` and `db.password` to that application's credentials. The example disables TLS and enables public-key retrieval for a local development server only; use TLS for any remote database.
4. Start the application. On an empty database, choose **First-time setup** to create the first Admin / Front Desk account. This is the only account bootstrap route; patients cannot self-register.
5. Sign in as Admin / Front Desk, create doctor accounts (including a doctor with a general-practice specialization), then register patients and issue their initial passwords.

The application accepts equivalent connection overrides through `CASMEC_DB_URL`, `CASMEC_DB_USER`, and `CASMEC_DB_PASSWORD`.

## Public portfolio demo

The portfolio demo uses a **separate, disposable TiDB database** populated only
with fictional records. Never point the public API at a clinic or production
database. The `database/demo-seed.sql` file creates a demo account for each
role, with PBKDF2 password hashes stored in the `users` table. The `role` column
already identifies the account type. The portfolio login displays the public
demo credentials; do not reuse these credentials elsewhere.

Apply `database/schema.sql` and then `database/demo-seed.sql` to a new demo
database. For the existing TiDB demo, run `database/web-workflows-migration.sql`
once before deploying the web workflow update. Use a dedicated API database
user with only the permissions required for the portfolio demo:

```sql
CREATE USER 'casmec_web'@'%' IDENTIFIED BY 'use-a-unique-secret';
GRANT SELECT, INSERT, UPDATE ON casmec.users TO 'casmec_web'@'%';
GRANT SELECT, INSERT ON casmec.patients TO 'casmec_web'@'%';
GRANT SELECT, INSERT ON casmec.doctors TO 'casmec_web'@'%';
GRANT SELECT, INSERT, UPDATE ON casmec.appointments TO 'casmec_web'@'%';
GRANT SELECT ON casmec.medical_records TO 'casmec_web'@'%';
GRANT SELECT ON casmec.follow_up_schedules TO 'casmec_web'@'%';
```

Set `CASMEC_DB_URL`, `CASMEC_DB_USER`, and `CASMEC_DB_PASSWORD` as Render
environment variables; never commit these values. Prefer a JDBC URL such as
`jdbc:mysql://<tidb-host>:4000/casmec?sslMode=VERIFY_IDENTITY`, with the user
and password configured separately. TiDB's `mysql://` connection URI is also
accepted; credentials embedded in it are used only when the separate user or
password setting is absent. The hosted API should use this restricted demo
database account. Its write routes are limited to front-desk patient/doctor
setup and doctors recording a visit on an assigned appointment. Web visit
details update the existing appointment row; they do not insert a second
medical-record row.

The Render Blueprint in `render.yaml` deploys the API-only container. Its
`CASMEC_CORS_ORIGINS` value must include the portfolio's origin, and the
portfolio uses `https://casmec-demo-api.onrender.com/api/casmec` by default in
production. Set `VITE_CASMEC_API_URL` to override it. The local API still
defaults to `http://127.0.0.1:8787`.

## Build and run

Requires a JDK 17 and Maven:

```powershell
mvn clean package
java -jar target\casmec-1.0.0.jar
```

For the current built version, you can also double-click `run-casmec.bat` from the `casmec` folder. It starts the desktop app and the local portfolio API.

The desktop application opens the CASMEC login screen and also starts the local portfolio API on `http://127.0.0.1:8787/api/casmec`. Set `CASMEC_API_PORT` to change the API port.

For a clean manual test, use phpMyAdmin or MySQL to run `database\schema.sql`, then start the desktop app and choose **First-time setup**. The database starts with no users or records; create the first Admin / Front Desk account yourself, then add doctors and patients from the application.

## Roles

- **Admin / Front Desk:** create doctor accounts, register patients, issue initial passwords, review appointment requests, assign doctors, and update appointment status.
- **Doctor:** view appointments assigned to them, record a visit's diagnosis, findings, and notes, and optionally schedule a follow-up.
- **Patient:** sign in with credentials issued by the front desk, view only their own records and appointments, and request an appointment with a doctor who previously treated them or request a general doctor for front-desk assignment.

The first sign-in for a front-desk-issued patient or doctor account requires a password change. Passwords are stored as salted PBKDF2-HMAC-SHA256 hashes; SQL access uses prepared statements and role checks in the service layer.

This is a local academic starter application, not a certified clinical system. Do not enter real patient information until the deployment has been reviewed for the clinic's privacy, security, and operational requirements.
