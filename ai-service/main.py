from fastapi import FastAPI

from app.api.health import router as health_router
from app.api.documents import router as documents_router
from app.api.processing import router as processing_router
from app.api.evaluation import router as evaluation_router

app = FastAPI(
    title="PROMOTE AI Evaluation Service",
    description="AI-powered answer sheet evaluation service",
    version="1.0.0",
)

app.include_router(health_router)
app.include_router(documents_router)
app.include_router(processing_router)
app.include_router(evaluation_router)


@app.get("/")
async def root():
    return {
        "message": "PROMOTE AI Evaluation Service is running",
        "status": "healthy",
    }


# Temporary diagnostic handler for multipart validation errors
import logging
from fastapi import Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

logger = logging.getLogger("promote.validation")


@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request: Request, exc: RequestValidationError):
    logger.error(
        "REQUEST VALIDATION FAILED: method=%s path=%s content_type=%s errors=%s body=%r",
        request.method,
        request.url.path,
        request.headers.get("content-type"),
        exc.errors(),
        exc.body,
    )
    return JSONResponse(
        status_code=422,
        content={"detail": exc.errors()},
    )