import os
import re
import time
import html

from copy import deepcopy

from dotenv import load_dotenv

from google import genai
from google.genai import types

from app.schemas.answer_schema import AnswerStructuringResult


# =====================================================
# LOAD ENVIRONMENT VARIABLES
# =====================================================

load_dotenv()


# =====================================================
# 1. DETERMINISTIC PYTHON VALIDATION
# =====================================================

def validate_structured_answers(result):

    """
    Validate Gemini output using deterministic Python rules.

    Checks:
    - Question count
    - Duplicate question numbers
    - Duplicate subparts
    - Empty subpart answers
    - Answer status consistency
    - Overall status consistency
    """

    review_required = result.review_required

    # 1. Validate question count

    actual_count = len(result.questions)

    if result.total_questions != actual_count:

        print("Validation warning: Question count mismatch.")

        result.total_questions = actual_count
        review_required = True

    # 2. Detect duplicate question numbers

    question_numbers = [
        question.question_number
        for question in result.questions
    ]

    duplicates = sorted({
        number
        for number in question_numbers
        if question_numbers.count(number) > 1
    })

    result.duplicate_question_numbers = duplicates

    # 3. Validate individual questions

    for question in result.questions:

        # Duplicate question detection

        if question.question_number in duplicates:

            question.review_required = True
            review_required = True

            if "duplicate_question_number" not in question.review_reasons:

                question.review_reasons.append(
                    "duplicate_question_number"
                )

        # 4. Detect duplicate subparts

        subpart_labels = [
            subpart.subpart
            for subpart in question.subparts
        ]

        duplicate_subparts = {
            label
            for label in subpart_labels
            if subpart_labels.count(label) > 1
        }

        for subpart in question.subparts:

            # Duplicate subpart

            if subpart.subpart in duplicate_subparts:

                subpart.review_required = True
                question.review_required = True
                review_required = True

                if "duplicate_subpart" not in subpart.review_reasons:

                    subpart.review_reasons.append(
                        "duplicate_subpart"
                    )

            # 5. Empty subpart answer

            if not subpart.answer_text.strip():

                subpart.review_required = True
                question.review_required = True
                review_required = True

                if "empty_subpart_answer" not in subpart.review_reasons:

                    subpart.review_reasons.append(
                        "empty_subpart_answer"
                    )

        # 6. Check answer presence

        main_answer_exists = bool(
            question.answer_text.strip()
        )

        subpart_answer_exists = any(
            subpart.answer_text.strip()
            for subpart in question.subparts
        )

        has_answer = (
            main_answer_exists or subpart_answer_exists
        )

        expected_status = (
            "present" if has_answer else "empty"
        )

        if question.answer_status != expected_status:

            print(
                f"Validation warning: {question.question_number} "
                "has incorrect answer_status."
            )

            question.answer_status = expected_status
            question.review_required = True
            review_required = True

            if "answer_status_corrected" not in question.review_reasons:

                question.review_reasons.append(
                    "answer_status_corrected"
                )

    # 7. Validate overall status

    if result.questions:

        expected_overall_status = "success"

    elif result.status == "no_text":

        expected_overall_status = "no_text"

    else:

        expected_overall_status = "no_questions_detected"

    if result.status != expected_overall_status:

        result.status = expected_overall_status
        review_required = True

    result.review_required = review_required

    return result


# =====================================================
# 2. SOURCE-GROUNDING VALIDATION
# =====================================================

def validate_source_grounding(result, source_text):

    """
    Verify that every Gemini-identified question number
    has explicit evidence in the original OCR text.

    Unsupported question numbers are flagged for
    faculty review.
    """

    for question in result.questions:

        number = question.question_number[1:]

        # Recognize explicit question headings:
        # Q1, Q.1, Q 1
        # Question 1, Ques 1
        # Ans 1, Answer 1, Answer No. 1

        pattern = (
            r"^\s*"
            r"(?:\#{1,6}\s*)?"
            r"(?:QUESTION|QUES|Q|ANSWER|ANS)"
            r"(?:\s+NO\.?)?"
            r"\s*\.?\s*"
            + re.escape(number)
            + r"(?!\d)"
            + r"(?:\s|[.):\-]|$)"
        )

        evidence_found = re.search(
            pattern,
            source_text,
            flags=re.IGNORECASE | re.MULTILINE
        )

        if not evidence_found:

            print(
                f"Source-grounding warning: "
                f"{question.question_number} "
                "not found in OCR text."
            )

            question.review_required = True
            result.review_required = True

            reason = "question_number_not_found_in_ocr"

            if reason not in question.review_reasons:

                question.review_reasons.append(reason)

    return result


# =====================================================
# 3. PAGE METADATA VALIDATION
# =====================================================

def validate_page_metadata(
    result,
    valid_page_numbers=None
):

    """
    Validate page references returned by Gemini.

    Does not invent missing page numbers.
    Flags invalid or ambiguous page metadata.
    """

    if valid_page_numbers is None:

        return result

    valid_pages = set(valid_page_numbers)

    for question in result.questions:

        question_pages = set(question.answer_pages)

        invalid_pages = question_pages - valid_pages

        if invalid_pages:

            question.review_required = True
            result.review_required = True

            reason = "invalid_answer_page_reference"

            if reason not in question.review_reasons:

                question.review_reasons.append(reason)

            question.answer_pages = sorted(
                question_pages.intersection(valid_pages)
            )

        # Multiple pages indicate a cross-page answer.

        if len(question.answer_pages) > 1:

            question.continuation_detected = True

        # Continuation cannot be confirmed with one page.

        elif question.continuation_detected:

            question.review_required = True
            result.review_required = True

            reason = "unverified_page_continuation"

            if reason not in question.review_reasons:

                question.review_reasons.append(reason)

        # Validate subpart pages.

        for subpart in question.subparts:

            subpart_pages = set(subpart.answer_pages)

            invalid_subpart_pages = (
                subpart_pages - valid_pages
            )

            if invalid_subpart_pages:

                subpart.review_required = True
                question.review_required = True
                result.review_required = True

                reason = "invalid_answer_page_reference"

                if reason not in subpart.review_reasons:

                    subpart.review_reasons.append(reason)

                subpart.answer_pages = sorted(
                    subpart_pages.intersection(valid_pages)
                )

            if len(subpart.answer_pages) > 1:

                subpart.continuation_detected = True

            elif subpart.continuation_detected:

                subpart.review_required = True
                question.review_required = True
                result.review_required = True

                reason = "unverified_page_continuation"

                if reason not in subpart.review_reasons:

                    subpart.review_reasons.append(reason)

        # Propagate subpart review flags.

        if any(
            subpart.review_required
            for subpart in question.subparts
        ):

            question.review_required = True
            result.review_required = True

    # Propagate question review flags.

    if any(
        question.review_required
        for question in result.questions
    ):

        result.review_required = True

    return result


# =====================================================
# 4. GEMINI JSON SCHEMA PREPARATION
# =====================================================

def prepare_gemini_schema(schema):

    """
    Remove unsupported additionalProperties
    fields from Gemini JSON schema.
    """

    if isinstance(schema, dict):

        schema.pop("additionalProperties", None)

        for value in schema.values():

            prepare_gemini_schema(value)

    elif isinstance(schema, list):

        for item in schema:

            prepare_gemini_schema(item)

    return schema


# =====================================================
# 5. GEMINI CLIENT
# =====================================================

def get_gemini_client():

    api_key = os.getenv("GEMINI_API_KEY")

    if not api_key:

        raise ValueError(
            "GEMINI_API_KEY is missing."
        )

    return genai.Client(api_key=api_key)


# =====================================================
# 6. PAGE-WISE OCR INPUT PREPARATION
# =====================================================

def prepare_page_wise_ocr_input(pages):

    """
    Convert page-wise OCR output into marked text.

    Expected input:

    [
        {
            "page_number": 1,
            "text": "...",
            "clean_text": "..."
        }
    ]

    Returns:
    source_text, valid_page_numbers
    """

    page_sections = []
    valid_page_numbers = []

    for index, page in enumerate(pages, start=1):

        if not isinstance(page, dict):

            continue

        page_number = page.get(
            "page_number",
            index
        )

        try:

            page_number = int(page_number)

        except (TypeError, ValueError):

            print(
                f"Invalid page number at OCR index {index}."
            )

            continue

        if page_number < 1:

            continue

        page_text = (
            page.get("clean_text")
            or page.get("text")
            or ""
        )

        if not isinstance(page_text, str):

            continue

        page_text = page_text.strip()

        if not page_text:

            continue

        page_sections.append(
            f"<<< PAGE {page_number} >>>\n{page_text}"
        )

        valid_page_numbers.append(page_number)

    source_text = "\n\n".join(page_sections)

    return (
        source_text,
        sorted(set(valid_page_numbers))
    )


# =====================================================
# 7. MAIN ANSWER STRUCTURING FUNCTION
# =====================================================


def recover_answers_from_ocr(source_text, valid_page_numbers=None):
    """
    Recover clearly labelled answers when Gemini returns
    question objects but extracts no answer content.
    """

    text = source_text or ""

    # Preserve table cell contents while removing HTML markup.
    text = re.sub(r"(?i)<br\s*/?>", "\n", text)
    text = re.sub(r"(?i)</tr\s*>", "\n", text)
    text = re.sub(r"(?i)<tr[^>]*>", "\n", text)
    text = re.sub(r"(?i)</t[dh]\s*>", " | ", text)
    text = re.sub(r"<[^>]+>", "", text)
    text = html.unescape(text)

    question_pattern = re.compile(
        r"^(?:Q|QUESTION|QUES)\s*\.?\s*(\d{1,2})"
        r"\s*[.):\-]?\s*(.*)$",
        re.IGNORECASE
    )

    subpart_pattern = re.compile(
        r"^(?:\(([a-z]|[ivxlcdm]+)\)|([a-z])\))\s*(.*)$",
        re.IGNORECASE
    )

    page_pattern = re.compile(r"<<<\s*PAGE\s+(\d+)\s*>>>", re.I)

    questions = []
    current_question = None
    current_subpart = None
    current_page = 1

    def add_text(target, value):
        value = value.strip()
        if value:
            target.append(value)

    for raw_line in text.splitlines():
        line = raw_line.strip()

        page_match = page_pattern.search(line)
        if page_match:
            current_page = int(page_match.group(1))
            continue

        line = re.sub(r"^\s*#{1,6}\s*", "", line).strip()

        if not line or line in {"---", "***"}:
            continue

        # Remove answer labels without discarding their content.
        line = re.sub(
            r"^\s*\*{0,2}(?:Ans|Answer)\s*:\s*\*{0,2}\s*",
            "",
            line,
            flags=re.IGNORECASE
        )

        if not line:
            continue

        question_match = question_pattern.match(line)

        if question_match:
            number = int(question_match.group(1))
            remaining = question_match.group(2).strip()

            current_question = {
                "question_number": f"Q{number}",
                "answer_text_parts": [],
                "subparts": [],
                "pages": set(),
            }
            questions.append(current_question)
            current_subpart = None

            # A subpart heading on the same line as Q number.
            # Its trailing text is the printed question, not the answer.
            subpart_match = subpart_pattern.match(remaining)

            if subpart_match:
                label = (subpart_match.group(1) or subpart_match.group(2)).lower()
                current_subpart = {
                    "subpart": label,
                    "answer_text_parts": [],
                    "pages": set(),
                }
                current_question["subparts"].append(current_subpart)

            elif remaining:
                add_text(current_question["answer_text_parts"], remaining)
                current_question["pages"].add(current_page)

            continue

        if current_question is None:
            continue

        subpart_match = subpart_pattern.match(line)

        if subpart_match:
            label = (subpart_match.group(1) or subpart_match.group(2)).lower()

            current_subpart = {
                "subpart": label,
                "answer_text_parts": [],
                "pages": set(),
            }
            current_question["subparts"].append(current_subpart)
            continue

        if current_subpart is not None:
            add_text(current_subpart["answer_text_parts"], line)
            current_subpart["pages"].add(current_page)
        else:
            add_text(current_question["answer_text_parts"], line)
            current_question["pages"].add(current_page)

    structured_questions = []

    for question in questions:
        main_answer = "\n".join(question["answer_text_parts"]).strip()
        structured_subparts = []

        for part in question["subparts"]:
            answer = "\n".join(part["answer_text_parts"]).strip()

            if answer:
                structured_subparts.append({
                    "subpart": part["subpart"],
                    "answer_text": answer,
                    "answer_pages": sorted(part["pages"]),
                    "continuation_detected": len(part["pages"]) > 1,
                    "review_required": False,
                    "review_reasons": [],
                })

        has_answer = bool(main_answer) or any(
            part["answer_text"].strip()
            for part in structured_subparts
        )

        if not has_answer:
            continue

        pages = set(question["pages"])
        for part in structured_subparts:
            pages.update(part["answer_pages"])

        structured_questions.append({
            "question_number": question["question_number"],
            "answer_text": main_answer,
            "subparts": structured_subparts,
            "answer_pages": sorted(pages),
            "continuation_detected": len(pages) > 1,
            "answer_status": "present",
            "review_required": True,
            "review_reasons": ["deterministic_ocr_fallback_used"],
        })

    if not structured_questions:
        return None

    return AnswerStructuringResult.model_validate({
        "status": "success",
        "total_questions": len(structured_questions),
        "questions": structured_questions,
        "duplicate_question_numbers": [],
        "missing_question_numbers": [],
        "review_required": True,
    })


def _contains_extracted_answers(result):
    return any(
        bool(question.answer_text.strip())
        or any(part.answer_text.strip() for part in question.subparts)
        for question in result.questions
    )


def structure_answers_with_gemini(
    text: str | list[dict]
) -> AnswerStructuringResult:

    """
    Convert OCR-extracted student answer-sheet text
    into structured question-answer data.

    Supports:

    1. Plain OCR text.
    2. Page-wise OCR output.

    Pipeline:

    OCR Text
        |
    Page-wise Input Preparation
        |
    Gemini Structuring
        |
    Pydantic Validation
        |
    Deterministic Python Validation
        |
    Page Metadata Validation
        |
    Source-Grounding Validation
        |
    Structured Result
    """

    valid_page_numbers = None

    # =================================================
    # 1. PREPARE OCR INPUT
    # =================================================

    if isinstance(text, list):

        source_text, valid_page_numbers = (
            prepare_page_wise_ocr_input(text)
        )

    elif isinstance(text, str):

        source_text = text

    else:

        source_text = ""

    # =================================================
    # 2. HANDLE EMPTY INPUT
    # =================================================

    if not source_text or not source_text.strip():

        return AnswerStructuringResult(
            status="no_text",
            total_questions=0,
            questions=[],
            duplicate_question_numbers=[],
            missing_question_numbers=[],
            review_required=True
        )

    # =================================================
    # 3. INITIALIZE GEMINI CLIENT
    # =================================================

    client = get_gemini_client()

    model_name = os.getenv(
        "GEMINI_MODEL",
        "gemini-3.5-flash-lite"
    )

    # =================================================
    # 4. PREPARE GEMINI-COMPATIBLE SCHEMA
    # =================================================

    gemini_schema = deepcopy(
        AnswerStructuringResult.model_json_schema()
    )

    gemini_schema = prepare_gemini_schema(
        gemini_schema
    )

    # =================================================
    # 5. GEMINI PROMPT
    # =================================================

    prompt = f"""
You are an expert examination answer-sheet structuring system.

Your task is to structure OCR-extracted STUDENT ANSWER SHEET text.

IMPORTANT RULES:

1. Student answer sheets usually contain question numbers,
   not original question text.

2. Recognize headings such as:
   Q1, Q.1, Question 1, Ans 1, Answer 1,
   Answer No. 1 and clear variations.

3. Identify subparts:
   (a), (b), (i), (ii), a), b).

4. Preserve original student wording.
   Do not rewrite, summarize or improve answers.

5. Never invent missing answers or question numbers.

6. Do not interpret numbered lists inside answers
   as new questions without clear evidence.

7. Do not confuse examples, formulas, dates or ordinary
   answer content with question headings.

8. Flag ambiguous identification for manual review.

9. If no subparts exist, keep content in answer_text.

10. Empty answers must have answer_status = "empty".

11. Do not evaluate answers or award marks.

12. Never invent question text or maximum marks.

13. Never infer a question number from question text,
    answer content, sequence, or context.

14. If a question heading has no readable number,
    do not assign an invented number. Flag uncertainty
    using review_required.

PAGE-WISE ANSWER CONTINUATION RULES:

15. OCR input may contain page markers:

    <<< PAGE 1 >>>
    Page content

    <<< PAGE 2 >>>
    Page content

16. Track the actual page numbers containing each answer.
    Populate answer_pages using 1-based page numbers.

17. If an answer clearly starts on one page and continues
    onto the next page without a new question heading,
    append the continuation text to the same answer.

18. Set continuation_detected = true only when the same
    answer clearly spans multiple pages.

19. Apply page tracking and continuation detection
    separately to individual subparts.

20. Do not merge answers merely because their topics
    or wording are similar.

21. If a new question heading appears, start a new question.
    Never append its content to the previous question.

22. If continuation is ambiguous, do not guess.
    Set review_required = true and include
    "ambiguous_page_continuation" in review_reasons.

23. answer_pages must contain unique, valid,
    1-based page numbers.

24. Never invent page numbers.

25. If a question appears on only one page,
    continuation_detected must be false.

26. Include all relevant answer pages, not only
    the page where the question heading appears.

STATUS RULES:

- success: at least one question identified.
- no_questions_detected: text exists but no heading identified.

- total_questions must equal the number of question objects.
- review_required must be true if structure is uncertain.

Return data matching the provided response schema.

OCR TEXT:

{source_text}
"""

    # =================================================
    # 6. GEMINI API REQUEST WITH RETRY
    # =================================================

    response = None

    for attempt in range(1, 4):

        try:

            print(
                f"Sending Gemini request: attempt {attempt}/3"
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

            print("Gemini response received.")

            parsed = response.parsed
            raw_text = response.text or ""

            print("DIAGNOSTIC parsed type:", type(parsed).__name__)
            print("DIAGNOSTIC raw response length:", len(raw_text))

            if parsed is not None:
                try:
                    data = parsed.model_dump() if hasattr(parsed, "model_dump") else dict(parsed)
                    questions = data.get("questions", [])
                    print("DIAGNOSTIC parsed questions:", len(questions))
                    for q in questions:
                        print(
                            "DIAGNOSTIC",
                            q.get("question_number"),
                            "main_length:", len(q.get("answer_text") or ""),
                            "subparts:", len(q.get("subparts") or [])
                        )
                except Exception as diagnostic_error:
                    print("DIAGNOSTIC parsed inspection error:", type(diagnostic_error).__name__)

            elif raw_text:
                print("DIAGNOSTIC raw response preview:", raw_text[:1200])


            break

        except Exception as error:

            print(
                f"Gemini attempt {attempt} failed: "
                f"{type(error).__name__}: {error}"
            )

            if attempt == 3:

                raise

            wait_seconds = attempt * 3

            print(
                f"Retrying after {wait_seconds} seconds..."
            )

            time.sleep(wait_seconds)

    if response is None:

        raise RuntimeError(
            "Gemini failed to generate a response."
        )

    # =================================================
    # 7. PYDANTIC VALIDATION
    # =================================================

    if response.parsed is not None:

        result = AnswerStructuringResult.model_validate(
            response.parsed
        )

    elif response.text:

        result = AnswerStructuringResult.model_validate_json(
            response.text
        )

    else:

        raise ValueError(
            "Gemini returned an empty response."
        )

    # Recover answers only if Gemini returned no answer content.
    if not _contains_extracted_answers(result):
        print("Gemini returned no answer content. Trying OCR fallback...")
        recovered = recover_answers_from_ocr(
            source_text,
            valid_page_numbers
        )
        if recovered is not None:
            result = recovered
            print(
                "OCR fallback recovered",
                len(result.questions),
                "questions."
            )
        else:
            print("OCR fallback could not recover any answers.")

    # =================================================
    # 8. DETERMINISTIC PYTHON VALIDATION
    # =================================================

    print("Running deterministic Python validation...")

    result = validate_structured_answers(result)

    print("Python validation completed.")

    # =================================================
    # 9. PAGE METADATA VALIDATION
    # =================================================

    if valid_page_numbers is not None:

        print("Running page metadata validation...")

        result = validate_page_metadata(
            result,
            valid_page_numbers
        )

        print("Page metadata validation completed.")

    # =================================================
    # 10. SOURCE-GROUNDING VALIDATION
    # =================================================

    print("Running source-grounding validation...")

    result = validate_source_grounding(
        result,
        source_text
    )

    print("Source-grounding validation completed.")

    return result