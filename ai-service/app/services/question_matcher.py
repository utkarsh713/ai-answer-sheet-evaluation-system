
from app.schemas.question_schema import QuestionPaperResult
from app.schemas.answer_schema import AnswerStructuringResult

from app.schemas.matching_schema import (
    MatchedQuestion,
    MatchedSubpart,
    QuestionMatchingResult
)


# =====================================================
# TEXT HELPERS
# =====================================================

def has_answer(text: str) -> bool:
    return bool(text and text.strip())


# =====================================================
# QUESTION MATCHER
# =====================================================

def match_questions(
    question_paper: QuestionPaperResult,
    answer_sheet: AnswerStructuringResult
) -> QuestionMatchingResult:

    review_reasons = []

    # -------------------------------------------------
    # EMPTY QUESTION PAPER
    # -------------------------------------------------

    if not question_paper.questions:

        return QuestionMatchingResult(
            status="no_questions",
            total_questions=0,
            attempted_questions=0,
            unattempted_questions=0,
            empty_questions=0,
            review_required=True,
            review_reasons=[
                "no_questions_in_question_paper"
            ]
        )

    # -------------------------------------------------
    # PREPARE ANSWER LOOKUP
    # -------------------------------------------------

    answer_lookup = {}
    duplicate_answers = set()
    duplicate_answer_records = []

    for answer in answer_sheet.questions:

        number = answer.question_number

        if number in answer_lookup:

            duplicate_answers.add(number)
            duplicate_answer_records.append(answer)

        else:

            answer_lookup[number] = answer

    # -------------------------------------------------
    # PREPARE QUESTION PAPER LOOKUP
    # -------------------------------------------------

    paper_numbers = {
        question.question_number
        for question in question_paper.questions
    }

    matched_questions = []
    extra_answers = []

    attempted_count = 0
    unattempted_count = 0
    empty_count = 0

    # -------------------------------------------------
    # MATCH QUESTIONS
    # -------------------------------------------------

    for question in question_paper.questions:

        number = question.question_number
        answer = answer_lookup.get(number)

        question_review = False
        question_reasons = []

        matched_subparts = []

        # ---------------------------------------------
        # QUESTION NOT FOUND IN ANSWER SHEET
        # ---------------------------------------------

        if answer is None:

            question_status = "unattempted"
            unattempted_count += 1

            question_review = True

            question_reasons.append(
                "question_not_found_in_answer_sheet"
            )

        else:

            # -----------------------------------------
            # DUPLICATE ANSWER QUESTION
            # -----------------------------------------

            if number in duplicate_answers:

                question_review = True

                question_reasons.append(
                    "duplicate_question_answer"
                )

            # -----------------------------------------
            # MAIN ANSWER
            # -----------------------------------------

            main_answer = answer.answer_text or ""
            main_attempted = has_answer(main_answer)

            # -----------------------------------------
            # PREPARE ANSWER SUBPART LOOKUP
            # -----------------------------------------

            answer_subparts = {}
            duplicate_subparts = set()

            for part in answer.subparts:

                label = part.subpart.lower()

                if label in answer_subparts:
                    duplicate_subparts.add(label)
                else:
                    answer_subparts[label] = part

            paper_subpart_labels = {
                part.subpart.lower()
                for part in question.subparts
            }

            # -----------------------------------------
            # MATCH PAPER SUBPARTS
            # -----------------------------------------

            for paper_part in question.subparts:

                label = paper_part.subpart.lower()

                answer_part = answer_subparts.get(label)

                # Missing subpart
                if answer_part is None:

                    matched_subparts.append(
                        MatchedSubpart(
                            subpart=label,
                            question_text=paper_part.question_text,
                            answer_text="",
                            max_marks=paper_part.max_marks,
                            status="unattempted",
                            review_required=True,
                            review_reasons=[
                                "subpart_not_found_in_answer_sheet"
                            ]
                        )
                    )

                    question_review = True

                    question_reasons.append(
                        "missing_answer_subpart"
                    )

                    continue

                # -------------------------------------
                # CHECK SUBPART ANSWER
                # -------------------------------------

                part_answer = answer_part.answer_text or ""

                if has_answer(part_answer):
                    part_status = "attempted"
                else:
                    part_status = "empty"

                part_review = answer_part.review_required

                part_reasons = list(
                    answer_part.review_reasons
                )

                # Duplicate subpart
                if label in duplicate_subparts:

                    part_review = True

                    part_reasons.append(
                        "duplicate_answer_subpart"
                    )

                # Empty answer
                if part_status == "empty":

                    part_review = True

                    part_reasons.append(
                        "empty_subpart_answer"
                    )

                matched_subparts.append(
                    MatchedSubpart(
                        subpart=label,
                        question_text=paper_part.question_text,
                        answer_text=part_answer,
                        max_marks=paper_part.max_marks,
                        status=part_status,
                        review_required=part_review,
                        review_reasons=list(
                            dict.fromkeys(part_reasons)
                        )
                    )
                )

            # -----------------------------------------
            # DETECT EXTRA SUBPARTS
            # -----------------------------------------

            for label, answer_part in answer_subparts.items():

                if label not in paper_subpart_labels:

                    matched_subparts.append(
                        MatchedSubpart(
                            subpart=label,
                            question_text="",
                            answer_text=answer_part.answer_text,
                            max_marks=None,
                            status="extra",
                            review_required=True,
                            review_reasons=[
                                "subpart_not_found_in_question_paper"
                            ]
                        )
                    )

                    question_review = True

                    question_reasons.append(
                        "extra_answer_subpart_detected"
                    )

            # -----------------------------------------
            # DETERMINE QUESTION STATUS
            # -----------------------------------------

            attempted_subparts = any(
                part.status == "attempted"
                for part in matched_subparts
            )

            empty_subparts = any(
                part.status == "empty"
                for part in matched_subparts
            )

            if main_attempted or attempted_subparts:

                question_status = "attempted"
                attempted_count += 1

            elif empty_subparts or answer.answer_status == "empty":

                question_status = "empty"
                empty_count += 1

                question_review = True

                question_reasons.append(
                    "empty_answer_requires_review"
                )

            else:

                question_status = "unattempted"
                unattempted_count += 1

            # -----------------------------------------
            # INHERIT ANSWER REVIEW FLAGS
            # -----------------------------------------

            if answer.review_required:
                question_review = True

            question_reasons.extend(
                answer.review_reasons
            )

            if any(
                part.review_required
                for part in matched_subparts
            ):
                question_review = True

        # ---------------------------------------------
        # CREATE MATCHED QUESTION
        # ---------------------------------------------

        matched_questions.append(
            MatchedQuestion(
                question_number=number,
                question_text=question.question_text,
                answer_text=(
                    answer.answer_text
                    if answer is not None
                    else ""
                ),
                max_marks=question.max_marks,
                status=question_status,
                subparts=matched_subparts,
                review_required=question_review,
                review_reasons=list(
                    dict.fromkeys(question_reasons)
                )
            )
        )

    # -------------------------------------------------
    # DETECT EXTRA ANSWER QUESTIONS
    # -------------------------------------------------

    for number, answer in answer_lookup.items():

        if number not in paper_numbers:

            extra_answers.append(
                MatchedQuestion(
                    question_number=number,
                    question_text="",
                    answer_text=answer.answer_text,
                    max_marks=None,
                    status="extra",
                    review_required=True,
                    review_reasons=[
                        "question_not_found_in_question_paper"
                    ]
                )
            )

    # -------------------------------------------------
    # PRESERVE DUPLICATE ANSWER RECORDS
    # -------------------------------------------------

    for answer in duplicate_answer_records:

        duplicate_subparts = []

        for part in answer.subparts:

            duplicate_subparts.append(
                MatchedSubpart(
                    subpart=part.subpart,
                    question_text="",
                    answer_text=part.answer_text,
                    max_marks=None,
                    status="extra",
                    review_required=True,
                    review_reasons=[
                        "duplicate_answer_subpart_record"
                    ]
                )
            )

        extra_answers.append(
            MatchedQuestion(
                question_number=answer.question_number,
                question_text="",
                answer_text=answer.answer_text,
                max_marks=None,
                status="extra",
                subparts=duplicate_subparts,
                review_required=True,
                review_reasons=[
                    "duplicate_question_answer_record"
                ]
            )
        )

    # -------------------------------------------------
    # DUPLICATE QUESTION PAPER NUMBERS
    # -------------------------------------------------

    if question_paper.duplicate_question_numbers:

        review_reasons.append(
            "duplicate_questions_in_question_paper"
        )

    # -------------------------------------------------
    # ANSWER SHEET REVIEW FLAGS
    # -------------------------------------------------

    if answer_sheet.review_required:

        review_reasons.append(
            "answer_sheet_requires_review"
        )

    if answer_sheet.status == "no_text":

        review_reasons.append(
            "answer_sheet_has_no_text"
        )

    # -------------------------------------------------
    # EXTRA ANSWERS REVIEW
    # -------------------------------------------------

    if extra_answers:

        review_reasons.append(
            "extra_answers_detected"
        )

    # -------------------------------------------------
    # FINAL RESULT
    # -------------------------------------------------

    overall_review = (
        bool(review_reasons)
        or any(
            question.review_required
            for question in matched_questions
        )
        or any(
            answer.review_required
            for answer in extra_answers
        )
    )

    if not answer_sheet.questions:

        result_status = "no_answers"

    else:

        result_status = "success"

    return QuestionMatchingResult(

        status=result_status,

        total_questions=len(question_paper.questions),

        attempted_questions=attempted_count,

        unattempted_questions=unattempted_count,

        empty_questions=empty_count,

        matched_questions=matched_questions,

        extra_answers=extra_answers,

        review_required=overall_review,

        review_reasons=list(
            dict.fromkeys(review_reasons)
        )
    )
