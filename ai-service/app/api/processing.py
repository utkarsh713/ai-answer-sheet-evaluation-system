import logging
from typing import Literal

from fastapi import APIRouter, Query, HTTPException

from app.services.pdf_processor import extract_pdf_text
from app.services.gemini_answer_structurer import (
    structure_answers_with_gemini,
)


logger = logging.getLogger(__name__)


router = APIRouter(
    prefix="/api/v1/documents",
    tags=["Document Processing"],
)


# =====================================================
# 1. OCR REVIEW PROPAGATION HELPER
# =====================================================

def apply_ocr_review_flags(
    structured_data: dict,
    pages: list[dict],
) -> dict:

    """
    Propagate OCR page-level review flags to:

    1. Answer subparts
    2. Parent questions
    3. Overall structuring result

    Does not modify OCR text or call external APIs.
    """

    review_page_numbers = set()

    review_statuses = {
        "review_required",
        "ocr_failed",
        "failed",
        "error",
    }

    review_quality_flags = {
        "text_extracted_review_recommended",
        "no_text_detected",
    }

    for page in pages:

        page_number = page.get("page_number")

        if not isinstance(page_number, int) or page_number < 1:
            continue

        page_status = str(
            page.get("status", "")
        ).lower()

        quality = page.get("quality") or {}

        quality_flag = str(
            quality.get("quality_flag", "")
        ).lower()

        if (
            page_status in review_statuses
            or quality_flag in review_quality_flags
        ):
            review_page_numbers.add(page_number)

    questions = structured_data.get("questions", [])

    for question in questions:

        question_review_reasons = question.get(
            "review_reasons"
        ) or []

        question_review_pages = set()

        question_pages = question.get(
            "answer_pages",
            [],
        )

        for page_number in question_pages:

            if page_number in review_page_numbers:
                question_review_pages.add(page_number)

        subparts = question.get("subparts", [])

        for subpart in subparts:

            subpart_review_reasons = subpart.get(
                "review_reasons"
            ) or []

            subpart_pages = subpart.get(
                "answer_pages",
                [],
            )

            flagged_subpart_pages = [
                page_number
                for page_number in subpart_pages
                if page_number in review_page_numbers
            ]

            if flagged_subpart_pages:

                subpart["review_required"] = True

                for page_number in flagged_subpart_pages:

                    reason = (
                        f"source_ocr_page_{page_number}_requires_review"
                    )

                    if reason not in subpart_review_reasons:
                        subpart_review_reasons.append(reason)

                    question_review_pages.add(page_number)

            subpart["review_reasons"] = subpart_review_reasons

            if subpart.get("review_required", False):
                question["review_required"] = True

        if question_review_pages:

            question["review_required"] = True

            for page_number in sorted(question_review_pages):

                reason = (
                    f"source_ocr_page_{page_number}_requires_review"
                )

                if reason not in question_review_reasons:
                    question_review_reasons.append(reason)

        question["review_reasons"] = question_review_reasons

    existing_review_status = structured_data.get(
        "review_required",
        False,
    )

    any_question_requires_review = any(
        question.get("review_required", False)
        for question in questions
    )

    structured_data["review_required"] = (
        existing_review_status
        or any_question_requires_review
    )

    return structured_data


# =====================================================
# 2. OCR EXTRACTION ENDPOINT
# =====================================================

@router.get("/{document_id}/extract")
async def extract_document_text(
    document_id: str,
    language: Literal["eng", "hin", "eng+hin"] = Query(
        default="eng",
        description="OCR language: English, Hindi, or both.",
    ),
):

    try:

        return extract_pdf_text(
            document_id=document_id,
            language=language,
        )

    except HTTPException:
        raise

    except Exception:

        logger.exception(
            "OCR extraction failed for document_id=%s",
            document_id,
        )

        raise HTTPException(
            status_code=502,
            detail=(
                "OCR extraction service failed. "
                "Please try again later."
            ),
        )


# =====================================================
# 3. PAGE-WISE ANSWER STRUCTURING ENDPOINT
# =====================================================

@router.get("/{document_id}/structure")
async def structure_document_answers(
    document_id: str,
    language: Literal["eng", "hin", "eng+hin"] = Query(
        default="eng",
        description="OCR language: English, Hindi, or both.",
    ),
):

    """
    Extract page-wise OCR text and structure student answers.

    Preserves page markers for continuation detection.

    Propagates OCR review flags to structured answers.

    Returns controlled HTTP errors for OCR and Gemini failures.
    """

    # -------------------------------------------------
    # STEP 1: OCR EXTRACTION
    # -------------------------------------------------

    try:

        ocr_result = extract_pdf_text(
            document_id=document_id,
            language=language,
        )

    except HTTPException:
        raise

    except Exception:

        logger.exception(
            "OCR extraction failed during structuring. "
            "document_id=%s",
            document_id,
        )

        raise HTTPException(
            status_code=502,
            detail=(
                "OCR extraction service failed. "
                "Please try again later."
            ),
        )

    # -------------------------------------------------
    # STEP 2: GET PAGE-WISE OCR RESULTS
    # -------------------------------------------------

    pages = ocr_result.get("pages", [])

    if not pages:

        raise HTTPException(
            status_code=422,
            detail="No pages were available for answer structuring.",
        )

    # -------------------------------------------------
    # STEP 3: CHECK EXTRACTED TEXT
    # -------------------------------------------------

    has_text = any(
        (
            page.get("clean_text")
            or page.get("text")
            or ""
        ).strip()
        for page in pages
    )

    if not has_text:

        raise HTTPException(
            status_code=422,
            detail=(
                "No readable text was extracted from the PDF. "
                "Check OCR results before structuring answers."
            ),
        )

    # -------------------------------------------------
    # STEP 4: GEMINI ANSWER STRUCTURING
    # -------------------------------------------------

    try:

        structuring_result = structure_answers_with_gemini(
            pages
        )

    except HTTPException:
        raise

    except Exception:

        logger.exception(
            "Gemini answer structuring failed. "
            "document_id=%s",
            document_id,
        )

        raise HTTPException(
            status_code=502,
            detail=(
                "Answer structuring service failed. "
                "Please try again later."
            ),
        )

    # -------------------------------------------------
    # STEP 5: CONVERT RESULT TO DICTIONARY
    # -------------------------------------------------

    if hasattr(structuring_result, "model_dump"):

        structured_data = structuring_result.model_dump()

    else:

        structured_data = structuring_result

    # -------------------------------------------------
    # STEP 6: PROPAGATE OCR REVIEW FLAGS
    # -------------------------------------------------

    structured_data = apply_ocr_review_flags(
        structured_data=structured_data,
        pages=pages,
    )

    # -------------------------------------------------
    # STEP 7: FINAL RESPONSE
    # -------------------------------------------------

    return {
        "document_id": ocr_result.get("document_id"),
        "status": "success",

        "ocr_metadata": {
            "total_pages": ocr_result.get("total_pages"),
            "language": ocr_result.get("language"),
            "ocr_provider": ocr_result.get("ocr_provider"),
        },

        "structuring": structured_data,
    }
