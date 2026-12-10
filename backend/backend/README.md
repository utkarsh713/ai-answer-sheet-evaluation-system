# PROMOTE Java backend (Spring Boot 3, Java 21, MySQL 8)

**Status: foundation only, written but NOT yet compiled or tested** (the build sandbox could not reach Maven Central). Run the steps below
and fix anything `mvn test` reports. Implemented: JWT auth, catalog, exams/questions/answer keys/rubrics, validated uploads, dashboard
summary. Not implemented: AI-service client, evaluation jobs, review, publication, student results, re-evaluation, analytics, notifications.

## Windows setup (PowerShell, from `backend\java-backend`)
```
java -version            # needs 21
mvn -v                   # install Maven 3.9+ if missing (then optionally: mvn -N wrapper:wrapper to create mvnw.cmd)
mvn test                 # uses an in-memory H2 database, no MySQL needed
```
MySQL (once): create the database and a user (do not recreate an existing one):
`CREATE DATABASE IF NOT EXISTS promote CHARACTER SET utf8mb4; CREATE USER 'promote_user'@'localhost' IDENTIFIED BY '...'; GRANT ALL ON promote.* TO 'promote_user'@'localhost';`
```
$env:SPRING_DATASOURCE_PASSWORD="..."
$env:JWT_SECRET=(python -c "import secrets;print(secrets.token_urlsafe(48))")
mvn spring-boot:run
```
Flyway runs automatically at startup (V1 schema, V2 extra columns). A database that already contains the tables created by the earlier Python Alembic
migration is baselined at V1 instead of being recreated; V2 then only adds three columns. Back up first.

First admin (development only; no default password exists):
```
$env:PROMOTE_BOOTSTRAP_ENABLED="true"; $env:BOOTSTRAP_ADMIN_EMAIL="you@college.edu"; $env:BOOTSTRAP_ADMIN_NAME="Your Name"; $env:BOOTSTRAP_ADMIN_PASSWORD="at-least-12-chars"
mvn spring-boot:run     # then stop it, remove those variables, and start normally
```
Health `http://localhost:8080/actuator/health` - Swagger `http://localhost:8080/swagger-ui/index.html`.
Frontend: set `VITE_API_BASE_URL=http://localhost:8080` (the React services add `/api/v1`).

## Design notes
- Packages: `config`, `security`, `common`, `domain` (JPA entities), `repo`, and one package per feature (`auth`, `catalog`, `exam`, `upload`, `dashboard`).
- Authorization is enforced on the server (`@PreAuthorize` plus an exam-access check in `ExamService.getAccessible`).
- JSON-style columns (variants, criteria...) are TEXT holding JSON; tables not yet used by code (jobs, evaluations, reviews, results...) already exist in V1.
- Login rate limiting and the upload size cap are per process / per request; use a shared store if you run several instances.
