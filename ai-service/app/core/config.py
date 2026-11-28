import os
from pathlib import Path

from dotenv import load_dotenv

BASE_DIR = Path(__file__).resolve().parents[2]

# Load environment variables
load_dotenv(BASE_DIR / ".env")

# Storage configuration
UPLOAD_DIR = BASE_DIR / "storage" / "uploads"

MAX_FILE_SIZE = 10 * 1024 * 1024  # 10 MB

ALLOWED_EXTENSIONS = {".pdf", ".png", ".jpg", ".jpeg"}

UPLOAD_DIR.mkdir(parents=True, exist_ok=True)

# deAPI configuration
DEAPI_API_KEY = os.getenv("DEAPI_API_KEY")

DEAPI_OCR_URL = "https://api.deapi.ai/api/v2/images/ocr"

DEAPI_JOB_URL = "https://api.deapi.ai/api/v2/jobs"

DEAPI_MODELS_URL = "https://api.deapi.ai/api/v2/models"

DEAPI_TIMEOUT = 120