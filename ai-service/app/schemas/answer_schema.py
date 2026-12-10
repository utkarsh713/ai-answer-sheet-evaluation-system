import re

from typing import Literal
from pydantic import (
    BaseModel,
    Field,
    ConfigDict,
    field_validator
)


class AnswerSubpart(BaseModel):

    model_config = ConfigDict(extra="forbid")

    subpart: str = Field(
        description="Subpart label, for example a, b, i, ii"
    )

    answer_text: str = Field(
        description="Student's answer for this subpart"
    )

    answer_pages: list[int] = Field(
        default_factory=list,
        description="1-based PDF page numbers containing this answer"
    )

    continuation_detected: bool = Field(
        default=False,
        description="Whether this subpart's answer continues across pages"
    )

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )

    @field_validator("subpart")
    @classmethod
    def normalize_subpart(cls, value):
        return value.strip().lower()

    @field_validator("answer_pages")
    @classmethod
    def validate_answer_pages(cls, value):

        if any(page < 1 for page in value):
            raise ValueError("Page numbers must be 1 or greater")

        return sorted(set(value))


class StructuredQuestionAnswer(BaseModel):

    model_config = ConfigDict(extra="forbid")

    question_number: str = Field(
        description="Question number, for example Q1 or Q12"
    )

    answer_text: str = Field(
        default="",
        description="Main answer text excluding identified subparts"
    )

    subparts: list[AnswerSubpart] = Field(
        default_factory=list
    )

    answer_pages: list[int] = Field(
        default_factory=list,
        description="1-based PDF page numbers containing this answer"
    )

    continuation_detected: bool = Field(
        default=False,
        description="Whether this answer continues across multiple pages"
    )

    answer_status: Literal["present", "empty"]

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )

    @field_validator("question_number")
    @classmethod
    def validate_question_number(cls, value):

        value = value.strip().upper()

        match = re.fullmatch(
            r"(?:(?:QUESTION|QUES|Q)\s*\.?\s*)?(\d+)",
            value
        )

        if not match:
            raise ValueError("Invalid question number format")

        return "Q" + match.group(1)

    @field_validator("answer_pages")
    @classmethod
    def validate_answer_pages(cls, value):

        if any(page < 1 for page in value):
            raise ValueError("Page numbers must be 1 or greater")

        return sorted(set(value))


class AnswerStructuringResult(BaseModel):

    model_config = ConfigDict(extra="forbid")

    status: Literal[
        "success",
        "no_text",
        "no_questions_detected"
    ]

    total_questions: int = Field(ge=0)

    questions: list[StructuredQuestionAnswer] = Field(
        default_factory=list
    )

    duplicate_question_numbers: list[str] = Field(
        default_factory=list
    )

    missing_question_numbers: list[str] = Field(
        default_factory=list
    )

    review_required: bool
