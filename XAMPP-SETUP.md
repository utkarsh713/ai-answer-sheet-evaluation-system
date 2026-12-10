# PROMOTE AI – React + Spring Boot + XAMPP MySQL (Phase 1)

This setup connects the existing React/Vite UI to the existing Spring Boot REST API and the MySQL database supplied by XAMPP. It does not claim that OCR/AI evaluation or every workflow is implemented yet.

## 1. Start MySQL in XAMPP

1. Open XAMPP Control Panel.
2. Start **MySQL** (Apache is not required for the backend).
3. Open `http://localhost/phpmyadmin`.
4. Run `database/xampp-create-database.sql` in the SQL tab. The database name must be `promote`.

The default local XAMPP MySQL account is commonly `root` with an empty password. If you changed it, set `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` in the backend terminal before starting Spring Boot.

## 2. Configure a first Admin account (one time)

Open PowerShell in `backend/backend` and run (change the email, name and password):

```powershell
$env:PROMOTE_BOOTSTRAP_ENABLED='true'
$env:BOOTSTRAP_ADMIN_EMAIL='admin@example.com'
$env:BOOTSTRAP_ADMIN_NAME='PROMOTE Admin'
$env:BOOTSTRAP_ADMIN_PASSWORD='Use-A-Strong-Password-Here-123!'
$env:JWT_SECRET='replace-with-a-random-secret-at-least-32-characters-long'
mvn spring-boot:run
```

The bootstrap creates an admin only when no admin exists. After the first successful startup, stop the backend (Ctrl+C), then start it again with bootstrap disabled:

```powershell
$env:PROMOTE_BOOTSTRAP_ENABLED='false'
mvn spring-boot:run
```

Keep the same `JWT_SECRET` value for later starts. For production, always set your own random secret and database credentials; do not use the local development fallback secret.

## 3. Start React

Open a second PowerShell terminal in the project `frontend` folder:

```powershell
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` and `/actuator` requests to Spring Boot on port 8080, so the browser does not need a hard-coded backend URL and API calls avoid local CORS issues.

## 4. Verify the connection

- Backend health: `http://localhost:5173/actuator/health` or `http://localhost:8080/actuator/health`.
- Login: use the Admin email/password created above.
- Dashboard: calls `GET /api/v1/dashboard/summary`.
- Departments: loads `GET /api/v1/departments`; adding a department calls `POST /api/v1/departments`.
- Exams: loads `GET /api/v1/exams`.
- Create Exam: loads departments/programs/subjects and submits `POST /api/v1/exams` with `subject_id`, `exam_date`, `max_marks`, and `duration_minutes`.

## Current scope / honest limitations

This integration phase wires login/JWT, the Vite-to-Spring API path, live dashboard statistics, department listing/creation, exam listing/details/creation, and file upload forms to the backend routes present in this source. The backend currently has no update/deactivate user endpoint, no faculty-assignment management endpoint, and no Python OCR/evaluation service. Those cannot be made real by frontend changes alone; they require backend implementation in the next phase. Existing Faculty/Student/Notifications/Analytics screens still need their individual API workflows connected.
