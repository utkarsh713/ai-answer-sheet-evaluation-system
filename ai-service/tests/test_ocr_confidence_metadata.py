import unittest

from app.api.processing import apply_ocr_review_flags


class TestOCRConfidenceMetadata(unittest.TestCase):

    def test_low_confidence_alone_does_not_trigger_review(self):

        structured_data = {
            "questions": [
                {
                    "question_number": "Q1",
                    "answer_pages": [1],
                    "review_required": False,
                    "review_reasons": [],
                    "subparts": [],
                }
            ],
            "review_required": False,
        }

        pages = [
            {
                "page_number": 1,
                "status": "success",
                "extraction_method": "tesseract",
                "quality": {
                    "quality_flag": "text_extracted_accuracy_unverified",
                },
                "confidence": {
                    "provider": "tesseract",
                    "recognized_words": 171,
                    "average_confidence": 65.0,
                    "minimum_confidence": 8.0,
                    "confidence_below_70_count": 40,
                    "status": "available",
                },
            }
        ]

        result = apply_ocr_review_flags(
            structured_data,
            pages,
        )

        self.assertFalse(
            result["questions"][0]["review_required"]
        )

        self.assertFalse(result["review_required"])

        self.assertEqual(
            result["questions"][0]["review_reasons"],
            [],
        )

        print(
            "\nTEST - Low confidence alone does not trigger review: PASS"
        )


if __name__ == "__main__":
    unittest.main()
