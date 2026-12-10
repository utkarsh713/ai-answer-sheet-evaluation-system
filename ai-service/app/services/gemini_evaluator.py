
import os
import time
from copy import deepcopy
from typing import Literal

from dotenv import load_dotenv
from google import genai
from google.genai import types

from pydantic import BaseModel, Field, ConfigDict

from app.schemas.evaluation_schema import (
    AnswerEvaluation,
    QuestionEvaluation,
    AnswerSheetEvaluationResult
)

from app.schemas.matching_schema import (
    QuestionMatchingResult,
    MatchedQuestion
)


load_dotenv()


# =====================================================
# 1. GEMINI RESPONSE SCHEMA
# =====================================================

class GeminiAnswerScore(BaseModel):

    model_config = ConfigDict(extra="forbid")

    awarded_marks: float = Field(ge=0)

    status: Literal[
        "evaluated",
        "needs_review"
    ]

    feedback: str

    strengths: list[str] = Field(
        default_factory=list
    )

    improvements: list[str] = Field(
        default_factory=list
    )

    confidence: Literal[
        "high",
        "medium",
        "low"
    ]

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )


# =====================================================
# 2. GEMINI CLIENT
# =====================================================

def get_gemini_client():

    api_key = os.getenv("GEMINI_API_KEY")

    if not api_key:

        raise ValueError(
            "GEMINI_API_KEY is missing."
        )

    return genai.Client(api_key=api_key)


# =====================================================
# 3. GEMINI SCHEMA PREPARATION
# =====================================================

def prepare_gemini_schema(schema):

    if isinstance(schema, dict):

        schema.pop("additionalProperties", None)

        for value in schema.values():

            prepare_gemini_schema(value)

    elif isinstance(schema, list):

        for item in schema:

            prepare_gemini_schema(item)

    return schema


# =====================================================
# 4. EVALUATION PROMPT
# =====================================================

def build_evaluation_prompt(
    question_number: str,
    question_text: str,
    student_answer: str,
    max_marks: float,
    subpart: str | None = None
):

    return f"""
You are an experienced university examination evaluator.

Your task is to evaluate a student's answer fairly and
award marks based on the actual academic quality of the answer.

You MUST evaluate the answer using your subject knowledge.

IMPORTANT:
No answer key is provided. You must independently assess
the correctness and quality of the student's response.

QUESTION DETAILS:

Question Number: {question_number}
Subpart: {subpart or 'Main question'}

Question:
{question_text}

Maximum Marks: {max_marks}

STUDENT ANSWER:

{student_answer}


EVALUATION CRITERIA:

1. Conceptual correctness:
   Are the concepts and facts scientifically or academically correct?

2. Relevance:
   Does the answer directly address what the question asks?

3. Completeness:
   Are the important aspects of the question covered?

4. Explanation:
   Are concepts explained clearly and logically?

5. Examples:
   Are examples relevant and technically correct where necessary?

6. Technical accuracy:
   Are terminology, formulas, calculations and reasoning correct?

7. Valid alternatives:
   Accept different valid approaches, explanations and terminology.
   Do not penalize a correct answer merely because its wording
   differs from an expected textbook answer.


MARKING RULES:

- Award marks proportionally to answer quality.
- Never award more than the maximum marks.
- Do not award full marks for an incomplete or partially correct answer.
- Do not use keyword matching as the primary evaluation method.
- Evaluate meaning and conceptual understanding.
- Do not penalize minor language or grammar mistakes unless
  they affect technical meaning.
- Do not invent mistakes that are not present.
- Do not assume information that the student has not written.
- Give specific and useful feedback.
- Award zero if the answer is genuinely incorrect or irrelevant.
- Use decimal marks when appropriate.
- Be consistent and fair.


CONFIDENCE RULES:

HIGH:
The answer and its correctness are clear.

MEDIUM:
The answer is mostly understandable, but some uncertainty exists.

LOW:
The answer is ambiguous, incomplete or difficult to assess reliably.


REVIEW RULES:

Set status to needs_review when the answer cannot be assessed
reliably or requires human academic judgment.

If status is needs_review:
- Set review_required to true.
- Explain the reason in review_reasons.

If the answer can be evaluated:
- Set status to evaluated.
- Provide awarded_marks and feedback.


OUTPUT RULES:

Return only valid JSON matching the provided schema.

Question number: {question_number}
Maximum marks: {max_marks}
"""


# =====================================================
# 5. SINGLE ANSWER EVALUATION
# =====================================================

def evaluate_single_answer(
    question_number: str,
    subpart: str | None,
    question_text: str,
    student_answer: str,
    max_marks: float,
    client=None
) -> AnswerEvaluation:

    if not question_text.strip():

        raise ValueError(
            f"{question_number}: Question text is missing."
        )

    if not student_answer.strip():

        raise ValueError(
            f"{question_number}: Student answer is empty."
        )

    if max_marks <= 0:

        raise ValueError(
            f"{question_number}: Maximum marks must be greater than zero."
        )

    if client is None:

        client = get_gemini_client()

    model_name = os.getenv(
        "GEMINI_MODEL",
        "gemini-3.5-flash-lite"
    )

    gemini_schema = deepcopy(
        GeminiAnswerScore.model_json_schema()
    )

    gemini_schema = prepare_gemini_schema(
        gemini_schema
    )

    prompt = build_evaluation_prompt(
        question_number=question_number,
        question_text=question_text,
        student_answer=student_answer,
        max_marks=max_marks,
        subpart=subpart
    )

    response = None

    # =================================================
    # GEMINI REQUEST WITH RETRY
    # =================================================

    for attempt in range(1, 4):

        try:

            print(
                f"Evaluating {question_number}"
                f"{'(' + subpart + ')' if subpart else ''}: "
                f"attempt {attempt}/3"
            )

            response = client.models.generate_content(

                model=model_name,

                contents=prompt,

                config=types.GenerateContentConfig(

                    temperature=0.1,

                    response_mime_type="application/json",

                    response_json_schema=gemini_schema,

                    http_options=types.HttpOptions(
                        timeout=30000
                    )
                )
            )

            break

        except Exception as error:

            print(
                f"Gemini evaluation attempt {attempt} failed: "
                f"{type(error).__name__}: {error}"
            )

            if attempt == 3:

                raise

            time.sleep(attempt * 3)

    if response is None:

        raise RuntimeError(
            "Gemini failed to evaluate the answer."
        )

    # =================================================
    # RESPONSE VALIDATION
    # =================================================

    if response.parsed is not None:

        result = GeminiAnswerScore.model_validate(
            response.parsed
        )

    elif response.text:

        result = GeminiAnswerScore.model_validate_json(
            response.text
        )

    else:

        raise ValueError(
            "Gemini returned an empty evaluation response."
        )

    # =================================================
    # MARKS VALIDATION
    # =================================================

    if result.awarded_marks > max_marks:

        raise ValueError(
            f"Gemini awarded {result.awarded_marks} marks "
            f"but maximum marks are {max_marks}."
        )

    # =================================================
    # LOW CONFIDENCE AND REVIEW HANDLING
    # =================================================

    effective_review_required = (
        result.review_required
        or result.status == "needs_review"
        or result.confidence == "low"
    )

    effective_status = (
        "needs_review"
        if effective_review_required
        else "evaluated"
    )

    review_reasons = list(
        result.review_reasons
    )

    if (
        result.confidence == "low"
        and "low_confidence" not in review_reasons
    ):

        review_reasons.append(
            "low_confidence"
        )

    if effective_review_required and not review_reasons:

        review_reasons.append(
            "model_requested_review"
        )

    # =================================================
    # FINAL ANSWER EVALUATION
    # =================================================

    return AnswerEvaluation(

        question_number=question_number,

        subpart=subpart,

        question_text=question_text,

        student_answer=student_answer,

        max_marks=max_marks,

        awarded_marks=(
            result.awarded_marks
            if effective_status == "evaluated"
            else None
        ),

        status=effective_status,

        feedback=result.feedback,

        strengths=result.strengths,

        improvements=result.improvements,

        confidence=result.confidence,

        review_required=effective_review_required,

        review_reasons=review_reasons
    )


# =====================================================
# 6. CREATE UNEVALUATED ANSWER
# =====================================================

def create_unevaluated_answer(
    question_number: str,
    subpart: str | None,
    question_text: str,
    student_answer: str,
    max_marks: float,
    review_required: bool = False,
    review_reasons: list[str] | None = None
):

    return AnswerEvaluation(

        question_number=question_number,

        subpart=subpart,

        question_text=question_text,

        student_answer=student_answer,

        max_marks=max_marks,

        awarded_marks=None,

        status=(
            "needs_review"
            if review_required
            else "not_evaluated"
        ),

        confidence="not_assessed",

        review_required=review_required,

        review_reasons=review_reasons or []
    )


# =====================================================
# 7. EVALUATE ONE QUESTION
# =====================================================

# =====================================================
# 7. EVALUATE ONE QUESTION
# =====================================================

def evaluate_one_question(
    question: MatchedQuestion,
    client
) -> QuestionEvaluation:

    # =================================================
    # BASIC VALIDATION
    # =================================================

    if question.max_marks is None:

        raise ValueError(
            f"{question.question_number}: "
            "Question maximum marks are missing."
        )

    if question.max_marks <= 0:

        raise ValueError(
            f"{question.question_number}: "
            "Question maximum marks must be greater than zero."
        )

    question_review_reasons = list(
        question.review_reasons
    )

    if question.review_required and not question_review_reasons:

        question_review_reasons.append(
            "question_requires_manual_review"
        )

    # =================================================
    # EXTRA QUESTION
    # =================================================

    if question.status == "extra":

        return QuestionEvaluation(
            question_number=question.question_number,
            max_marks=question.max_marks,
            awarded_marks=None,
            status="needs_review",
            review_required=True,
            review_reasons=(
                question_review_reasons
                + ["extra_answer_not_in_question_paper"]
            )
        )

    # =================================================
    # EMPTY OR UNATTEMPTED QUESTION
    # =================================================

    if question.status in ["empty", "unattempted"]:

        reason = (
            "empty_answer"
            if question.status == "empty"
            else "question_not_attempted"
        )

        return QuestionEvaluation(
            question_number=question.question_number,
            max_marks=question.max_marks,
            awarded_marks=None,
            status="not_evaluated",
            review_required=True,
            review_reasons=(
                question_review_reasons + [reason]
            )
        )

    # =================================================
    # SUBPART EVALUATION
    # =================================================

    if question.subparts:

        evaluations = []

        additional_review_reasons = []

        valid_subparts = []

        # ---------------------------------------------
        # IDENTIFY OFFICIAL AND VALID SUBPARTS
        # ---------------------------------------------

        official_subparts = [
            item
            for item in question.subparts
            if item.status != "extra"
        ]

        has_extra_subparts = any(
            item.status == "extra"
            for item in question.subparts
        )

        has_missing_marks = False

        for item in question.subparts:

            # Extra subparts are not part of the
            # official question paper.

            if item.status == "extra":

                additional_review_reasons.extend(
                    item.review_reasons
                )

                if not item.review_reasons:

                    additional_review_reasons.append(
                        "extra_subpart_not_in_question_paper"
                    )

                continue

            # Missing maximum marks.

            if item.max_marks is None:

                has_missing_marks = True

                additional_review_reasons.extend(
                    item.review_reasons
                )

                additional_review_reasons.append(
                    "missing_subpart_maximum_marks"
                )

                continue

            # Invalid maximum marks.

            if item.max_marks <= 0:

                additional_review_reasons.append(
                    "invalid_subpart_maximum_marks"
                )

                continue

            valid_subparts.append(item)

        # ---------------------------------------------
        # CHECK MAXIMUM MARKS RECONCILIATION
        # ---------------------------------------------

        # Reconciliation is reliable only when all
        # official subparts are present and have marks.
        # Extra or missing-mark subparts require review.

        if (
            not has_extra_subparts
            and not has_missing_marks
            and len(valid_subparts) == len(official_subparts)
        ):

            calculated_max = sum(
                item.max_marks
                for item in valid_subparts
            )

            if abs(
                calculated_max - question.max_marks
            ) > 0.001:

                return QuestionEvaluation(
                    question_number=question.question_number,
                    max_marks=question.max_marks,
                    awarded_marks=None,
                    status="needs_review",
                    review_required=True,
                    review_reasons=sorted(
                        set(
                            question_review_reasons
                            + additional_review_reasons
                            + ["subpart_marks_total_mismatch"]
                        )
                    )
                )

        # ---------------------------------------------
        # EVALUATE VALID SUBPARTS
        # ---------------------------------------------

        for item in valid_subparts:

            # Subpart already requires manual review.

            if item.review_required:

                reasons = list(
                    item.review_reasons
                )

                if not reasons:

                    reasons.append(
                        "subpart_requires_manual_review"
                    )

                evaluations.append(
                    create_unevaluated_answer(
                        question_number=question.question_number,
                        subpart=item.subpart,
                        question_text=item.question_text,
                        student_answer=item.answer_text,
                        max_marks=item.max_marks,
                        review_required=True,
                        review_reasons=reasons
                    )
                )

                continue

            # Empty or unattempted subpart.

            if item.status in ["empty", "unattempted"]:

                evaluations.append(
                    create_unevaluated_answer(
                        question_number=question.question_number,
                        subpart=item.subpart,
                        question_text=item.question_text,
                        student_answer=item.answer_text,
                        max_marks=item.max_marks,
                        review_required=True,
                        review_reasons=[
                            "subpart_not_attempted"
                        ]
                    )
                )

                continue

            # Normal Gemini evaluation.

            evaluation = evaluate_single_answer(
                question_number=question.question_number,
                subpart=item.subpart,
                question_text=item.question_text,
                student_answer=item.answer_text,
                max_marks=item.max_marks,
                client=client
            )

            evaluations.append(
                evaluation
            )

        # ---------------------------------------------
        # CALCULATE AWARDED MARKS
        # ---------------------------------------------

        evaluated_items = [
            item
            for item in evaluations
            if item.status == "evaluated"
        ]

        evaluated_count = len(
            evaluated_items
        )

        pending_count = (
            len(evaluations) - evaluated_count
        )

        awarded_marks = sum(
            item.awarded_marks
            for item in evaluated_items
        )

        # ---------------------------------------------
        # SAFETY CHECK: TOTAL AWARDED MARKS
        # ---------------------------------------------

        # Never allow the combined subpart score
        # to exceed the parent question maximum.

        if awarded_marks > question.max_marks:

            additional_review_reasons.append(
                "evaluated_subpart_marks_exceed_question_maximum"
            )

            safe_evaluations = []

            for item in evaluations:

                if item.status == "evaluated":

                    item_data = item.model_dump()

                    item_data["awarded_marks"] = None
                    item_data["status"] = "needs_review"
                    item_data["review_required"] = True

                    item_data["review_reasons"] = sorted(
                        set(
                            item_data["review_reasons"]
                            + [
                                "parent_question_marks_exceeded"
                            ]
                        )
                    )

                    safe_evaluations.append(
                        AnswerEvaluation.model_validate(
                            item_data
                        )
                    )

                else:

                    safe_evaluations.append(item)

            evaluations = safe_evaluations

            evaluated_count = 0

            pending_count = len(
                evaluations
            )

            awarded_marks = None

        # ---------------------------------------------
        # DETERMINE REVIEW STATUS
        # ---------------------------------------------

        has_parent_review = (
            question.review_required
            or bool(question_review_reasons)
            or bool(additional_review_reasons)
        )

        has_child_review = any(
            item.review_required
            for item in evaluations
        )

        # ---------------------------------------------
        # DETERMINE QUESTION STATUS
        # ---------------------------------------------

        if evaluated_count > 0 and pending_count > 0:

            question_status = "partially_evaluated"

        elif evaluated_count > 0 and has_parent_review:

            question_status = "needs_review"

        elif evaluated_count > 0:

            question_status = "evaluated"

        elif has_parent_review or has_child_review:

            question_status = "needs_review"

        else:

            question_status = "not_evaluated"

        # ---------------------------------------------
        # COMBINE REVIEW REASONS
        # ---------------------------------------------

        final_review_reasons = (
            question_review_reasons
            + additional_review_reasons
        )

        for item in evaluations:

            final_review_reasons.extend(
                item.review_reasons
            )

        final_review_reasons = sorted(
            set(final_review_reasons)
        )

        # ---------------------------------------------
        # FINAL QUESTION RESULT
        # ---------------------------------------------

        return QuestionEvaluation(
            question_number=question.question_number,
            max_marks=question.max_marks,

            awarded_marks=(
                awarded_marks
                if evaluated_count > 0
                else None
            ),

            status=question_status,

            subpart_evaluations=evaluations,

            review_required=(
                has_parent_review
                or has_child_review
            ),

            review_reasons=final_review_reasons
        )

    # =================================================
    # MAIN ANSWER EVALUATION
    # =================================================

    if not question.answer_text.strip():

        return QuestionEvaluation(
            question_number=question.question_number,
            max_marks=question.max_marks,
            awarded_marks=None,
            status="not_evaluated",
            review_required=True,
            review_reasons=(
                question_review_reasons
                + ["empty_answer"]
            )
        )

    evaluation = evaluate_single_answer(
        question_number=question.question_number,
        subpart=None,
        question_text=question.question_text,
        student_answer=question.answer_text,
        max_marks=question.max_marks,
        client=client
    )

    final_status = evaluation.status

    if question.review_required:

        final_status = "needs_review"

    return QuestionEvaluation(
        question_number=question.question_number,
        max_marks=question.max_marks,
        awarded_marks=evaluation.awarded_marks,
        status=final_status,

        review_required=(
            question.review_required
            or evaluation.review_required
        ),

        review_reasons=sorted(
            set(
                question_review_reasons
                + evaluation.review_reasons
            )
        )
    )

# =====================================================
# 8. COMPLETE ANSWER SHEET EVALUATION
# =====================================================

def evaluate_answer_sheet(
    matching_result: QuestionMatchingResult
) -> AnswerSheetEvaluationResult:

    if isinstance(matching_result, dict):

        matching_result = QuestionMatchingResult.model_validate(
            matching_result
        )

    if matching_result.status == "no_questions":

        raise ValueError(
            "Cannot evaluate: question paper contains no questions."
        )

    if not matching_result.matched_questions:

        raise ValueError(
            "Cannot evaluate: no matched questions are available."
        )

    client = get_gemini_client()

    question_evaluations = []

    # =================================================
    # EVALUATE MATCHED QUESTIONS
    # =================================================

    for question in matching_result.matched_questions:

        print(
            f"\nProcessing {question.question_number}..."
        )

        result = evaluate_one_question(

            question=question,

            client=client
        )

        question_evaluations.append(
            result
        )

    # =================================================
    # SUMMARY CALCULATION
    # =================================================

    total_questions = len(
        question_evaluations
    )

    total_max_marks = sum(
        item.max_marks
        for item in question_evaluations
    )

    available_marks = [

        item.awarded_marks
        for item in question_evaluations
        if item.awarded_marks is not None

    ]

    total_awarded_marks = (

        sum(available_marks)
        if available_marks
        else None

    )

    evaluated_questions = sum(

        1
        for item in question_evaluations
        if item.status == "evaluated"

    )

    pending_questions = (
        total_questions - evaluated_questions
    )

    # =================================================
    # OVERALL STATUS
    # =================================================

    has_review = any(

        item.status == "needs_review"
        or item.review_required

        for item in question_evaluations

    )

    if has_review or matching_result.extra_answers:

        overall_status = "needs_review"

    elif pending_questions > 0:

        overall_status = "partial"

    else:

        overall_status = "success"

    # =================================================
    # REVIEW REASONS
    # =================================================

    review_reasons = list(
        matching_result.review_reasons
    )

    for item in question_evaluations:

        review_reasons.extend(
            item.review_reasons
        )

    if matching_result.extra_answers:

        review_reasons.append(
            "extra_answers_detected"
        )

    review_reasons = sorted(
        set(review_reasons)
    )

    review_required = (

        has_review
        or matching_result.review_required
        or bool(matching_result.extra_answers)

    )

    # =================================================
    # FINAL RESULT
    # =================================================

    return AnswerSheetEvaluationResult(

        status=overall_status,

        total_questions=total_questions,

        total_max_marks=total_max_marks,

        total_awarded_marks=total_awarded_marks,

        evaluated_questions=evaluated_questions,

        pending_questions=pending_questions,

        question_evaluations=question_evaluations,

        overall_feedback=(
            "AI evaluation completed. "
            "Faculty approval is required before publishing results."
        ),

        review_required=review_required,

        review_reasons=review_reasons,

        faculty_approval_required=True
    )
