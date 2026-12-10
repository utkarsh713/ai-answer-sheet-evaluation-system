from pathlib import Path
from uuid import uuid4

from fastapi import APIRouter, File, HTTPException, UploadFile
from PIL import Image, UnidentifiedImageError
from pypdf import PdfReader

from app.core.config import (
    ALLOWED_EXTENSIONS,
    MAX_FILE_SIZE,
    UPLOAD_DIR,
)

router = APIRouter(prefix="/api/v1/documents", tags=["Documents"])

CHUNK_SIZE = 1024 * 1024
MAX_IMAGE_PIXELS = 25_000_000
MAX_PDF_PAGES = 200

IMAGE_FORMATS = {
    ".png": "PNG",
    ".jpg": "JPEG",
    ".jpeg": "JPEG",
}


@router.post("/upload")
async def upload_document(file: UploadFile = File(...)):
    original_name = Path(file.filename or "").name
    extension = Path(original_name).suffix.lower()

    if extension not in ALLOWED_EXTENSIONS:
        raise HTTPException(
            status_code=415,
            detail="Only PDF, PNG, JPG and JPEG files are allowed.",
        )

    document_id = str(uuid4())
    stored_path = UPLOAD_DIR / f"{document_id}{extension}"
    total_size = 0

    try:
        with stored_path.open("wb") as destination:
            while True:
                chunk = await file.read(CHUNK_SIZE)

                if not chunk:
                    break

                total_size += len(chunk)

                if total_size > MAX_FILE_SIZE:
                    raise HTTPException(
                        status_code=413,
                        detail="File exceeds the 10 MB limit.",
                    )

                destination.write(chunk)

        if total_size == 0:
            raise HTTPException(
                status_code=400,
                detail="Uploaded file is empty.",
            )

        if extension == ".pdf":
            reader = PdfReader(str(stored_path), strict=True)

            if reader.is_encrypted:
                raise HTTPException(
                    status_code=400,
                    detail="Password-protected PDFs are not supported.",
                )

            page_count = len(reader.pages)

            if page_count == 0:
                raise HTTPException(
                    status_code=400,
                    detail="PDF contains no pages.",
                )

            if page_count > MAX_PDF_PAGES:
                raise HTTPException(
                    status_code=413,
                    detail="PDF exceeds the 200-page limit.",
                )

            document_type = "pdf"

        else:
            with Image.open(stored_path) as image:
                expected_format = IMAGE_FORMATS[extension]

                if image.format != expected_format:
                    raise HTTPException(
                        status_code=400,
                        detail="File content does not match its extension.",
                    )

                width, height = image.size

                if width <= 0 or height <= 0:
                    raise HTTPException(
                        status_code=400,
                        detail="Image dimensions are invalid.",
                    )

                if width * height > MAX_IMAGE_PIXELS:
                    raise HTTPException(
                        status_code=413,
                        detail="Image exceeds the 25-megapixel limit.",
                    )

                image.verify()

            page_count = 1
            document_type = "image"

        return {
            "document_id": document_id,
            "filename": original_name,
            "document_type": document_type,
            "size_bytes": total_size,
            "page_count": page_count,
            "status": "uploaded",
            "message": "Document uploaded and validated successfully.",
        }

    except HTTPException:
        stored_path.unlink(missing_ok=True)
        raise

    except (
        UnidentifiedImageError,
        Image.DecompressionBombError,
        OSError,
        ValueError,
    ) as exc:
        stored_path.unlink(missing_ok=True)

        raise HTTPException(
            status_code=400,
            detail="File is invalid, corrupted, or cannot be processed.",
        ) from exc

    except Exception as exc:
        stored_path.unlink(missing_ok=True)

        raise HTTPException(
            status_code=400,
            detail="Unable to process the uploaded document.",
        ) from exc

    finally:
        await file.close()
