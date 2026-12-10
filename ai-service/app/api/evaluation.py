import logging

from fastapi import APIRouter, HTTPException

from app.schemas.evaluation_request_schema import EvaluationRequest
from app.schemas.answer_schema import AnswerStructuringResult

from app.services.pdf_processor import extract_pdf_text
from app.services.question_structurer import structure_question_paper
from app.services.gemini_answer_structurer import structure_answers_with_gemini
from app.services.question_matcher import match_questions
from app.services.gemini_evaluator import evaluate_answer_sheet

from app.api.processing import apply_ocr_review_flags


logger = logging.getLogger(__name__)

router = APIRouter(
    prefix="/api/v1/evaluation",
    tags=["Answer Sheet Evaluation"],
)


def get_page_text(pages: list[dict]) -> str:
    page_texts = []

    for page in pages:
        text = (
            page.get("clean_text")
            or page.get("text")
            or ""
        ).strip()

        if text:
            page_number = page.get("page_number", "?")
            page_texts.append(
                f"\n--- PAGE {page_number} ---\n{text}"
            )

    return "\n".join(page_texts)


@router.post("/evaluate")
async def evaluate_documents(request: EvaluationRequest):

    question_id = request.question_paper_document_id
    answer_id = request.answer_sheet_document_id
    language = request.language

    if question_id == answer_id:
        raise HTTPException(
            status_code=422,
            detail="Question paper and answer sheet must be different documents.",
        )

    # STEP 1: EXTRACT QUESTION PAPER OCR

    try:
        question_ocr = extract_pdf_text(
            document_id=question_id,
            language=language,
        )

    except HTTPException:
        raise

    except Exception:
        logger.exception(
            "Question paper OCR failed. document_id=%s",
            question_id,
        )
        raise HTTPException(
            status_code=502,
            detail="Question paper OCR extraction failed.",
        )

    question_pages = question_ocr.get("pages", [])
    question_text = get_page_text(question_pages)

    if not question_text.strip():
        raise HTTPException(
            status_code=422,
            detail="No readable text found in the question paper.",
        )

    # STEP 2: EXTRACT ANSWER SHEET OCR

    try:
        answer_ocr = extract_pdf_text(
            document_id=answer_id,
            language=language,
        )

    except HTTPException:
        raise

    except Exception:
        logger.exception(
            "Answer sheet OCR failed. document_id=%s",
            answer_id,
        )
        raise HTTPException(
            status_code=502,
            detail="Answer sheet OCR extraction failed.",
        )

    answer_pages = answer_ocr.get("pages", [])

    if not answer_pages or not get_page_text(answer_pages).strip():
        raise HTTPException(
            status_code=422,
            detail="No readable text found in the answer sheet.",
        )

    # STEP 3: STRUCTURE QUESTION PAPER

    try:
        question_result = structure_question_paper(
            question_text
        )

    except Exception:
        logger.exception(
            "Question paper structuring failed. document_id=%s",
            question_id,
        )
        raise HTTPException(
            status_code=502,
            detail="Question paper structuring failed.",
        )

    if not question_result.questions:
        raise HTTPException(
            status_code=422,
            detail="No questions could be identified in the question paper.",
        )

    # Duplicate normalized question numbers make matching ambiguous.
    if question_result.duplicate_question_numbers:
        raise HTTPException(
            status_code=422,
            detail={
                "message": "Evaluation cannot proceed because duplicate question numbers were detected in the question paper.",
                "duplicate_question_numbers": question_result.duplicate_question_numbers,
                "faculty_approval_required": True,
            },
        )

    # Do not invent missing maximum marks.

    missing_marks = [
        question.question_number
        for question in question_result.questions
        if question.max_marks is None
        or question.max_marks <= 0
    ]

    if missing_marks:
        raise HTTPException(
            status_code=422,
            detail={
                "message": "Evaluation cannot proceed because some question maximum marks are missing or invalid.",
                "questions_requiring_review": missing_marks,
                "faculty_approval_required": True,
            },
        )

    # STEP 4: STRUCTURE ANSWER SHEET

    try:
        answer_result = structure_answers_with_gemini(
            answer_pages
        )

        answer_data = answer_result.model_dump()

        answer_data = apply_ocr_review_flags(
            structured_data=answer_data,
            pages=answer_pages,
        )

        answer_result = AnswerStructuringResult.model_validate(
            answer_data
        )

    except Exception:
        logger.exception(
            "Answer sheet structuring failed. document_id=%s",
            answer_id,
        )
        raise HTTPException(
            status_code=502,
            detail="Answer sheet structuring failed.",
        )

    # STEP 5: MATCH QUESTIONS AND ANSWERS

    try:
        matching_result = match_questions(
            question_paper=question_result,
            answer_sheet=answer_result,
        )

    except Exception:
        logger.exception("Question matching failed.")
        raise HTTPException(
            status_code=500,
            detail="Question and answer matching failed.",
        )

    if matching_result.status == "no_questions":
        raise HTTPException(
            status_code=422,
            detail="No valid questions are available for evaluation.",
        )

    # Preserve question-paper review flags.

    if question_result.review_required:
        matching_result.review_required = True

        matching_result.review_reasons = list(
            dict.fromkeys(
                matching_result.review_reasons
                + ["question_paper_requires_review"]
                + question_result.review_reasons
            )
        )

        for question in matching_result.matched_questions:
            question.review_required = True
            question.review_reasons = list(
                dict.fromkeys(
                    question.review_reasons
                    + ["question_paper_requires_review"]
                )
            )

    # STEP 6: GEMINI EVALUATION

    try:
        evaluation_result = evaluate_answer_sheet(
            matching_result
        )

    except ValueError as exc:
        logger.warning(
            "Evaluation validation failed: %s",
            exc,
        )
        raise HTTPException(
            status_code=422,
            detail=str(exc),
        )

    except Exception:
        logger.exception("Gemini answer evaluation failed.")
        raise HTTPException(
            status_code=502,
            detail="AI evaluation service failed. Please try again later.",
        )

    # STEP 7: FINAL RESPONSE

    return {
        "status": "success",

        "documents": {
            "question_paper_document_id": question_id,
            "answer_sheet_document_id": answer_id,
        },

        "ocr_metadata": {
            "question_paper": {
                "total_pages": question_ocr.get("total_pages"),
                "language": question_ocr.get("language"),
                "ocr_provider": question_ocr.get("ocr_provider"),
            },
            "answer_sheet": {
                "total_pages": answer_ocr.get("total_pages"),
                "language": answer_ocr.get("language"),
                "ocr_provider": answer_ocr.get("ocr_provider"),
            },
        },

        "question_paper": question_result.model_dump(),

        "answer_sheet": answer_result.model_dump(),

        "matching": matching_result.model_dump(),

        "evaluation": evaluation_result.model_dump(),

        "faculty_approval_required": True,
    }
