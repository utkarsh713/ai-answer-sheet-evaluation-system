from typing import Literal
from pydantic import BaseModel, Field, ConfigDict, field_validator
import re


class QuestionSubpart(BaseModel):

    model_config = ConfigDict(extra="forbid")

    subpart: str = Field(
        description="Subpart label, for example a, b, i, ii"
    )

    question_text: str = Field(
        description="Exact question text of this subpart"
    )

    max_marks: int | None = Field(
        default=None,
        ge=0,
        description="Maximum marks if explicitly provided"
    )

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )

    @field_validator("subpart")
    @classmethod
    def normalize_subpart(cls, value):
        return value.strip().lower()


class StructuredQuestion(BaseModel):

    model_config = ConfigDict(extra="forbid")

    question_number: str = Field(
        description="Question number such as Q1, Q2"
    )

    question_text: str = Field(
        description="Exact question text from question paper"
    )

    max_marks: int | None = Field(
        default=None,
        ge=0,
        description="Maximum marks explicitly mentioned"
    )

    subparts: list[QuestionSubpart] = Field(
        default_factory=list
    )

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )

    @field_validator("question_number")
    @classmethod
    def normalize_question_number(cls, value):

        value = value.strip().upper()

        match = re.fullmatch(
            r"(?:QUESTION|QUES|Q)\s*\.?\s*(\d+)|(\d+)",
            value
        )

        if not match:
            raise ValueError("Invalid question number")

        number = match.group(1) or match.group(2)

        return f"Q{int(number)}"


class QuestionPaperResult(BaseModel):

    model_config = ConfigDict(extra="forbid")

    status: Literal[
        "success",
        "no_text",
        "no_questions_detected"
    ]

    total_questions: int = Field(ge=0)

    total_marks: int | None = Field(
        default=None,
        ge=0
    )

    questions: list[StructuredQuestion] = Field(
        default_factory=list
    )

    duplicate_question_numbers: list[str] = Field(
        default_factory=list
    )

    review_required: bool

    review_reasons: list[str] = Field(
        default_factory=list
    )