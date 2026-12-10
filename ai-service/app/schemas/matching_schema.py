from typing import Literal
from pydantic import BaseModel, Field, ConfigDict


class MatchedSubpart(BaseModel):

    model_config = ConfigDict(extra="forbid")

    subpart: str

    question_text: str

    answer_text: str = ""

    max_marks: int | None = None

    status: Literal[
        "attempted",
        "unattempted",
        "empty",
        "extra"
    ]

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )


class MatchedQuestion(BaseModel):

    model_config = ConfigDict(extra="forbid")

    question_number: str

    question_text: str

    answer_text: str = ""

    max_marks: int | None = None

    status: Literal[
        "attempted",
        "unattempted",
        "empty",
        "extra"
    ]

    subparts: list[MatchedSubpart] = Field(
        default_factory=list
    )

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )


class QuestionMatchingResult(BaseModel):

    model_config = ConfigDict(extra="forbid")

    status: Literal[
        "success",
        "no_questions",
        "no_answers"
    ]

    total_questions: int

    attempted_questions: int

    unattempted_questions: int

    empty_questions: int

    extra_answers: list[MatchedQuestion] = Field(
        default_factory=list
    )

    matched_questions: list[MatchedQuestion] = Field(
        default_factory=list
    )

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )