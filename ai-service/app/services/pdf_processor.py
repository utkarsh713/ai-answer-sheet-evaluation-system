import os
from uuid import UUID
from app.services.text_normalizer import normalize_ocr_text

from fastapi import HTTPException
from pypdf import PdfReader

from app.core.config import UPLOAD_DIR, ALLOWED_EXTENSIONS

from app.services.ocr_service import (
    extract_image_text,
    render_pdf_pages,
    calculate_text_quality,
)

from app.services.lighton_ocr import (
    process_image as process_lighton_ocr,
)


SUPPORTED_LANGUAGES = {"eng", "hin", "eng+hin"}

SUPPORTED_PROVIDERS = {"deapi", "tesseract"}

MIN_EMBEDDED_TEXT_LENGTH = 30
OCR_DPI = 300


def extract_pdf_text(
    document_id: str,
    language: str = "eng",
) -> dict:

    # --------------------------------------------------
    # 1. Validate document ID
    # --------------------------------------------------

    try:
        validated_id = str(UUID(document_id))

    except (ValueError, TypeError, AttributeError) as exc:
        raise HTTPException(
            status_code=400,
            detail="Invalid document ID.",
        ) from exc

    # --------------------------------------------------
    # 2. Validate language
    # --------------------------------------------------

    if language not in SUPPORTED_LANGUAGES:
        raise HTTPException(
            status_code=400,
            detail="Unsupported language. Use eng, hin, or eng+hin.",
        )

    # --------------------------------------------------
    # 3. Read OCR provider configuration
    # --------------------------------------------------

    ocr_provider = os.getenv(
        "OCR_PROVIDER",
        "tesseract",
    ).lower()

    if ocr_provider not in SUPPORTED_PROVIDERS:
        raise HTTPException(
            status_code=500,
            detail="Invalid OCR_PROVIDER configuration.",
        )

    # --------------------------------------------------
    # 4. Locate uploaded document
    # --------------------------------------------------

    document_path = None

    for extension in ALLOWED_EXTENSIONS:
        candidate = UPLOAD_DIR / f"{validated_id}{extension}"

        if candidate.is_file():
            document_path = candidate
            break

    if document_path is None:
        raise HTTPException(
            status_code=404,
            detail="Uploaded document not found.",
        )

    file_extension = document_path.suffix.lower()
    pdf_path = document_path

    # --------------------------------------------------
    # 4A. DIRECT IMAGE OCR
    # --------------------------------------------------

    if file_extension in {".jpg", ".jpeg", ".png"}:

        result = None
        extraction_method = None

        # Try deAPI LightOnOCR for English.
        if ocr_provider == "deapi" and language == "eng":

            try:
                result = process_lighton_ocr(
                    str(document_path)
                )

                extracted_text = (
                    result.get("text") or ""
                ).strip()

                if not extracted_text:
                    raise ValueError(
                        "LightOnOCR returned empty text."
                    )

                extraction_method = "lighton_ocr"

            except Exception as exc:
                print(f"LightOnOCR failed: {exc}")
                result = None

        # Tesseract OCR / fallback.
        if result is None:

            result = extract_image_text(
                image_path=str(document_path),
                language=language,
                psm=6,
            )

            extracted_text = (
                result.get("text") or ""
            ).strip()

            extraction_method = (
                "tesseract"
                if ocr_provider == "tesseract"
                else "tesseract_fallback"
            )

        # OCR quality.
        if extraction_method == "lighton_ocr":
            quality = calculate_text_quality(extracted_text)
        else:
            quality = result.get("quality", {})

        quality_flag = quality.get(
            "quality_flag",
            "text_extracted_accuracy_unverified",
        )

        if not extracted_text:
            page_status = "no_text_detected"
        elif quality_flag in {
            "review_required",
            "text_extracted_review_recommended",
            "no_text_detected",
        }:
            page_status = "review_required"
        else:
            page_status = "success"

        # Build page response.
        page_result = {
            "page_number": 1,
            "text": extracted_text,
            "clean_text": normalize_ocr_text(extracted_text),
            "extraction_method": extraction_method,
            "status": page_status,
            "quality": quality,
        }

        if extraction_method == "lighton_ocr":

            page_result["provider"] = "deapi"
            page_result["model"] = result.get("model")
            page_result["request_id"] = result.get("request_id")

        else:

            page_result["preprocessing"] = result.get(
                "preprocessing",
                "unknown",
            )

            page_result["psm"] = result.get("psm", 6)

            # Preserve Tesseract confidence metadata.
            confidence = result.get("confidence")

            if confidence is not None:
                page_result["confidence"] = confidence

        return {
            "document_id": validated_id,
            "total_pages": 1,
            "language": language,
            "ocr_provider": ocr_provider,
            "pages": [page_result],
        }

    try:

        # --------------------------------------------------
        # 5. Open PDF
        # --------------------------------------------------

        reader = PdfReader(str(pdf_path), strict=True)

        if reader.is_encrypted:
            raise HTTPException(
                status_code=400,
                detail="Password-protected PDFs are not supported.",
            )

        pages = []
        pages_requiring_ocr = []

        # --------------------------------------------------
        # 6. Extract embedded PDF text
        # --------------------------------------------------

        for page_number, page in enumerate(
            reader.pages,
            start=1,
        ):

            embedded_text = (
                page.extract_text() or ""
            ).strip()

            page_result = {
                "page_number": page_number,
                "text": embedded_text,
                "clean_text": normalize_ocr_text(embedded_text),
                "extraction_method": "embedded_text",
                "status": (
                    "success"
                    if embedded_text
                    else "no_text_detected"
                ),
            }

            pages.append(page_result)

            if len(embedded_text) < MIN_EMBEDDED_TEXT_LENGTH:
                pages_requiring_ocr.append(page_number)

        # --------------------------------------------------
        # 7. Render PDF pages for OCR
        # --------------------------------------------------

        if pages_requiring_ocr:

            ocr_dir = UPLOAD_DIR / "ocr" / validated_id

            rendered_pages = render_pdf_pages(
                pdf_path=str(pdf_path),
                output_dir=str(ocr_dir),
                dpi=OCR_DPI,
            )

            rendered_by_number = {
                item["page_number"]: item
                for item in rendered_pages
            }

            # --------------------------------------------------
            # 8. Process pages requiring OCR
            # --------------------------------------------------

            for page_number in pages_requiring_ocr:

                page_result = pages[page_number - 1]

                rendered = rendered_by_number.get(
                    page_number
                )

                if rendered is None:

                    page_result["status"] = "ocr_failed"
                    page_result["error"] = (
                        "Rendered page image not found."
                    )

                    continue

                image_path = rendered["image_path"]

                try:

                    result = None
                    extraction_method = None

                    # ==========================================
                    # 8A. LIGHTONOCR THROUGH DEAPI
                    # ==========================================

                    # Current LightOnOCR integration has been
                    # tested with English input only.
                    # Hindi requests use Tesseract for now.

                    if (
                        ocr_provider == "deapi"
                        and language == "eng"
                    ):

                        try:

                            result = process_lighton_ocr(
                                image_path
                            )

                            extracted_text = (
                                result.get("text") or ""
                            ).strip()

                            if not extracted_text:
                                raise ValueError(
                                    "LightOnOCR returned empty text."
                                )

                            extraction_method = "lighton_ocr"

                        except Exception as lighton_error:

                            print(
                                f"LightOnOCR failed on page "
                                f"{page_number}: {lighton_error}"
                            )

                            # Fall back to Tesseract.
                            result = None

                    # ==========================================
                    # 8B. TESSERACT / FALLBACK OCR
                    # ==========================================

                    if result is None:

                        result = extract_image_text(
                            image_path=image_path,
                            language=language,
                            psm=6,
                        )

                        extracted_text = (
                            result.get("text") or ""
                        ).strip()

                        extraction_method = (
                            "tesseract"
                            if ocr_provider == "tesseract"
                            else "tesseract_fallback"
                        )

                    # ==========================================
                    # 8C. QUALITY INFORMATION
                    # ==========================================

                    if extraction_method == "lighton_ocr":

                        quality = calculate_text_quality(
                            extracted_text
                        )

                    else:

                        quality = result.get(
                            "quality",
                            {},
                        )

                    quality_flag = quality.get(
                        "quality_flag",
                        "text_extracted_accuracy_unverified",
                    )

                    # ==========================================
                    # 8D. SAVE PAGE METADATA
                    # ==========================================

                    page_result["extraction_method"] = (
                        extraction_method
                    )

                    page_result["quality"] = quality

                    if extraction_method == "lighton_ocr":

                        page_result["provider"] = "deapi"
                        page_result["model"] = result.get(
                            "model"
                        )
                        page_result["request_id"] = result.get(
                            "request_id"
                        )

                    else:

                        page_result["preprocessing"] = (
                            result.get(
                                "preprocessing",
                                "unknown",
                            )
                        )

                        page_result["psm"] = result.get(
                            "psm",
                            6,
                        )

                        # Preserve Tesseract confidence metadata.
                        confidence = result.get("confidence")

                        if confidence is not None:
                            page_result["confidence"] = confidence

                    # ==========================================
                    # 8E. HANDLE EMPTY OCR OUTPUT
                    # ==========================================

                    if not extracted_text:

                        page_result["text"] = ""
                        page_result["status"] = (
                            "no_text_detected"
                        )

                        continue

                    page_result["text"] = extracted_text

                    page_result["clean_text"] = normalize_ocr_text(
                    extracted_text
                )

                    # ==========================================
                    # 8F. REVIEW STATUS
                    # ==========================================

                    review_flags = {
                        "review_required",
                        "text_extracted_review_recommended",
                        "no_text_detected",
                    }

                    if quality_flag in review_flags:

                        page_result["status"] = (
                            "review_required"
                        )

                    else:

                        page_result["status"] = "success"

                except Exception as exc:

                    print(
                        f"OCR failed on page "
                        f"{page_number}: {exc}"
                    )

                    page_result["status"] = "ocr_failed"

                    page_result["error"] = (
                        "OCR processing failed for this page."
                    )

        # --------------------------------------------------
        # 9. Return final response
        # --------------------------------------------------

        return {
            "document_id": validated_id,
            "total_pages": len(pages),
            "language": language,
            "ocr_provider": ocr_provider,
            "pages": pages,
        }

    except HTTPException:
        raise

    except Exception as exc:

        print(f"PDF extraction failed: {exc}")

        raise HTTPException(
            status_code=422,
            detail=(
                "Unable to extract text from this PDF. "
                "Check the PDF format and server logs."
            ),
        ) from exc