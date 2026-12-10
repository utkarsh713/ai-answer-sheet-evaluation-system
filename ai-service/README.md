# PROMOTE AI Service

FastAPI-based AI service for the PROMOTE AI Answer Sheet Evaluation System.

## 1. Project Overview

This service handles document uploads, OCR text extraction, document structuring and AI-based answer evaluation.

### Architecture

React Frontend → Spring Boot Backend → FastAPI AI Service

Default AI Service URL:
http://localhost:8000

## 2. Technology Stack

- Python 3.12
- FastAPI
- Uvicorn
- Google Gemini API
- deAPI LightOnOCR
- Tesseract OCR
- PyMuPDF
- PyPDF
- OpenCV
- Pillow

## 3. Prerequisites

Install the following:

- Python 3.12
- pip
- Tesseract OCR (for local Hindi and fallback OCR)
- Git (optional)

You also need valid API credentials for:
- deAPI
- Google Gemini

## 4. Installation on Windows

Open PowerShell inside the ai-service directory.

Create virtual environment:

    py -3.12 -m venv .venv

Activate virtual environment:

    .\.venv\Scripts\Activate.ps1

Upgrade pip:

    python -m pip install --upgrade pip

Install dependencies:

    pip install -r requirements.txt

## 5. Environment Configuration

Create your local environment file:

    Copy-Item .env.example .env

Open .env and configure:

    DEAPI_API_KEY=your_deapi_api_key
    OCR_PROVIDER=deapi
    GEMINI_API_KEY=your_gemini_api_key
    GEMINI_MODEL=gemini-3.5-flash-lite

Replace placeholders with your own API credentials.

IMPORTANT:
Never upload or share your .env file.
Never commit API keys to GitHub.

## 6. OCR Configuration

Supported languages:

- eng
- hin
- eng+hin

Supported OCR providers:

- deapi
- tesseract

When OCR_PROVIDER=deapi:

- English image OCR uses deAPI LightOnOCR.
- Hindi and mixed-language OCR use Tesseract.
- If deAPI OCR fails, the current implementation falls back to Tesseract.

When OCR_PROVIDER=tesseract:

- Tesseract is used for OCR.

For Windows, install Tesseract separately and ensure its executable is available in PATH.
Hindi OCR requires the Hindi language data (hin).

## 7. Run the FastAPI Service

Start the service:

    python -m uvicorn main:app --host 0.0.0.0 --port 8000

Service URL:

    http://localhost:8000

Health endpoint:

    http://localhost:8000/health

Interactive API documentation:

    http://localhost:8000/docs

## 8. Available API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | /health | Health check |
| POST | /api/v1/documents/upload | Upload document |
| GET | /api/v1/documents/{document_id}/extract | Extract document text |
| GET | /api/v1/documents/{document_id}/structure | Structure extracted content |
| POST | /api/v1/evaluation/evaluate | Evaluate structured answers |

Refer to /docs for exact request schemas and parameters.

## 9. Spring Boot Integration

Configure the Spring Boot backend with:

    AI_SERVICE_URL=http://localhost:8000

Ensure FastAPI is running before testing integration.

If FastAPI runs on another machine, use that machine's reachable IP address instead of localhost and configure network access securely.

## 10. Docker Setup

Build Docker image:

    docker build -t promote-ai-service .

Run container:

    docker run --env-file .env -p 8000:8000 promote-ai-service

The Dockerfile installs Tesseract English and Hindi language packages.

## 11. Testing

Run automated tests:

    python -m unittest discover -s tests -v

Compile Python files:

    python -m compileall -q app tests

## 12. Storage

Uploaded documents are stored at:

    storage/uploads/

This directory is created automatically by the application.

Do not distribute real student answer sheets or confidential documents.

## 13. Security Notes

- Keep API keys private.
- Never share the .env file.
- Do not commit credentials to GitHub.
- Use your own API credentials.
- Protect uploaded student documents.
- Restrict network access when exposing the service outside localhost.

---

PROMOTE AI Service
Answer Sheet Evaluation System
