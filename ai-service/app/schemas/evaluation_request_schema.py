from pydantic import BaseModel, ConfigDict, Field


class EvaluationRequest(BaseModel):

    model_config = ConfigDict(extra="forbid")

    question_paper_document_id: str = Field(min_length=1)

    answer_sheet_document_id: str = Field(min_length=1)

    language: str = Field(
        default="eng",
        pattern=r"^(eng|hin|eng\+hin)$"
    )
