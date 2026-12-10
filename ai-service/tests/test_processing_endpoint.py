import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient

from main import app


class TestStructureEndpoint(unittest.TestCase):

    def setUp(self):
        self.client = TestClient(
            app,
            raise_server_exceptions=False
        )

    # ==========================================
    # TEST 1: SUCCESSFUL STRUCTURING
    # ==========================================

    @patch("app.api.processing.structure_answers_with_gemini")
    @patch("app.api.processing.extract_pdf_text")
    def test_structure_endpoint_with_ocr_review(
        self,
        mock_extract,
        mock_gemini,
    ):

        mock_extract.return_value = {
            "document_id": "test-document",
            "total_pages": 2,
            "language": "eng",
            "ocr_provider": "deapi",
            "pages": [
                {
                    "page_number": 1,
                    "status": "success",
                    "clean_text": "Q8 Packet Switching",
                    "quality": {
                        "quality_flag": "text_extracted_accuracy_unverified"
                    },
                },
                {
                    "page_number": 2,
                    "status": "review_required",
                    "clean_text": "Continuation of Q8",
                    "quality": {
                        "quality_flag": "text_extracted_review_recommended"
                    },
                },
            ],
        }

        mock_gemini.return_value = {
            "status": "success",
            "total_questions": 1,
            "questions": [
                {
                    "question_number": "Q8",
                    "answer_text": "Packet Switching explanation",
                    "answer_pages": [1, 2],
                    "continuation_detected": True,
                    "answer_status": "present",
                    "review_required": False,
                    "review_reasons": [],
                    "subparts": [],
                }
            ],
            "duplicate_question_numbers": [],
            "missing_question_numbers": [],
            "review_required": False,
        }

        response = self.client.get(
            "/api/v1/documents/test-document/structure"
        )

        self.assertEqual(response.status_code, 200)

        result = response.json()

        self.assertEqual(
            result["document_id"],
            "test-document",
        )

        question = result["structuring"]["questions"][0]

        self.assertTrue(question["review_required"])

        self.assertIn(
            "source_ocr_page_2_requires_review",
            question["review_reasons"],
        )

        self.assertTrue(
            result["structuring"]["review_required"]
        )

        mock_extract.assert_called_once()
        mock_gemini.assert_called_once()

        print("\nTEST 1 - Successful structuring: PASS")

    # ==========================================
    # TEST 2: NO PAGES AVAILABLE
    # ==========================================

    @patch("app.api.processing.structure_answers_with_gemini")
    @patch("app.api.processing.extract_pdf_text")
    def test_no_pages_available(
        self,
        mock_extract,
        mock_gemini,
    ):

        mock_extract.return_value = {
            "document_id": "empty-document",
            "total_pages": 0,
            "language": "eng",
            "ocr_provider": "deapi",
            "pages": [],
        }

        response = self.client.get(
            "/api/v1/documents/empty-document/structure"
        )

        self.assertEqual(response.status_code, 422)

        self.assertIn(
            "No pages were available",
            response.json()["detail"],
        )

        mock_gemini.assert_not_called()

        print("TEST 2 - No pages available: PASS")

    # ==========================================
    # TEST 3: NO READABLE OCR TEXT
    # ==========================================

    @patch("app.api.processing.structure_answers_with_gemini")
    @patch("app.api.processing.extract_pdf_text")
    def test_no_readable_text(
        self,
        mock_extract,
        mock_gemini,
    ):

        mock_extract.return_value = {
            "document_id": "no-text-document",
            "total_pages": 2,
            "language": "eng",
            "ocr_provider": "deapi",
            "pages": [
                {
                    "page_number": 1,
                    "status": "review_required",
                    "clean_text": "",
                    "text": "",
                    "quality": {
                        "quality_flag": "no_text_detected"
                    },
                },
                {
                    "page_number": 2,
                    "status": "review_required",
                    "clean_text": "",
                    "text": "",
                    "quality": {
                        "quality_flag": "no_text_detected"
                    },
                },
            ],
        }

        response = self.client.get(
            "/api/v1/documents/no-text-document/structure"
        )

        self.assertEqual(response.status_code, 422)

        self.assertIn(
            "No readable text",
            response.json()["detail"],
        )

        mock_gemini.assert_not_called()

        print("TEST 3 - No readable OCR text: PASS")

    # ==========================================
    # TEST 4: GEMINI STRUCTURING FAILURE
    # ==========================================

    @patch("app.api.processing.structure_answers_with_gemini")
    @patch("app.api.processing.extract_pdf_text")
    def test_gemini_structuring_failure(
        self,
        mock_extract,
        mock_gemini,
    ):

        mock_extract.return_value = {
            "document_id": "gemini-failure-document",
            "total_pages": 1,
            "language": "eng",
            "ocr_provider": "deapi",
            "pages": [
                {
                    "page_number": 1,
                    "status": "success",
                    "clean_text": "Q1 Explain Python",
                    "quality": {},
                }
            ],
        }

        mock_gemini.side_effect = RuntimeError(
            "Simulated Gemini service failure"
        )

        response = self.client.get(
            "/api/v1/documents/gemini-failure-document/structure"
        )

        self.assertEqual(response.status_code, 502)

        mock_extract.assert_called_once()
        mock_gemini.assert_called_once()

        print("TEST 4 - Gemini failure response: PASS")


    # ==========================================
    # TEST 5: OCR EXTRACTION FAILURE
    # ==========================================

    @patch("app.api.processing.structure_answers_with_gemini")
    @patch("app.api.processing.extract_pdf_text")
    def test_ocr_extraction_failure(
        self,
        mock_extract,
        mock_gemini,
    ):

        mock_extract.side_effect = RuntimeError(
            "Simulated OCR service failure"
        )

        response = self.client.get(
            "/api/v1/documents/ocr-failure-document/structure"
        )

        self.assertEqual(response.status_code, 502)

        self.assertEqual(
            response.json()["detail"],
            "OCR extraction service failed. Please try again later.",
        )

        mock_extract.assert_called_once()
        mock_gemini.assert_not_called()

        print("TEST 5 - OCR extraction failure: PASS")

    # ==========================================
    # TEST 6: EXTRACT ENDPOINT SUCCESS
    # ==========================================

    @patch("app.api.processing.extract_pdf_text")
    def test_extract_endpoint_success(
        self,
        mock_extract,
    ):

        mock_extract.return_value = {
            "document_id": "extract-success-document",
            "total_pages": 2,
            "language": "eng",
            "ocr_provider": "deapi",
            "pages": [
                {
                    "page_number": 1,
                    "status": "success",
                    "clean_text": "Sample OCR text",
                }
            ],
        }

        response = self.client.get(
            "/api/v1/documents/extract-success-document/extract"
        )

        self.assertEqual(response.status_code, 200)

        self.assertEqual(
            response.json()["document_id"],
            "extract-success-document",
        )

        mock_extract.assert_called_once()

        print("TEST 6 - Extract endpoint success: PASS")


    # ==========================================
    # TEST 7: EXTRACT ENDPOINT OCR FAILURE
    # ==========================================

    @patch("app.api.processing.extract_pdf_text")
    def test_extract_endpoint_ocr_failure(
        self,
        mock_extract,
    ):

        mock_extract.side_effect = RuntimeError(
            "Simulated OCR extraction failure"
        )

        response = self.client.get(
            "/api/v1/documents/extract-failure-document/extract"
        )

        self.assertEqual(response.status_code, 502)

        self.assertEqual(
            response.json()["detail"],
            "OCR extraction service failed. Please try again later.",
        )

        mock_extract.assert_called_once()

        print("TEST 7 - Extract endpoint OCR failure: PASS")

if __name__ == "__main__":
    unittest.main(verbosity=2)
