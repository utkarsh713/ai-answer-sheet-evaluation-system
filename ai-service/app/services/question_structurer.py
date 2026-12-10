import os
import time
from copy import deepcopy

from dotenv import load_dotenv
from google import genai
from google.genai import types

from app.schemas.question_schema import QuestionPaperResult


load_dotenv()


# =====================================================
# GEMINI SCHEMA PREPARATION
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
# PYTHON VALIDATION
# =====================================================

def validate_question_paper(result):

    review_reasons = list(result.review_reasons)

    def add_reason(target, reason):

        if reason not in target:
            target.append(reason)

    # -------------------------------------------------
    # QUESTION COUNT VALIDATION
    # -------------------------------------------------

    actual_count = len(result.questions)

    if result.total_questions != actual_count:

        result.total_questions = actual_count

        add_reason(
            review_reasons,
            "question_count_corrected"
        )

    # -------------------------------------------------
    # DUPLICATE QUESTION DETECTION
    # -------------------------------------------------

    numbers = [
        question.question_number
        for question in result.questions
    ]

    duplicates = sorted({
        number
        for number in numbers
        if numbers.count(number) > 1
    })

    result.duplicate_question_numbers = duplicates

    # -------------------------------------------------
    # QUESTION AND SUBPART VALIDATION
    # -------------------------------------------------

    for question in result.questions:

        # Duplicate question number

        if question.question_number in duplicates:

            question.review_required = True

            add_reason(
                question.review_reasons,
                "duplicate_question_number"
            )

        # Missing question text

        if not question.question_text.strip():

            question.review_required = True

            add_reason(
                question.review_reasons,
                "missing_question_text"
            )

        # -------------------------------------------------
        # SUBPART VALIDATION
        # -------------------------------------------------

        subpart_labels = [
            part.subpart
            for part in question.subparts
        ]

        duplicate_subparts = {
            label
            for label in subpart_labels
            if subpart_labels.count(label) > 1
        }

        for part in question.subparts:

            # Duplicate subpart

            if part.subpart in duplicate_subparts:

                part.review_required = True
                question.review_required = True

                add_reason(
                    part.review_reasons,
                    "duplicate_subpart"
                )

            # Missing subpart text

            if not part.question_text.strip():

                part.review_required = True
                question.review_required = True

                add_reason(
                    part.review_reasons,
                    "missing_subpart_text"
                )

            # Missing subpart marks

            if part.max_marks is None:

                part.review_required = True
                question.review_required = True

                add_reason(
                    part.review_reasons,
                    "subpart_marks_not_found"
                )

        # -------------------------------------------------
        # DERIVE PARENT MARKS FROM SUBPARTS
        # -------------------------------------------------

        if question.subparts:

            subpart_marks = [
                part.max_marks
                for part in question.subparts
            ]

            # Derive only if all subpart marks exist.

            if all(
                mark is not None
                for mark in subpart_marks
            ):

                calculated_marks = sum(subpart_marks)

                if question.max_marks is None:

                    # Automatically derive parent marks.
                    # This alone does not require review.

                    question.max_marks = calculated_marks

                elif calculated_marks != question.max_marks:

                    # Explicit parent marks and subpart
                    # marks do not match.

                    question.review_required = True

                    add_reason(
                        question.review_reasons,
                        "subpart_marks_total_mismatch"
                    )

        # -------------------------------------------------
        # MISSING PARENT MARKS
        # -------------------------------------------------

        if question.max_marks is None:

            question.review_required = True

            add_reason(
                question.review_reasons,
                "maximum_marks_not_found"
            )

    # -------------------------------------------------
    # TOTAL MARKS VALIDATION
    # -------------------------------------------------

    question_marks = [
        question.max_marks
        for question in result.questions
    ]

    if result.total_marks is not None:

        if all(
            mark is not None
            for mark in question_marks
        ):

            calculated_total = sum(question_marks)

            if calculated_total != result.total_marks:

                add_reason(
                    review_reasons,
                    "question_paper_total_marks_mismatch"
                )

    # -------------------------------------------------
    # DUPLICATE QUESTION SUMMARY
    # -------------------------------------------------

    if duplicates:

        add_reason(
            review_reasons,
            "duplicate_question_numbers_detected"
        )

    # -------------------------------------------------
    # STATUS VALIDATION
    # -------------------------------------------------

    if result.questions:

        result.status = "success"

    elif result.status != "no_text":

        result.status = "no_questions_detected"

    if not result.questions:

        add_reason(
            review_reasons,
            "no_questions_detected"
        )

    # -------------------------------------------------
    # AGGREGATE REVIEW REQUIREMENTS
    # -------------------------------------------------

    for question in result.questions:

        if question.review_required:

            result.review_required = True

        for reason in question.review_reasons:

            add_reason(
                review_reasons,
                reason
            )

        for part in question.subparts:

            if part.review_required:

                result.review_required = True

            for reason in part.review_reasons:

                add_reason(
                    review_reasons,
                    reason
                )

    # -------------------------------------------------
    # FINAL REVIEW STATUS
    # -------------------------------------------------

    result.review_reasons = review_reasons

    if result.review_reasons:

        result.review_required = True

    return result


# =====================================================
# GEMINI CLIENT
# =====================================================

def get_gemini_client():

    api_key = os.getenv("GEMINI_API_KEY")

    if not api_key:

        raise ValueError(
            "GEMINI_API_KEY is missing from environment."
        )

    return genai.Client(
        api_key=api_key
    )


# =====================================================
# QUESTION PAPER STRUCTURING
# =====================================================

def structure_question_paper(text: str) -> QuestionPaperResult:

    # -------------------------------------------------
    # EMPTY INPUT VALIDATION
    # -------------------------------------------------

    if not text or not text.strip():

        return QuestionPaperResult(
            status="no_text",
            total_questions=0,
            total_marks=None,
            questions=[],
            duplicate_question_numbers=[],
            review_required=True,
            review_reasons=[
                "no_text_detected"
            ]
        )

    # -------------------------------------------------
    # GEMINI CONFIGURATION
    # -------------------------------------------------

    client = get_gemini_client()

    model_name = os.getenv(
        "GEMINI_MODEL",
        "gemini-3.5-flash-lite"
    )

    schema = deepcopy(
        QuestionPaperResult.model_json_schema()
    )

    schema = prepare_gemini_schema(schema)

    # -------------------------------------------------
    # EXTRACTION PROMPT
    # -------------------------------------------------

    prompt = f"""
You are an expert university examination question paper parser.

Your task is to extract structured questions from OCR text.

STRICT RULES:

1. Preserve the original question wording.
2. Identify question numbers such as Q1, Q.1,
   Question 1, Ques 1 and clearly identifiable bare
   question numbers.
3. Identify subparts such as (a), (b), (i), (ii).
4. Extract maximum marks ONLY when explicitly mentioned.
5. Never invent maximum marks.
6. If marks are missing or unclear, use null.
7. Extract total_marks only if explicitly mentioned.
8. Do not confuse question numbering with numbered lists.
9. Preserve mathematical expressions as accurately as possible.
10. Do not invent missing question text.
11. Do not merge two separate questions.
12. If structure is ambiguous, flag review_required.
13. If no questions are found, return no_questions_detected.
14. total_questions must equal the number of question objects.
15. Keep parent question text separate from subpart text.
16. Do not calculate or invent parent marks from subparts.
17. Preserve optional question instructions such as
    "Attempt any five" or "Attempt either Q1 or Q2".

MARKS EXAMPLES:

Example 1:

Q1. Explain Artificial Intelligence. [10 Marks]

Question max_marks = 10

Example 2:

Q2. Explain the following:

(a) Supervised Learning [5 Marks]

(b) Unsupervised Learning [5 Marks]

Subpart a max_marks = 5
Subpart b max_marks = 5

If parent marks are not explicitly stated,
parent max_marks must be null.

Example 3:

Q3. Explain Machine Learning.

If no marks are mentioned:

max_marks = null

Return only data matching the supplied JSON schema.

OCR TEXT:

{text}
"""

    # -------------------------------------------------
    # GEMINI API REQUEST WITH RETRIES
    # -------------------------------------------------

    response = None

    for attempt in range(1, 4):

        try:

            print(
                f"Sending question paper to Gemini: "
                f"attempt {attempt}/3"
            )

            response = client.models.generate_content(

                model=model_name,

                contents=prompt,

                config=types.GenerateContentConfig(

                    temperature=0.1,

                    response_mime_type="application/json",

                    response_json_schema=schema,

                    http_options=types.HttpOptions(
                        timeout=30000
                    )
                )
            )

            print(
                "Gemini question parsing completed."
            )

            break

        except Exception as error:

            print(
                f"Gemini attempt {attempt} failed: "
                f"{type(error).__name__}: {error}"
            )

            if attempt == 3:
                raise

            time.sleep(attempt * 3)

    # -------------------------------------------------
    # RESPONSE VALIDATION
    # -------------------------------------------------

    if response is None:

        raise RuntimeError(
            "Gemini returned no response."
        )

    if response.parsed is not None:

        result = QuestionPaperResult.model_validate(
            response.parsed
        )

    elif response.text:

        result = QuestionPaperResult.model_validate_json(
            response.text
        )

    else:

        raise ValueError(
            "Gemini returned an empty response."
        )

    # -------------------------------------------------
    # PYTHON VALIDATION
    # -------------------------------------------------

    print(
        "Running question paper validation..."
    )

    result = validate_question_paper(
        result
    )

    print(
        "Question paper validation completed."
    )

    return result