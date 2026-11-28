import re


# Recognize different answer headings:
# Q1, Q.1, Question 1, Que 1,
# Ans 1, Ans. 1, Answer 1, Answer No. 1

ANSWER_HEADER_PATTERN = re.compile(
    r"^\s*(?:Q|Question|Que|Ans|Answer)"
    r"\s*\.?\s*(?:No\.?\s*)?"
    r"(\d{1,2})"
    r"\s*[.):\-]?\s*(.*)$",
    re.IGNORECASE
)


# Detect subparts: (a), (b), (i), (ii), a), b)
SUBPART_PATTERN = re.compile(
    r"^\s*(?:\(([a-z]|[ivxlcdm]+)\)|([a-z])\))\s*(.*)$",
    re.IGNORECASE
)


def structure_answers(text: str) -> dict:
    """
    Organize handwritten answer sheet OCR text.

    Features:
    - Multiple answer heading formats
    - Question-wise answer separation
    - Subpart detection
    - Multi-line answer handling
    - Duplicate question detection
    - Duplicate subpart detection
    - Empty answer detection
    - Empty subpart detection
    - Question number gap detection
    - Manual review flagging
    """

    # Handle empty input
    if not text or not text.strip():
        return {
            "status": "no_text",
            "total_questions": 0,
            "questions": [],
            "duplicate_question_numbers": [],
            "missing_question_numbers": [],
            "review_required": True
        }

    questions = []
    question_number_counts = {}

    current_question = None
    current_subpart = None

    for line in text.splitlines():

        line = line.strip()

        if not line:
            continue

        # Detect supported answer headings
        header_match = ANSWER_HEADER_PATTERN.match(line)

        if header_match:

            question_number = header_match.group(1)
            remaining_text = header_match.group(2).strip()

            question_key = f"Q{int(question_number)}"

            question_number_counts[question_key] = (
                question_number_counts.get(question_key, 0) + 1
            )

            current_question = {
                "question_number": question_key,
                "occurrence": question_number_counts[question_key],
                "answer_text": remaining_text,
                "subparts": [],
                "duplicate_subparts": [],
                "review_required": False,
                "review_reasons": []
            }

            questions.append(current_question)

            current_subpart = None
            continue

        # Ignore text before the first recognized heading
        if current_question is None:
            continue

        # Detect subparts
        subpart_match = SUBPART_PATTERN.match(line)

        if subpart_match:

            subpart_label = (
                subpart_match.group(1)
                or subpart_match.group(2)
            ).lower()

            subpart_content = subpart_match.group(3).strip()

            current_subpart = {
                "subpart": subpart_label,
                "answer_text": subpart_content,
                "review_required": False,
                "review_reasons": []
            }

            current_question["subparts"].append(current_subpart)
            continue

        # Append continuation text
        if current_subpart is not None:

            current_subpart["answer_text"] += "\n" + line

        else:

            current_question["answer_text"] += "\n" + line

    # Clean extracted text
    for question in questions:

        question["answer_text"] = question["answer_text"].strip()

        for subpart in question["subparts"]:

            subpart["answer_text"] = (
                subpart["answer_text"].strip()
            )

    # Detect duplicate subpart labels
    for question in questions:

        subpart_counts = {}

        for subpart in question["subparts"]:

            label = subpart["subpart"]

            subpart_counts[label] = (
                subpart_counts.get(label, 0) + 1
            )

        duplicate_labels = [
            label
            for label, count in subpart_counts.items()
            if count > 1
        ]

        question["duplicate_subparts"] = duplicate_labels

        for subpart in question["subparts"]:

            if subpart["subpart"] in duplicate_labels:

                subpart["review_required"] = True

                subpart["review_reasons"].append(
                    "duplicate_subpart_label"
                )

                question["review_required"] = True

        if duplicate_labels:

            question["review_reasons"].append(
                "duplicate_subpart_label"
            )

    # Identify duplicate question numbers
    duplicate_question_numbers = [
        number
        for number, count in question_number_counts.items()
        if count > 1
    ]

    # Detect empty answers and empty subparts
    for question in questions:

        has_answer = bool(question["answer_text"])

        has_subpart_answer = any(
            bool(subpart["answer_text"])
            for subpart in question["subparts"]
        )

        question["answer_status"] = (
            "present"
            if has_answer or has_subpart_answer
            else "empty"
        )

        if not has_answer and not has_subpart_answer:

            question["review_required"] = True

            question["review_reasons"].append(
                "empty_answer"
            )

        for subpart in question["subparts"]:

            if not subpart["answer_text"]:

                subpart["review_required"] = True

                subpart["review_reasons"].append(
                    "empty_subpart_answer"
                )

                question["review_required"] = True

                question["review_reasons"].append(
                    "empty_subpart_answer"
                )

    # Flag duplicate question occurrences
    for question in questions:

        if question["question_number"] in duplicate_question_numbers:

            question["review_required"] = True

            question["review_reasons"].append(
                "duplicate_question_number"
            )

    # Detect gaps in question numbering
    question_numbers = sorted(
        {
            int(question["question_number"][1:])
            for question in questions
        }
    )

    missing_question_numbers = []

    if len(question_numbers) >= 2:

        for number in range(
            question_numbers[0] + 1,
            question_numbers[-1]
        ):

            if number not in question_numbers:

                missing_question_numbers.append(
                    f"Q{number}"
                )

    # Overall review status
    overall_review_required = (
        not questions
        or bool(missing_question_numbers)
        or any(
            question["review_required"]
            for question in questions
        )
    )

    return {
        "status": (
            "success"
            if questions
            else "no_questions_detected"
        ),
        "total_questions": len(questions),
        "questions": questions,
        "duplicate_question_numbers": duplicate_question_numbers,
        "missing_question_numbers": missing_question_numbers,
        "review_required": overall_review_required
    }