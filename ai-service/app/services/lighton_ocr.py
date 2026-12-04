import os
import time
from io import BytesIO
from pathlib import Path

import requests
from PIL import Image, ImageOps
from dotenv import load_dotenv


# --------------------------------------------------
# CONFIGURATION
# --------------------------------------------------

BASE_DIR = Path(__file__).resolve().parents[2]

load_dotenv(BASE_DIR / ".env")

API_KEY = os.getenv("DEAPI_API_KEY")

OCR_API_URL = "https://api.deapi.ai/api/v2/images/ocr"

JOB_STATUS_URL = "https://api.deapi.ai/api/v2/jobs"

MODEL = "LightOnOcr_3_4B_Q8"

POLL_INTERVAL = 2
MAX_WAIT_TIME = 120

MAX_IMAGE_DIMENSION = 2048
MAX_FILE_SIZE = 10 * 1024 * 1024


# --------------------------------------------------
# API HEADERS
# --------------------------------------------------

def get_headers():

    if not API_KEY:
        raise ValueError(
            "DEAPI_API_KEY not found in .env"
        )

    return {
        "Authorization": f"Bearer {API_KEY}",
        "Accept": "application/json",
    }


# --------------------------------------------------
# IMAGE OPTIMIZATION
# --------------------------------------------------

def prepare_image(image_path: str):

    image_path = Path(image_path)

    if not image_path.is_file():
        raise FileNotFoundError(
            f"Image not found: {image_path}"
        )

    with Image.open(image_path) as original:

        # Correct image orientation using EXIF.
        image = ImageOps.exif_transpose(original)

        # JPEG requires RGB-compatible image.
        image = image.convert("RGB")

        # Preserve aspect ratio.
        image.thumbnail(
            (
                MAX_IMAGE_DIMENSION,
                MAX_IMAGE_DIMENSION,
            ),
            Image.Resampling.LANCZOS,
        )

        # Create compressed JPEG in memory.
        for quality in (90, 85, 80, 75, 70):

            buffer = BytesIO()

            image.save(
                buffer,
                format="JPEG",
                quality=quality,
                optimize=True,
            )

            image_size = buffer.tell()

            print(
                f"JPEG quality: {quality}, "
                f"dimensions: {image.size}, "
                f"size: {image_size / 1024:.2f} KB"
            )

            if image_size <= MAX_FILE_SIZE:
                buffer.seek(0)
                return buffer

            buffer.close()

        raise ValueError(
            "Unable to compress image below 10 MB."
        )


# --------------------------------------------------
# SUBMIT OCR JOB
# --------------------------------------------------

def submit_ocr_job(image_path: str) -> str:

    headers = get_headers()

    # Original PNG remains untouched.
    # Optimized JPEG exists only in memory.
    image_buffer = prepare_image(image_path)

    try:

        payload = {
            "model": MODEL,
            "format": "text",
            "return_result_in_response": "true",
            "language": "en",
        }

        files = {
            "image": (
                f"{Path(image_path).stem}.jpg",
                image_buffer,
                "image/jpeg",
            )
        }

        response = requests.post(
            OCR_API_URL,
            headers=headers,
            data=payload,
            files=files,
            timeout=240,
        )

        if not response.ok:

            print(
                "deAPI HTTP Status:",
                response.status_code,
            )

            print(
                "deAPI Error Response:",
                response.text[:2000],
            )

        response.raise_for_status()

        result = response.json()

        request_id = (
            result.get("data", {}).get("request_id")
        )

        if not request_id:
            raise RuntimeError(
                f"Request ID missing: {result}"
            )

        return request_id

    finally:

        image_buffer.close()


# --------------------------------------------------
# GET OCR RESULT
# --------------------------------------------------

def get_ocr_result(request_id: str) -> dict:

    headers = get_headers()

    status_url = f"{JOB_STATUS_URL}/{request_id}"

    start_time = time.monotonic()

    while time.monotonic() - start_time < MAX_WAIT_TIME:

        response = requests.get(
            status_url,
            headers=headers,
            timeout=30,
        )

        response.raise_for_status()

        status_response = response.json()

        job = status_response.get("data", {})

        status = str(
            job.get("status", "unknown")
        ).lower()

        if status == "done":

            extracted_text = job.get("result")

            if not extracted_text:
                raise RuntimeError(
                    "OCR completed but no text was returned."
                )

            return {
                "status": "success",
                "provider": "deapi",
                "model": MODEL,
                "request_id": request_id,
                "text": extracted_text,
            }

        if status in {
            "error",
            "failed",
            "cancelled",
            "canceled",
        }:

            raise RuntimeError(
                f"LightOnOCR job failed: {status_response}"
            )

        time.sleep(POLL_INTERVAL)

    raise TimeoutError(
        f"OCR processing timed out. Request ID: {request_id}"
    )


# --------------------------------------------------
# PROCESS IMAGE
# --------------------------------------------------

def process_image(image_path: str) -> dict:

    request_id = submit_ocr_job(image_path)

    result = get_ocr_result(request_id)

    return result