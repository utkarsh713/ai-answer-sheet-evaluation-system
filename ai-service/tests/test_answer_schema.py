import unittest

from pydantic import ValidationError

from app.schemas.answer_schema import (
    AnswerSubpart,
    StructuredQuestionAnswer,
    AnswerStructuringResult,
)


class TestAnswerSubpart(unittest.TestCase):

    def test_subpart_normalization(self):

        subpart = AnswerSubpart(
            subpart=" A ",
            answer_text="Sample answer",
        )

        self.assertEqual(subpart.subpart, "a")

    def test_page_sorting_and_deduplication(self):

        subpart = AnswerSubpart(
            subpart="b",
            answer_text="Sample answer",
            answer_pages=[3, 1, 2, 2, 1],
        )

        self.assertEqual(
            subpart.answer_pages,
            [1, 2, 3],
        )

    def test_invalid_page_number(self):

        with self.assertRaises(ValidationError):

            AnswerSubpart(
                subpart="a",
                answer_text="Sample answer",
                answer_pages=[1, 0, 2],
            )


class TestStructuredQuestionAnswer(unittest.TestCase):

    def test_question_number_normalization(self):

        question = StructuredQuestionAnswer(
            question_number=" question  8 ",
            answer_text="Python is a programming language.",
            answer_status="present",
        )

        self.assertEqual(
            question.question_number,
            "Q8",
        )

    def test_invalid_question_number(self):

        with self.assertRaises(ValidationError):

            StructuredQuestionAnswer(
                question_number="Python",
                answer_text="Sample answer",
                answer_status="present",
            )

    def test_page_sorting_and_deduplication(self):

        question = StructuredQuestionAnswer(
            question_number="Q1",
            answer_text="Sample answer",
            answer_pages=[4, 2, 1, 2, 4],
            answer_status="present",
        )

        self.assertEqual(
            question.answer_pages,
            [1, 2, 4],
        )

    def test_invalid_page_number(self):

        with self.assertRaises(ValidationError):

            StructuredQuestionAnswer(
                question_number="Q1",
                answer_text="Sample answer",
                answer_pages=[1, -1],
                answer_status="present",
            )

    def test_review_flags_preserved(self):

        question = StructuredQuestionAnswer(
            question_number="Q2",
            answer_text="Sample answer",
            answer_status="present",
            review_required=True,
            review_reasons=[
                "ocr_review_required",
                "ambiguous_answer",
            ],
        )

        self.assertTrue(question.review_required)

        self.assertEqual(
            question.review_reasons,
            [
                "ocr_review_required",
                "ambiguous_answer",
            ],
        )

    def test_invalid_answer_status(self):

        with self.assertRaises(ValidationError):

            StructuredQuestionAnswer(
                question_number="Q1",
                answer_text="Sample answer",
                answer_status="missing",
            )


class TestAnswerStructuringResult(unittest.TestCase):

    def test_negative_total_questions_rejected(self):

        with self.assertRaises(ValidationError):

            AnswerStructuringResult(
                status="success",
                total_questions=-1,
                questions=[],
                review_required=False,
            )

    def test_extra_fields_rejected(self):

        with self.assertRaises(ValidationError):

            StructuredQuestionAnswer(
                question_number="Q1",
                answer_text="Sample answer",
                answer_status="present",
                unexpected_field="invalid",
            )


if __name__ == "__main__":
    unittest.main(verbosity=2)
