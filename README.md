# AI-Based Answer Sheet Evaluation System

An AI-powered university examination evaluation platform designed to automate student answer sheet evaluation using Artificial Intelligence (AI), Optical Character Recognition (OCR), and Natural Language Processing (NLP). The system generates question-wise marks and feedback, supports faculty verification, and enables students to securely access their evaluated answer sheets and examination results.

## 🚀 Key Features

- **Question Paper Management:** Upload and manage examination question papers.
- **Answer Key Management:** Define correct answers and subject-specific marking rubrics.
- **Answer Sheet Upload:** Upload scanned student answer sheets in supported document formats.
- **OCR-Based Text Extraction:** Extract text from scanned answer sheets.
- **AI-Assisted Evaluation:** Analyze student answers against answer keys and marking criteria.
- **Question-Wise Marking:** Generate suggested marks for individual questions.
- **Automated Feedback:** Provide explanations, corrections, and improvement suggestions.
- **Faculty Review and Approval:** Allow faculty members to verify and modify AI-generated marks.
- **Student Result Portal:** Enable students to securely view their own evaluated answer sheets, marks, and feedback.
- **Examination Analytics:** Generate subject-wise performance reports and examination statistics.

## 🛠️ Technology Stack

| Component | Technology |
|---|---|
| Frontend | React.js, Vite |
| UI Styling | CSS / Tailwind CSS |
| Backend | Python, FastAPI |
| AI Service | Python, OCR, NLP, AI Models |
| OCR Processing | PaddleOCR or another suitable OCR solution |
| Database | MySQL |
| API Communication | REST API, JSON |
| Version Control | Git, GitHub |

## 📂 Project Structure

```text
ai-answer-sheet-evaluation-system/
│
├── frontend/                 # React frontend
│   ├── src/
│   ├── public/
│   ├── package.json
│   └── README.md
│
├── backend/                  # Backend APIs
│   ├── app/
│   ├── tests/
│   ├── requirements.txt
│   └── README.md
│
├── ai-service/               # AI evaluation service
│   ├── ocr/
│   ├── evaluation/
│   ├── similarity/
│   ├── main.py
│   ├── requirements.txt
│   └── README.md
│
├── docs/                     # Project documentation
│   ├── architecture.md
│   ├── database-design.md
│   └── api-contract.md
│
├── .gitignore
└── README.md
```

## 👥 Team Responsibilities

| Team Member | Responsibility |
|---|---|
| Utkarsh | Frontend Development and Dashboard |
| Sarat | Backend Development and REST APIs |
| Sujal | AI Service, OCR, and Evaluation Pipeline |

## 🔄 Project Workflow

1. **Exam Setup:** The administrator creates an examination and uploads the question paper, answer key, and marking scheme.
2. **Answer Sheet Upload:** Student answer sheets are uploaded and associated with the correct examination and student records.
3. **Text Extraction:** The AI service extracts text from scanned answer sheets using OCR.
4. **Answer Evaluation:** AI analyzes the extracted answers against the expected concepts and marking rubric.
5. **Marks and Feedback:** The system generates question-wise suggested marks, feedback, and an overall score.
6. **Faculty Verification:** Faculty members review, approve, or modify the AI-generated marks.
7. **Result Publication:** Approved results are published through the system.
8. **Student Access:** Students securely view their own evaluated answer sheets, question-wise marks, and feedback.

## 🎯 Project Objective

The primary objective is to reduce the manual workload involved in university examination evaluation, support consistent marking, improve result transparency, and provide students with meaningful feedback on their academic performance.

## 🔐 Security and Reliability

- Role-based access for administrators, faculty members, and students.
- Secure authentication and authorization.
- Student-specific access to examination records.
- Protection of uploaded answer sheets and personal information.
- Faculty verification before final result publication.

## ⚠️ Evaluation Disclaimer

AI-generated marks are suggestions and must be validated through faculty review before final publication. Evaluation accuracy depends on OCR quality, answer-key coverage, subject-specific marking rubrics, and the reliability of the AI models.

## 📌 Project Status

Currently under development.

Individual modules, integrations, and evaluation capabilities will be implemented and tested progressively.

<div align="center">

**Developed by [S GOSWAMI](https://www.linkedin.com/in/sujal-goswami-bb5704353) , [U BARNWAL](https://www.linkedin.com/in/utkarsh-barnwal-1a711b33a) & [S BANIK](https://linkedin.com/in/saratbanik)**

</div>
