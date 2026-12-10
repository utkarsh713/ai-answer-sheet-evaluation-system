import io
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient
from PIL import Image
from pypdf import PdfWriter

from main import app


class TestDocumentUpload(unittest.TestCase):

    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.upload_dir = Path(self.temp_dir.name)
        self.client = TestClient(app)

        self.patches = [
            patch("app.api.documents.UPLOAD_DIR", self.upload_dir),
        ]

        for item in self.patches:
            item.start()

    def tearDown(self):
        for item in reversed(self.patches):
            item.stop()

        self.client.close()
        self.temp_dir.cleanup()

    def create_png(self):
        buffer = io.BytesIO()
        Image.new("RGB", (100, 100), "white").save(buffer, format="PNG")
        return buffer.getvalue()

    def create_pdf(self):
        buffer = io.BytesIO()
        writer = PdfWriter()
        writer.add_blank_page(width=300, height=300)
        writer.write(buffer)
        return buffer.getvalue()

    def test_valid_png_upload(self):
        response = self.client.post(
            "/api/v1/documents/upload",
            files={"file": ("test.png", self.create_png(), "image/png")},
        )

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["document_type"], "image")
        self.assertEqual(response.json()["page_count"], 1)
        self.assertEqual(len(list(self.upload_dir.iterdir())), 1)

    def test_valid_pdf_upload(self):
        response = self.client.post(
            "/api/v1/documents/upload",
            files={"file": ("test.pdf", self.create_pdf(), "application/pdf")},
        )

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["document_type"], "pdf")
        self.assertEqual(response.json()["page_count"], 1)

    def test_image_extension_mismatch(self):
        response = self.client.post(
            "/api/v1/documents/upload",
            files={"file": ("fake.jpg", self.create_png(), "image/jpeg")},
        )

        self.assertEqual(response.status_code, 400)
        self.assertEqual(len(list(self.upload_dir.iterdir())), 0)

    def test_corrupted_image_rejected(self):
        response = self.client.post(
            "/api/v1/documents/upload",
            files={"file": ("broken.png", b"not-an-image", "image/png")},
        )

        self.assertEqual(response.status_code, 400)
        self.assertEqual(len(list(self.upload_dir.iterdir())), 0)

    def test_empty_file_rejected(self):
        response = self.client.post(
            "/api/v1/documents/upload",
            files={"file": ("empty.pdf", b"", "application/pdf")},
        )

        self.assertEqual(response.status_code, 400)
        self.assertEqual(len(list(self.upload_dir.iterdir())), 0)

    def test_unsupported_extension_rejected(self):
        response = self.client.post(
            "/api/v1/documents/upload",
            files={"file": ("test.exe", b"content", "application/octet-stream")},
        )

        self.assertEqual(response.status_code, 415)

    def test_oversized_upload_rejected_and_cleaned(self):
        with patch("app.api.documents.MAX_FILE_SIZE", 10):
            response = self.client.post(
                "/api/v1/documents/upload",
                files={"file": ("large.png", self.create_png(), "image/png")},
            )

        self.assertEqual(response.status_code, 413)
        self.assertEqual(len(list(self.upload_dir.iterdir())), 0)


if __name__ == "__main__":
    unittest.main(verbosity=2)
