import unittest

from app.schemas.answer_schema import (
    AnswerSubpart,
    StructuredQuestionAnswer,
    AnswerStructuringResult,
)

from app.services.gemini_answer_structurer import (
    validate_structured_answers,
    validate_source_grounding,
    validate_page_metadata,
    prepare_page_wise_ocr_input,
)


def make_question(
    number="Q1",
    answer="Sample answer",
    status="present",
    subparts=None,
):
    return StructuredQuestionAnswer(
        question_number=number,
        answer_text=answer,
        answer_status=status,
        subparts=subparts or [],
    )


def make_result(questions=None, status="success"):
    questions = questions or []

    return AnswerStructuringResult(
        status=status,
        total_questions=len(questions),
        questions=questions,
        review_required=False,
    )


class TestSourceGroundingEdgeCases(unittest.TestCase):

    def test_q1_does_not_match_q10(self):
        result = make_result(
            questions=[make_question("Q1")]
        )

        validated = validate_source_grounding(
            result,
            "Q10\nSome answer text",
        )

        self.assertTrue(
            validated.questions[0].review_required
        )

    def test_question_number_inside_sentence_is_not_heading(self):
        result = make_result(
            questions=[make_question("Q1")]
        )

        validated = validate_source_grounding(
            result,
            "The answer to Q1 is explained below.",
        )

        self.assertTrue(
            validated.questions[0].review_required
        )


class TestOverallStatusEdgeCases(unittest.TestCase):

    def test_empty_questions_corrects_success_status(self):
        result = make_result(
            questions=[],
            status="success",
        )

        validated = validate_structured_answers(result)

        self.assertEqual(
            validated.status,
            "no_questions_detected",
        )

        self.assertTrue(validated.review_required)

    def test_questions_correct_no_text_status(self):
        result = make_result(
            questions=[make_question()],
            status="no_text",
        )

        validated = validate_structured_answers(result)

        self.assertEqual(validated.status, "success")
        self.assertTrue(validated.review_required)


class TestSubpartPageMetadataEdgeCases(unittest.TestCase):

    def test_removes_invalid_subpart_page_reference(self):
        subpart = AnswerSubpart(
            subpart="a",
            answer_text="Subpart answer",
            answer_pages=[1, 99],
        )

        result = make_result(
            questions=[
                make_question(subparts=[subpart])
            ]
        )

        validated = validate_page_metadata(
            result,
            valid_page_numbers=[1, 2],
        )

        question = validated.questions[0]
        validated_subpart = question.subparts[0]

        self.assertEqual(
            validated_subpart.answer_pages,
            [1],
        )

        self.assertTrue(validated_subpart.review_required)
        self.assertTrue(question.review_required)
        self.assertTrue(validated.review_required)

        self.assertIn(
            "invalid_answer_page_reference",
            validated_subpart.review_reasons,
        )

    def test_detects_subpart_cross_page_continuation(self):
        subpart = AnswerSubpart(
            subpart="a",
            answer_text="Continued answer",
            answer_pages=[1, 2],
        )

        result = make_result(
            questions=[
                make_question(subparts=[subpart])
            ]
        )

        validated = validate_page_metadata(
            result,
            valid_page_numbers=[1, 2],
        )

        question = validated.questions[0]
        validated_subpart = question.subparts[0]

        self.assertTrue(
            validated_subpart.continuation_detected
        )

        self.assertFalse(validated_subpart.review_required)
        self.assertFalse(question.review_required)

    def test_propagates_existing_subpart_review_flag(self):
        subpart = AnswerSubpart(
            subpart="a",
            answer_text="Subpart answer",
            review_required=True,
            review_reasons=["manual_check"],
        )

        result = make_result(
            questions=[
                make_question(subparts=[subpart])
            ]
        )

        validated = validate_page_metadata(
            result,
            valid_page_numbers=[1],
        )

        self.assertTrue(
            validated.questions[0].review_required
        )

        self.assertTrue(validated.review_required)


class TestDuplicateOCRPages(unittest.TestCase):

    def test_duplicate_page_numbers_are_deduplicated(self):
        pages = [
            {
                "page_number": 1,
                "text": "First section",
            },
            {
                "page_number": 1,
                "text": "Second section",
            },
        ]

        source_text, valid_pages = prepare_page_wise_ocr_input(
            pages
        )

        self.assertEqual(valid_pages, [1])

        self.assertIn("First section", source_text)
        self.assertIn("Second section", source_text)


if __name__ == "__main__":
    unittest.main()
