import os
from pathlib import Path
import re
import unicodedata
from html import unescape

import cv2
import numpy as np
import pymupdf
import pytesseract

from PIL import Image, ImageOps, ImageEnhance


# Use an explicit path when configured. Otherwise use the platform default.
_tesseract_cmd = os.getenv("TESSERACT_CMD")

if _tesseract_cmd:
    pytesseract.pytesseract.tesseract_cmd = _tesseract_cmd

elif os.name == "nt":
    _windows_tesseract = Path(r"C:\Program Files\Tesseract-OCR\tesseract.exe")

    if _windows_tesseract.is_file():
        pytesseract.pytesseract.tesseract_cmd = str(_windows_tesseract)

SUPPORTED_LANGUAGES = {"eng", "hin", "eng+hin"}


def preprocess_image(image_path: str) -> Image.Image:
    """Prepare an image for OCR without aggressive thresholding."""

    path = Path(image_path)

    if not path.is_file():
        raise FileNotFoundError("Image file not found.")

    with Image.open(path) as source:
        image = ImageOps.exif_transpose(source).convert("RGB")

    image_array = np.array(image)

    # RGB to grayscale
    gray = cv2.cvtColor(image_array, cv2.COLOR_RGB2GRAY)

    # Improve local contrast
    clahe = cv2.createCLAHE(
        clipLimit=2.0,
        tileGridSize=(8, 8),
    )
    gray = clahe.apply(gray)

    # Reduce noise while preserving edges
    denoised = cv2.fastNlMeansDenoising(
        gray,
        None,
        h=10,
        templateWindowSize=7,
        searchWindowSize=21,
    )

    # Avoid aggressive binarization for handwriting
    return Image.fromarray(denoised)


def calculate_text_quality(text: str) -> dict:
    """
    Estimate OCR text quality using suspicious character detection.

    Normal punctuation and mathematical symbols are not treated
    as OCR noise. This heuristic does not measure actual OCR accuracy.
    """

    text = text.strip()

    if not text:
        return {
            "character_count": 0,
            "word_count": 0,
            "symbol_ratio": 0.0,
            "quality_flag": "no_text_detected",
        }

    # Remove HTML markup and decode HTML entities.
    clean_text = re.sub(r"<[^>]+>", " ", text)
    clean_text = unescape(clean_text).strip()

    total_chars = sum(
        not character.isspace()
        for character in clean_text
    )

    # Detect control, format, private-use, unassigned and
    # replacement characters. Normal punctuation and math
    # symbols are intentionally excluded.
    suspicious_chars = sum(
        unicodedata.category(character).startswith("C")
        for character in clean_text
        if not character.isspace()
    )

    suspicious_ratio = (
        suspicious_chars / total_chars
        if total_chars
        else 0.0
    )

    return {
        "character_count": len(clean_text),
        "word_count": len(clean_text.split()),
        "symbol_ratio": round(suspicious_ratio, 3),
        "quality_flag": (
            "text_extracted_review_recommended"
            if suspicious_ratio > 0.02
            else "text_extracted_accuracy_unverified"
        ),
    }



def calculate_tesseract_confidence(
    image: Image.Image,
    language: str = "eng",
    psm: int = 6,
) -> dict:
    """Calculate word-level confidence metrics from Tesseract."""

    data = pytesseract.image_to_data(
        image,
        lang=language,
        config=f"--oem 3 --psm {psm}",
        output_type=pytesseract.Output.DICT,
    )

    confidences = []

    for word, confidence in zip(
        data["text"],
        data["conf"],
    ):
        if not str(word).strip():
            continue

        try:
            confidence = float(confidence)
        except (ValueError, TypeError):
            continue

        # Tesseract uses negative confidence for non-word entries.
        if confidence >= 0:
            confidences.append(confidence)

    if not confidences:
        return {
            "provider": "tesseract",
            "recognized_words": 0,
            "average_confidence": None,
            "median_confidence": None,
            "minimum_confidence": None,
            "maximum_confidence": None,
            "confidence_below_90_count": 0,
            "confidence_below_70_count": 0,
            "status": "confidence_unavailable",
        }

    return {
        "provider": "tesseract",
        "recognized_words": len(confidences),
        "average_confidence": round(
            sum(confidences) / len(confidences), 2
        ),
        "median_confidence": round(
            float(np.median(confidences)), 2
        ),
        "minimum_confidence": round(min(confidences), 2),
        "maximum_confidence": round(max(confidences), 2),
        "confidence_below_90_count": sum(
            value < 90 for value in confidences
        ),
        "confidence_below_70_count": sum(
            value < 70 for value in confidences
        ),
        "status": "available",
    }


def extract_image_text(
    image_path: str,
    language: str = "eng",
    psm: int = 6,
) -> dict:
    """Extract text from an image using a selected Tesseract PSM."""

    if language not in SUPPORTED_LANGUAGES:
        raise ValueError(
            "Supported languages are eng, hin and eng+hin."
        )

    if psm not in {3, 6, 11}:
        raise ValueError("PSM must be 3, 6, or 11.")

    image = preprocess_image(image_path)

    text = pytesseract.image_to_string(
        image,
        lang=language,
        config=f"--oem 3 --psm {psm}",
    ).strip()

    try:
        confidence = calculate_tesseract_confidence(
            image,
            language=language,
            psm=psm,
        )
    except Exception as exc:
        print(f"Tesseract confidence calculation failed: {exc}")
        confidence = {
            "provider": "tesseract",
            "recognized_words": 0,
            "average_confidence": None,
            "median_confidence": None,
            "minimum_confidence": None,
            "maximum_confidence": None,
            "confidence_below_90_count": 0,
            "confidence_below_70_count": 0,
            "status": "confidence_unavailable",
        }

    return {
        "text": text,
        "language": language,
        "status": "success" if text else "no_text_detected",
        "psm": psm,
        "preprocessing": "grayscale_clahe_denoise",
        "quality": calculate_text_quality(text),
        "confidence": confidence,
    }


def render_pdf_pages(
    pdf_path: str,
    output_dir: str,
    dpi: int = 300,
) -> list[dict]:
    """Render PDF pages to images."""

    source_path = Path(pdf_path)
    destination = Path(output_dir)

    if not source_path.is_file():
        raise FileNotFoundError("PDF file not found.")

    if not 72 <= dpi <= 600:
        raise ValueError("DPI must be between 72 and 600.")

    destination.mkdir(parents=True, exist_ok=True)

    rendered_pages = []

    with pymupdf.open(source_path) as document:
        if document.needs_pass:
            raise ValueError(
                "Password-protected PDFs are not supported."
            )

        for index, page in enumerate(document):
            page_number = index + 1

            pixmap = page.get_pixmap(
                dpi=dpi,
                alpha=False,
            )

            image_path = destination / f"page_{page_number}.png"
            pixmap.save(str(image_path))

            rendered_pages.append({
                "page_number": page_number,
                "image_path": str(image_path),
                "width": pixmap.width,
                "height": pixmap.height,
            })

    return rendered_pages


def extract_pdf_ocr(
    pdf_path: str,
    output_dir: str,
    language: str = "eng",
    dpi: int = 300,
) -> dict:
    """Run OCR on all pages of a PDF."""

    if language not in SUPPORTED_LANGUAGES:
        raise ValueError(
            "Supported languages are eng, hin and eng+hin."
        )

    rendered_pages = render_pdf_pages(
        pdf_path=pdf_path,
        output_dir=output_dir,
        dpi=dpi,
    )

    results = []

    for page in rendered_pages:
        try:
            result = extract_image_text(
                image_path=page["image_path"],
                language=language,
                psm=6,
            )

            results.append({
                "page_number": page["page_number"],
                **result,
            })

        except Exception as exc:
            results.append({
                "page_number": page["page_number"],
                "text": "",
                "language": language,
                "status": "ocr_failed",
                "error": str(exc),
            })

    return {
        "total_pages": len(results),
        "language": language,
        "pages": results,
    }
