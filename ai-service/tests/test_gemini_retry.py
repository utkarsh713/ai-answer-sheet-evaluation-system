import unittest
from types import SimpleNamespace
from unittest.mock import MagicMock, patch

from app.services.gemini_answer_structurer import structure_answers_with_gemini


def make_payload():
    return {
        "status": "success",
        "total_questions": 1,
        "questions": [
            {
                "question_number": "Q1",
                "answer_text": "Student answer",
                "subparts": [],
                "answer_pages": [],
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


class TestGeminiRetryMechanism(unittest.TestCase):

    def test_retry_succeeds_after_first_failure(self):
        mock_models = MagicMock()

        mock_models.generate_content.side_effect = [
            RuntimeError("Temporary Gemini failure"),
            SimpleNamespace(parsed=make_payload(), text=None),
        ]

        mock_client = SimpleNamespace(models=mock_models)

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ), patch(
            "app.services.gemini_answer_structurer.time.sleep"
        ) as mock_sleep:

            result = structure_answers_with_gemini(
                "Q1\nStudent answer"
            )

        self.assertEqual(result.status, "success")
        self.assertEqual(mock_models.generate_content.call_count, 2)
        mock_sleep.assert_called_once_with(3)

    def test_retry_succeeds_after_two_failures(self):
        mock_models = MagicMock()

        mock_models.generate_content.side_effect = [
            RuntimeError("First failure"),
            RuntimeError("Second failure"),
            SimpleNamespace(parsed=make_payload(), text=None),
        ]

        mock_client = SimpleNamespace(models=mock_models)

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ), patch(
            "app.services.gemini_answer_structurer.time.sleep"
        ) as mock_sleep:

            result = structure_answers_with_gemini(
                "Q1\nStudent answer"
            )

        self.assertEqual(result.status, "success")
        self.assertEqual(mock_models.generate_content.call_count, 3)
        self.assertEqual(mock_sleep.call_count, 2)
        mock_sleep.assert_any_call(3)
        mock_sleep.assert_any_call(6)

    def test_all_three_attempts_fail(self):
        mock_models = MagicMock()
        mock_models.generate_content.side_effect = RuntimeError(
            "Gemini unavailable"
        )

        mock_client = SimpleNamespace(models=mock_models)

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ), patch(
            "app.services.gemini_answer_structurer.time.sleep"
        ) as mock_sleep:

            with self.assertRaises(RuntimeError):
                structure_answers_with_gemini(
                    "Q1\nStudent answer"
                )

        self.assertEqual(mock_models.generate_content.call_count, 3)
        self.assertEqual(mock_sleep.call_count, 2)

    def test_no_retry_when_first_attempt_succeeds(self):
        mock_models = MagicMock()
        mock_models.generate_content.return_value = SimpleNamespace(
            parsed=make_payload(),
            text=None,
        )

        mock_client = SimpleNamespace(models=mock_models)

        with patch(
            "app.services.gemini_answer_structurer.get_gemini_client",
            return_value=mock_client,
        ), patch(
            "app.services.gemini_answer_structurer.time.sleep"
        ) as mock_sleep:

            result = structure_answers_with_gemini(
                "Q1\nStudent answer"
            )

        self.assertEqual(result.status, "success")
        mock_models.generate_content.assert_called_once()
        mock_sleep.assert_not_called()


if __name__ == "__main__":
    unittest.main()
