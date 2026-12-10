import unittest
from unittest.mock import patch

from app.schemas.evaluation_schema import AnswerEvaluation
from app.schemas.matching_schema import (
    MatchedQuestion,
    MatchedSubpart,
)

from app.services.gemini_evaluator import evaluate_one_question


class TestGeminiEvaluatorRegression(unittest.TestCase):

    def make_subpart(
        self,
        label,
        max_marks=5,
        status="attempted",
        review_required=False,
        review_reasons=None,
        answer_text="Student answer",
    ):
        return MatchedSubpart(
            subpart=label,
            question_text=f"Explain part {label}",
            answer_text=answer_text,
            max_marks=max_marks,
            status=status,
            review_required=review_required,
            review_reasons=review_reasons or [],
        )

    def make_evaluation(self, question_number="Q1", subpart="a"):
        return AnswerEvaluation(
            question_number=question_number,
            subpart=subpart,
            question_text=f"Explain part {subpart}",
            student_answer="Student answer",
            max_marks=5,
            awarded_marks=4,
            status="evaluated",
            feedback="Good answer",
            confidence="high",
        )

    def make_question(
        self,
        subparts,
        review_required=False,
        review_reasons=None,
        max_marks=10,
    ):
        return MatchedQuestion(
            question_number="Q1",
            question_text="Explain the given concepts",
            answer_text="",
            max_marks=max_marks,
            status="attempted",
            subparts=subparts,
            review_required=review_required,
            review_reasons=review_reasons or [],
        )

    @patch("app.services.gemini_evaluator.evaluate_single_answer")
    def test_parent_review_does_not_block_valid_subparts(
        self,
        mock_evaluate,
    ):
        question = self.make_question(
            subparts=[
                self.make_subpart("a"),
                self.make_subpart("b"),
            ],
            review_required=True,
            review_reasons=["ocr_quality_warning"],
        )

        mock_evaluate.side_effect = [
            self.make_evaluation(subpart="a"),
            AnswerEvaluation(
                question_number="Q1",
                subpart="b",
                question_text="Explain part b",
                student_answer="Student answer",
                max_marks=5,
                awarded_marks=3,
                status="evaluated",
                feedback="Correct",
                confidence="high",
            ),
        ]

        result = evaluate_one_question(question, client=None)

        self.assertEqual(mock_evaluate.call_count, 2)
        self.assertEqual(result.awarded_marks, 7)
        self.assertTrue(result.review_required)
        self.assertIn(
            "ocr_quality_warning",
            result.review_reasons,
        )

    @patch("app.services.gemini_evaluator.evaluate_single_answer")
    def test_extra_subpart_does_not_block_valid_subpart(
        self,
        mock_evaluate,
    ):
        question = self.make_question(
            subparts=[
                self.make_subpart("a"),
                self.make_subpart(
                    "c",
                    max_marks=None,
                    status="extra",
                    review_required=True,
                    review_reasons=[
                        "extra_subpart_not_in_question_paper"
                    ],
                ),
            ],
        )

        mock_evaluate.return_value = self.make_evaluation()

        result = evaluate_one_question(question, client=None)

        self.assertEqual(mock_evaluate.call_count, 1)
        self.assertEqual(result.awarded_marks, 4)
        self.assertTrue(result.review_required)
        self.assertIn(
            "extra_subpart_not_in_question_paper",
            result.review_reasons,
        )

        self.assertEqual(
            len(result.subpart_evaluations),
            1,
        )

    @patch("app.services.gemini_evaluator.evaluate_single_answer")
    def test_missing_marks_do_not_block_other_subparts(
        self,
        mock_evaluate,
    ):
        question = self.make_question(
            subparts=[
                self.make_subpart("a", max_marks=5),
                self.make_subpart("b", max_marks=None),
            ],
        )

        mock_evaluate.return_value = self.make_evaluation()

        result = evaluate_one_question(question, client=None)

        self.assertEqual(mock_evaluate.call_count, 1)
        self.assertEqual(result.awarded_marks, 4)
        self.assertTrue(result.review_required)
        self.assertIn(
            "missing_subpart_maximum_marks",
            result.review_reasons,
        )


if __name__ == "__main__":
    unittest.main()
