from typing import Literal

from pydantic import (
    BaseModel,
    Field,
    ConfigDict,
    model_validator
)


# =====================================================
# INDIVIDUAL ANSWER EVALUATION
# =====================================================

class AnswerEvaluation(BaseModel):

    model_config = ConfigDict(extra="forbid")

    question_number: str
    subpart: str | None = None

    question_text: str
    student_answer: str

    max_marks: float = Field(ge=0)

    awarded_marks: float | None = Field(
        default=None,
        ge=0
    )

    status: Literal[
        "evaluated",
        "not_evaluated",
        "needs_review"
    ]

    feedback: str = ""

    strengths: list[str] = Field(default_factory=list)
    improvements: list[str] = Field(default_factory=list)

    confidence: Literal[
        "high",
        "medium",
        "low",
        "not_assessed"
    ] = "not_assessed"

    review_required: bool = False
    review_reasons: list[str] = Field(default_factory=list)

    @model_validator(mode="after")
    def validate_marks(self):

        if self.awarded_marks is not None:

            if self.awarded_marks > self.max_marks:
                raise ValueError(
                    "Awarded marks cannot exceed maximum marks"
                )

        if self.status == "evaluated" and self.awarded_marks is None:

            raise ValueError(
                "Evaluated answer must have awarded marks"
            )

        if self.status == "not_evaluated" and self.awarded_marks is not None:

            raise ValueError(
                "Not evaluated answer cannot have awarded marks"
            )

        if self.status == "needs_review":

            self.review_required = True

        return self


# =====================================================
# QUESTION-WISE EVALUATION
# =====================================================

class QuestionEvaluation(BaseModel):

    model_config = ConfigDict(extra="forbid")

    question_number: str

    max_marks: float = Field(ge=0)

    awarded_marks: float | None = Field(
        default=None,
        ge=0
    )

    status: Literal[
        "evaluated",
        "partially_evaluated",
        "not_evaluated",
        "needs_review"
    ]

    subpart_evaluations: list[AnswerEvaluation] = Field(
        default_factory=list
    )

    review_required: bool = False
    review_reasons: list[str] = Field(default_factory=list)

    @model_validator(mode="after")
    def validate_question_marks(self):

        if self.awarded_marks is not None:

            if self.awarded_marks > self.max_marks:
                raise ValueError(
                    "Question marks cannot exceed maximum marks"
                )

        if self.status == "evaluated" and self.awarded_marks is None:

            raise ValueError(
                "Evaluated question must have awarded marks"
            )

        if self.status == "not_evaluated" and self.awarded_marks is not None:

            raise ValueError(
                "Not evaluated question cannot have awarded marks"
            )

        # Subpart marks validation

        if self.subpart_evaluations:

            known_marks = [
                item.awarded_marks
                for item in self.subpart_evaluations
            ]

            if all(mark is not None for mark in known_marks):

                calculated_marks = sum(known_marks)

                if calculated_marks > self.max_marks:

                    raise ValueError(
                        "Subpart marks exceed question maximum marks"
                    )

                if self.awarded_marks is not None:

                    if abs(
                        self.awarded_marks - calculated_marks
                    ) > 0.001:

                        raise ValueError(
                            "Question marks must equal subpart marks total"
                        )

                else:

                    self.awarded_marks = calculated_marks

        # Review status propagation

        if self.status == "needs_review":

            self.review_required = True

        if any(
            item.review_required or item.status == "needs_review"
            for item in self.subpart_evaluations
        ):

            self.review_required = True

        return self


# =====================================================
# COMPLETE ANSWER SHEET EVALUATION
# =====================================================

class AnswerSheetEvaluationResult(BaseModel):

    model_config = ConfigDict(extra="forbid")

    status: Literal[
        "success",
        "partial",
        "needs_review",
        "failed"
    ]

    total_questions: int = Field(ge=0)

    total_max_marks: float = Field(ge=0)

    total_awarded_marks: float | None = Field(
        default=None,
        ge=0
    )

    evaluated_questions: int = Field(ge=0)

    pending_questions: int = Field(ge=0)

    question_evaluations: list[QuestionEvaluation] = Field(
        default_factory=list
    )

    overall_feedback: str = ""

    review_required: bool = False

    review_reasons: list[str] = Field(
        default_factory=list
    )

    faculty_approval_required: bool = True

    @model_validator(mode="after")
    def validate_result(self):

        # =================================================
        # 1. TOTAL MARKS VALIDATION
        # =================================================

        if self.total_awarded_marks is not None:

            if self.total_awarded_marks > self.total_max_marks:

                raise ValueError(
                    "Total awarded marks cannot exceed total maximum marks"
                )

        # =================================================
        # 2. FACULTY APPROVAL SAFEGUARD
        # =================================================

        if not self.faculty_approval_required:

            raise ValueError(
                "Faculty approval must remain required"
            )

        # =================================================
        # 3. QUESTION RECORD COUNT VALIDATION
        # =================================================

        if len(self.question_evaluations) != self.total_questions:

            raise ValueError(
                "Question evaluation records must match total questions"
            )

        # =================================================
        # 4. UNIQUE QUESTION NUMBERS
        # =================================================

        question_numbers = [
            q.question_number
            for q in self.question_evaluations
        ]

        if len(question_numbers) != len(set(question_numbers)):

            raise ValueError(
                "Duplicate question evaluation records detected"
            )

        # =================================================
        # 5. MAXIMUM MARKS RECONCILIATION
        # =================================================

        calculated_max_marks = sum(
            q.max_marks
            for q in self.question_evaluations
        )

        if abs(
            calculated_max_marks - self.total_max_marks
        ) > 0.001:

            raise ValueError(
                "Question maximum marks do not match total maximum marks"
            )

        # =================================================
        # 6. AWARDED MARKS RECONCILIATION
        # =================================================

        available_marks = [
            q.awarded_marks
            for q in self.question_evaluations
            if q.awarded_marks is not None
        ]

        calculated_awarded_marks = sum(available_marks)

        if self.total_awarded_marks is not None:

            if abs(
                calculated_awarded_marks - self.total_awarded_marks
            ) > 0.001:

                raise ValueError(
                    "Question awarded marks do not match total awarded marks"
                )

        elif available_marks:

            raise ValueError(
                "Total awarded marks missing from evaluation summary"
            )

        # =================================================
        # 7. ACTUAL QUESTION STATUS COUNT RECONCILIATION
        # =================================================

        # Only fully evaluated questions count as evaluated.

        actual_evaluated = sum(
            1
            for q in self.question_evaluations
            if q.status == "evaluated"
        )

        # Partially evaluated, not evaluated and needs review
        # all count as pending.

        actual_pending = sum(
            1
            for q in self.question_evaluations
            if q.status != "evaluated"
        )

        if self.evaluated_questions != actual_evaluated:

            raise ValueError(
                "Evaluated question count does not match question records"
            )

        if self.pending_questions != actual_pending:

            raise ValueError(
                "Pending question count does not match question records"
            )

        # =================================================
        # 8. EVALUATION STATUS CONSISTENCY
        # =================================================

        if self.status == "success":

            if self.pending_questions > 0:

                raise ValueError(
                    "Successful evaluation cannot contain pending questions"
                )

            if self.evaluated_questions != self.total_questions:

                raise ValueError(
                    "Successful evaluation requires all questions to be evaluated"
                )

        if self.status == "partial":

            if self.pending_questions == 0:

                raise ValueError(
                    "Partial evaluation must contain pending questions"
                )

        if self.status == "failed":

            if self.total_awarded_marks is not None:

                raise ValueError(
                    "Failed evaluation cannot contain awarded marks"
                )

        # =================================================
        # 9. REVIEW STATUS PROPAGATION
        # =================================================

        if self.status == "needs_review":

            self.review_required = True

        if any(
            q.review_required or q.status == "needs_review"
            for q in self.question_evaluations
        ):

            self.review_required = True

        return self