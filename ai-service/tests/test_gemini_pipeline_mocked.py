import json
import unittest
from types import SimpleNamespace
from unittest.mock import MagicMock, patch

from app.services.gemini_answer_structurer import structure_answers_with_gemini


def make_payload(answer_pages=None):
    return {
        "status": "success",
        "total_questions": 1,
        "questions": [
            {
                "question_number": "Q1",
                "answer_text": "Student answer",
                "subparts": [],
                "answer_pages": answer_pages or [],
                "continuation_detected": False,
                "answer_status": "present",
                "review_required": False,
                "review_reasons": [],
            }
        ],
        "duplicate_question_numbers": [],
        "missing_question_numbers": [],
        "review_required": False,
    }


class TestGeminiPipelineMocked(unittest.TestCase):

    def create_mock_client(self, payload=None, response_text=None):
        mock_models = MagicMock()
        mock_models.generate_content.return_value = SimpleNamespace(
            parsed=payload,
            text=response_text,
        )
        mock_client = SimpleNamespace(models=mock_models)
        return mock_client, mock_models

    def test_empty_text_does_not_call_gemini(self):
        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            side_effect=AssertionError("Gemini client should not be created"),
        ):
            result = structure_answers_with_gemini("")

        self.assertEqual(result.status, "no_text")
        self.assertEqual(result.total_questions, 0)

    def test_plain_text_pipeline(self):
        payload = make_payload()
        mock_client, mock_models = self.create_mock_client(payload)

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ):
            result = structure_answers_with_gemini(
                "Q1\nStudent answer"
            )

        self.assertEqual(result.status, "success")
        self.assertEqual(result.total_questions, 1)
        self.assertEqual(result.questions[0].question_number, "Q1")
        self.assertFalse(result.review_required)
        mock_models.generate_content.assert_called_once()

    def test_pagewise_pipeline_validates_page_metadata(self):
        payload = make_payload(answer_pages=[1])
        mock_client, mock_models = self.create_mock_client(payload)

        pages = [
            {
                "page_number": 1,
                "text": "Q1\nStudent answer",
            }
        ]

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ):
            result = structure_answers_with_gemini(pages)

        self.assertEqual(result.status, "success")
        self.assertEqual(result.questions[0].answer_pages, [1])
        self.assertFalse(result.review_required)

        prompt = mock_models.generate_content.call_args.kwargs["contents"]
        self.assertIn("<<< PAGE 1 >>>", prompt)

    def test_invalid_page_reference_is_flagged(self):
        payload = make_payload(answer_pages=[99])
        mock_client, mock_models = self.create_mock_client(payload)

        pages = [
            {
                "page_number": 1,
                "text": "Q1\nStudent answer",
            }
        ]

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ):
            result = structure_answers_with_gemini(pages)

        self.assertEqual(result.questions[0].answer_pages, [])
        self.assertTrue(result.questions[0].review_required)
        self.assertTrue(result.review_required)
        mock_models.generate_content.assert_called_once()

    def test_response_text_fallback(self):
        payload = make_payload()
        mock_client, mock_models = self.create_mock_client(
            payload=None,
            response_text=json.dumps(payload),
        )

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ):
            result = structure_answers_with_gemini(
                "Q1\nStudent answer"
            )

        self.assertEqual(result.status, "success")
        self.assertEqual(result.total_questions, 1)
        mock_models.generate_content.assert_called_once()


if __name__ == "__main__":
    unittest.main()
