# PROMOTE AI: React + Spring Boot + XAMPP MySQL + FastAPI

This source package wires the existing FastAPI OCR/Gemini service behind Spring Boot. The browser only calls Spring Boot; DEAPI and Gemini keys stay in the Python service `.env`.

## Local services

- XAMPP MySQL: `127.0.0.1:3306`, database `promote`
- React/Vite: `http://localhost:5173`
- Spring Boot: `http://localhost:8080`
- FastAPI: `http://localhost:8000`

## 1. XAMPP

Start MySQL in XAMPP. Keep the existing `promote` database and Flyway tables. Do not delete the database or rerun old migration SQL manually. The backend defaults to MySQL `root` with an empty password; set `SPRING_DATASOURCE_PASSWORD` if yours differs.

## 2. Python AI service (PowerShell terminal 1)

Install Python 3.12 and Tesseract OCR (include English and Hindi language data if Hindi OCR is needed). From the project root:

```powershell
cd ai-service
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
Copy-Item .env.example .env
notepad .env
```

Put authorized credentials in `ai-service/.env`:

```env
DEAPI_API_KEY=your_deapi_key
OCR_PROVIDER=deapi
GEMINI_API_KEY=your_gemini_key
GEMINI_MODEL=gemini-3.5-flash-lite
```

Do not share `.env`, commit it, or put these keys in React/Spring configuration. Then run:

```powershell
python -m uvicorn main:app --host 127.0.0.1 --port 8000 --reload
```

Verify `http://localhost:8000/health` and `http://localhost:8000/docs`.

## 3. Spring Boot (PowerShell terminal 2)

```powershell
cd backend\backend
$env:SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/promote?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC'
$env:SPRING_DATASOURCE_USERNAME='root'
$env:SPRING_DATASOURCE_PASSWORD=''
$env:JWT_SECRET='replace-with-a-random-secret-at-least-32-characters-long'
$env:AI_SERVICE_URL='http://localhost:8000'
mvn clean spring-boot:run
```

Use your actual XAMPP MySQL password if it is not empty. Keep the same JWT secret between restarts. Bootstrap an admin only if you do not already have one, using the existing bootstrap variables described in `XAMPP-SETUP.md`.

## 4. React (PowerShell terminal 3)

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Sign in with your existing admin/faculty account.

## 5. Real evaluation workflow

1. Create an exam and configure its questions in Spring Boot.
2. Upload its question paper from **Question Papers**. This stores the file in Spring's storage and sets `exams.question_paper_path`.
3. Upload a student answer sheet from **Answer Sheets**. Enter the student's exact enrollment number. The success card shows the generated Submission ID.
4. Open **Evaluation**, enter Exam ID and Submission ID, choose OCR language, and run evaluation.
5. Spring Boot sends the stored question paper and answer sheet to FastAPI, invokes OCR/structuring/Gemini evaluation, then stores question-level AI suggestions in `evaluation_jobs` and `question_evaluations`.
6. AI suggestions are marked for faculty review. They are not published as final marks automatically.

Protected Spring endpoint: `POST /api/v1/exams/{examId}/submissions/{submissionId}/evaluate` with JSON `{ "language": "eng" }` (also `hin` or `eng+hin`). A valid ADMIN or assigned FACULTY JWT is required.

## Important limitations / operational notes

- FastAPI's upload limit in this service is 10 MB; keep answer sheets and question papers within that limit.
- The AI evaluation pipeline requires valid DEAPI and Gemini credentials and working network access. OCR can also require Tesseract installed on Windows and available in PATH.
- The FastAPI service currently keeps its own temporary document copies in `ai-service/storage/uploads`; Spring remains the system of record for exams, submissions and evaluation rows.
- Evaluation persists only question numbers that can be matched to configured `exam_questions` in MySQL. Configure question numbers consistently (e.g. `Q1` / `1`) before evaluation.
- Faculty approval is mandatory. This patch does not auto-publish results.
- Other mock-backed screens such as the existing sample Analytics/Results/Student views still need their own API CRUD work; this package specifically connects the provided OCR/Gemini AI service into the existing exam/submission workflow and does not claim every application module is production-complete.
