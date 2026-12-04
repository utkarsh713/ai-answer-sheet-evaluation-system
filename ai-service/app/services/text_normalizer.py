from html.parser import HTMLParser


class OCRHTMLParser(HTMLParser):

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.parts = []

    def handle_starttag(self, tag, attrs):

        if tag in {"br", "p", "div", "h1", "h2", "h3"}:
            self.parts.append("\n")

    def handle_endtag(self, tag):

        if tag in {"td", "th"}:
            self.parts.append(" | ")

        elif tag == "tr":
            self.parts.append("\n")

        elif tag in {"p", "div", "h1", "h2", "h3"}:
            self.parts.append("\n")

    def handle_data(self, data):
        self.parts.append(data)


def normalize_ocr_text(text: str) -> str:
    """
    Convert OCR HTML output into readable plain text.
    Preserve table cells, line breaks and mathematical text.
    """

    if not text:
        return ""

    parser = OCRHTMLParser()
    parser.feed(text)
    parser.close()

    result = "".join(parser.parts)

    lines = []

    for line in result.splitlines():

        line = " ".join(line.split())

        # Remove trailing table separator.
        line = line.rstrip(" |")

        if line:
            lines.append(line)

    return "\n".join(lines)