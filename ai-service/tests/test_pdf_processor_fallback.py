import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from pypdf import PdfWriter

from app.services.pdf_processor import extract_pdf_text


class TestPDFProcessorFallback(unittest.TestCase):

    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.upload_dir = Path(self.temp_dir.name)
        self.document_id = "12345678-1234-5678-1234-567812345678"

        self.upload_patch = patch(
            "app.services.pdf_processor.UPLOAD_DIR",
            self.upload_dir,
        )
        self.upload_patch.start()

    def tearDown(self):
        self.upload_patch.stop()
        self.temp_dir.cleanup()

    def test_suspicious_image_ocr_uses_tesseract_fallback(self):
        image_path = self.upload_dir / f"{self.document_id}.png"
        image_path.write_bytes(b"test")

        with (
            patch(
                "app.services.pdf_processor.process_lighton_ocr",
                return_value={"text": "abc\u200b"},
            ),
            patch(
                "app.services.pdf_processor.extract_image_text",
                return_value={
                    "text": "Fallback OCR text",
                    "quality": {
                        "quality_flag": "text_extracted_accuracy_unverified"
                    },
                },
            ) as mock_tesseract,
        ):
            result = extract_pdf_text(self.document_id, "eng")

        self.assertEqual(
            result["pages"][0]["text"],
            "Fallback OCR text",
        )
        self.assertEqual(
            result["pages"][0]["extraction_method"],
            "tesseract_fallback",
        )
        mock_tesseract.assert_called_once()

    def test_normal_image_ocr_does_not_use_fallback(self):
        image_path = self.upload_dir / f"{self.document_id}.png"
        image_path.write_bytes(b"test")

        with (
            patch(
                "app.services.pdf_processor.process_lighton_ocr",
                return_value={"text": "Normal readable OCR text."},
            ),
            patch(
                "app.services.pdf_processor.extract_image_text",
            ) as mock_tesseract,
        ):
            result = extract_pdf_text(self.document_id, "eng")

        self.assertEqual(
            result["pages"][0]["extraction_method"],
            "lighton_ocr",
        )
        mock_tesseract.assert_not_called()

    def test_suspicious_pdf_page_ocr_uses_tesseract_fallback(self):
        pdf_path = self.upload_dir / f"{self.document_id}.pdf"

        writer = PdfWriter()
        writer.add_blank_page(width=300, height=300)

        with pdf_path.open("wb") as output:
            writer.write(output)

        with (
            patch(
                "app.services.pdf_processor.render_pdf_pages",
                return_value=[
                    {
                        "page_number": 1,
                        "image_path": str(self.upload_dir / "page.png"),
                    }
                ],
            ),
            patch(
                "app.services.pdf_processor.process_lighton_ocr",
                return_value={"text": "abc\u200b"},
            ),
            patch(
                "app.services.pdf_processor.extract_image_text",
                return_value={
                    "text": "PDF fallback OCR text",
                    "quality": {
                        "quality_flag": "text_extracted_accuracy_unverified"
                    },
                },
            ) as mock_tesseract,
        ):
            result = extract_pdf_text(self.document_id, "eng")

        self.assertEqual(
            result["pages"][0]["text"],
            "PDF fallback OCR text",
        )
        self.assertEqual(
            result["pages"][0]["extraction_method"],
            "tesseract_fallback",
        )
        mock_tesseract.assert_called_once()


if __name__ == "__main__":
    unittest.main(verbosity=2)
