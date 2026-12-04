import unittest

from app.schemas.answer_schema import (
    AnswerSubpart,
    StructuredQuestionAnswer,
    AnswerStructuringResult,
)

from app.services.gemini_answer_structurer import (
    validate_structured_answers,
    validate_source_grounding,
    validate_page_metadata,
    prepare_gemini_schema,
    prepare_page_wise_ocr_input,
)


def make_question(
    number="Q1",
    answer="Sample answer",
    status="present",
    subparts=None,
    pages=None,
    continuation=False,
):
    return StructuredQuestionAnswer(
        question_number=number,
        answer_text=answer,
        answer_status=status,
        subparts=subparts or [],
        answer_pages=pages or [],
        continuation_detected=continuation,
    )


def make_result(questions=None, total=None, status="success"):
    questions = questions or []

    return AnswerStructuringResult(
        status=status,
        total_questions=len(questions) if total is None else total,
        questions=questions,
        review_required=False,
    )


class TestValidateStructuredAnswers(unittest.TestCase):

    def test_corrects_question_count(self):
        result = make_result(
            questions=[make_question()],
            total=5,
        )

        validated = validate_structured_answers(result)

        self.assertEqual(validated.total_questions, 1)
        self.assertTrue(validated.review_required)

    def test_detects_duplicate_questions(self):
        result = make_result(
            questions=[
                make_question("Q1"),
                make_question("Q1"),
            ]
        )

        validated = validate_structured_answers(result)

        self.assertEqual(
            validated.duplicate_question_numbers,
            ["Q1"],
        )

        for question in validated.questions:
            self.assertTrue(question.review_required)
            self.assertIn(
                "duplicate_question_number",
                question.review_reasons,
            )

    def test_detects_duplicate_subparts(self):
        result = make_result(
            questions=[
                make_question(
                    subparts=[
                        AnswerSubpart(
                            subpart="a",
                            answer_text="First answer",
                        ),
                        AnswerSubpart(
                            subpart="a",
                            answer_text="Second answer",
                        ),
                    ]
                )
            ]
        )

        validated = validate_structured_answers(result)

        question = validated.questions[0]

        self.assertTrue(question.review_required)

        for subpart in question.subparts:
            self.assertTrue(subpart.review_required)
            self.assertIn(
                "duplicate_subpart",
                subpart.review_reasons,
            )

    def test_detects_empty_subpart_answer(self):
        result = make_result(
            questions=[
                make_question(
                    subparts=[
                        AnswerSubpart(
                            subpart="a",
                            answer_text="   ",
                        )
                    ]
                )
            ]
        )

        validated = validate_structured_answers(result)

        subpart = validated.questions[0].subparts[0]

        self.assertTrue(subpart.review_required)
        self.assertIn(
            "empty_subpart_answer",
            subpart.review_reasons,
        )

    def test_corrects_inconsistent_answer_status(self):
        result = make_result(
            questions=[
                make_question(
                    answer="Actual answer",
                    status="empty",
                )
            ]
        )

        validated = validate_structured_answers(result)

        question = validated.questions[0]

        self.assertEqual(question.answer_status, "present")
        self.assertTrue(question.review_required)
        self.assertIn(
            "answer_status_corrected",
            question.review_reasons,
        )


class TestValidateSourceGrounding(unittest.TestCase):

    def test_recognizes_question_heading(self):
        headings = [
            "Q1",
            "Q.1",
            "Q 1",
            "Question 1",
            "Ques 1",
            "Ans 1",
            "Answer 1",
            "Answer No. 1",
        ]

        for heading in headings:
            with self.subTest(heading=heading):
                result = make_result(
                    questions=[make_question()]
                )

                validated = validate_source_grounding(
                    result,
                    heading + "\nStudent answer",
                )

                self.assertFalse(
                    validated.questions[0].review_required
                )

    def test_flags_unsupported_question_number(self):
        result = make_result(
            questions=[make_question("Q5")]
        )

        validated = validate_source_grounding(
            result,
            "Q1\nSome answer text",
        )

        question = validated.questions[0]

        self.assertTrue(question.review_required)
        self.assertTrue(validated.review_required)
        self.assertIn(
            "question_number_not_found_in_ocr",
            question.review_reasons,
        )


class TestValidatePageMetadata(unittest.TestCase):

    def test_removes_invalid_question_page_references(self):
        result = make_result(
            questions=[
                make_question(pages=[1, 99])
            ]
        )

        validated = validate_page_metadata(
            result,
            valid_page_numbers=[1, 2],
        )

        question = validated.questions[0]

        self.assertEqual(question.answer_pages, [1])
        self.assertTrue(question.review_required)
        self.assertTrue(validated.review_required)
        self.assertIn(
            "invalid_answer_page_reference",
            question.review_reasons,
        )

    def test_detects_cross_page_continuation(self):
        result = make_result(
            questions=[
                make_question(pages=[1, 2])
            ]
        )

        validated = validate_page_metadata(
            result,
            valid_page_numbers=[1, 2],
        )

        self.assertTrue(
            validated.questions[0].continuation_detected
        )

    def test_flags_unverified_continuation(self):
        result = make_result(
            questions=[
                make_question(
                    pages=[1],
                    continuation=True,
                )
            ]
        )

        validated = validate_page_metadata(
            result,
            valid_page_numbers=[1, 2],
        )

        question = validated.questions[0]

        self.assertTrue(question.review_required)
        self.assertIn(
            "unverified_page_continuation",
            question.review_reasons,
        )


class TestPrepareGeminiSchema(unittest.TestCase):

    def test_removes_additional_properties_recursively(self):
        schema = {
            "type": "object",
            "additionalProperties": False,
            "properties": {
                "question": {
                    "type": "object",
                    "additionalProperties": False,
                    "properties": {
                        "answer": {
                            "type": "string"
                        }
                    }
                }
            }
        }

        prepared = prepare_gemini_schema(schema)

        self.assertNotIn("additionalProperties", prepared)

        nested = prepared["properties"]["question"]

        self.assertNotIn("additionalProperties", nested)


class TestPreparePageWiseOCRInput(unittest.TestCase):

    def test_prepares_page_markers_and_text(self):
        pages = [
            {
                "page_number": 1,
                "text": "Original text",
                "clean_text": "Clean page one",
            },
            {
                "page_number": 2,
                "text": "Page two text",
            },
        ]

        source_text, valid_pages = prepare_page_wise_ocr_input(
            pages
        )

        self.assertIn("<<< PAGE 1 >>>", source_text)
        self.assertIn("Clean page one", source_text)
        self.assertIn("<<< PAGE 2 >>>", source_text)
        self.assertIn("Page two text", source_text)
        self.assertEqual(valid_pages, [1, 2])

    def test_skips_invalid_and_empty_pages(self):
        pages = [
            {
                "page_number": 1,
                "text": "Valid text",
            },
            {
                "page_number": "invalid",
                "text": "Invalid page",
            },
            {
                "page_number": 3,
                "text": "   ",
            },
            None,
            {
                "page_number": 4,
                "text": "Fourth page",
            },
        ]

        source_text, valid_pages = prepare_page_wise_ocr_input(
            pages
        )

        self.assertEqual(valid_pages, [1, 4])
        self.assertIn("Valid text", source_text)
        self.assertIn("Fourth page", source_text)
        self.assertNotIn("Invalid page", source_text)


if __name__ == "__main__":
    unittest.main()
