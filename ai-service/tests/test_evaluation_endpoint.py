import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient

from main import app
from app.schemas.question_schema import (
    QuestionPaperResult,
    StructuredQuestion,
)
from app.schemas.answer_schema import (
    AnswerStructuringResult,
    StructuredQuestionAnswer,
)


class TestEvaluationDuplicateQuestions(unittest.TestCase):

    def setUp(self):
        self.client = TestClient(app)

    def tearDown(self):
        self.client.close()

    @patch("app.api.evaluation.evaluate_answer_sheet")
    @patch("app.api.evaluation.structure_answers_with_gemini")
    @patch("app.api.evaluation.structure_question_paper")
    @patch("app.api.evaluation.extract_pdf_text")
    def test_duplicate_question_numbers_block_evaluation(
        self,
        mock_extract,
        mock_structure_paper,
        mock_structure_answers,
        mock_evaluate,
    ):
        mock_extract.return_value = {
            "pages": [
                {
                    "page_number": 1,
                    "clean_text": "Q1 Explain photosynthesis."
                }
            ],
            "total_pages": 1,
            "language": "eng",
            "ocr_provider": "test",
        }

        mock_structure_paper.return_value = QuestionPaperResult(
            status="success",
            total_questions=2,
            total_marks=10,
            questions=[
                StructuredQuestion(
                    question_number="Q1",
                    question_text="Explain photosynthesis.",
                    max_marks=5,
                ),
                StructuredQuestion(
                    question_number="Q1",
                    question_text="Describe respiration.",
                    max_marks=5,
                ),
            ],
            duplicate_question_numbers=["Q1"],
            review_required=True,
            review_reasons=[
                "duplicate_questions_in_question_paper"
            ],
        )

        mock_structure_answers.return_value = AnswerStructuringResult(
            status="success",
            total_questions=1,
            questions=[
                StructuredQuestionAnswer(
                    question_number="Q1",
                    answer_text="Test answer",
                    answer_status="present",
                )
            ],
            review_required=False,
        )

        response = self.client.post(
            "/api/v1/evaluation/evaluate",
            json={
                "question_paper_document_id": "paper-test",
                "answer_sheet_document_id": "answer-test",
                "language": "eng",
            },
        )

        self.assertEqual(response.status_code, 422)

        detail = response.json()["detail"]

        self.assertEqual(
            detail["duplicate_question_numbers"],
            ["Q1"],
        )

        self.assertTrue(
            detail["faculty_approval_required"]
        )

        mock_evaluate.assert_not_called()


if __name__ == "__main__":
    unittest.main(verbosity=2)
