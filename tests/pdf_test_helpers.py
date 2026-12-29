"""Read direct-length FPDF streams for offline ASCII text assertions.

This is a narrow test helper, not a general PDF parser. FPDF emits direct
/Length values; use them to preserve arbitrary bytes in compressed streams.
"""
import re
import zlib


_OBJECT = re.compile(rb"(?m)^\d+[ \t]+\d+[ \t]+obj[ \t]*\r?\n")
_BOUNDARY = re.compile(rb"(?m)^(?:stream(?:\r\n|\n|\r)|endobj\b)")
_LENGTH = re.compile(rb"/Length\s+(\d+)\b(?!\s+\d+\s+R)")
_FILTER = re.compile(rb"/Filter\s*(?:\[\s*)?/([A-Za-z0-9]+)")
_END_STREAM = re.compile(rb"(?:\r\n|\n|\r)?endstream\b")


def extract_pdf_text(pdf_bytes: bytes) -> str:
    """Inspect ASCII PDF content; never interpret damaged zlib bytes as text."""
    chunks = []
    pos = 0
    while obj := _OBJECT.search(pdf_bytes, pos):
        boundary = _BOUNDARY.search(pdf_bytes, obj.end())
        if boundary is None:
            raise ValueError("Unterminated PDF object")
        pos = boundary.end()
        if boundary.group().startswith(b"endobj"):
            continue

        header = pdf_bytes[obj.end():boundary.start()]
        length = _LENGTH.search(header)
        if length is None:
            raise ValueError("Expected a direct PDF stream length")
        end = pos + int(length.group(1))
        raw = pdf_bytes[pos:end]
        end_marker = _END_STREAM.match(pdf_bytes, end)
        if end_marker is None:
            raise ValueError("PDF stream does not match its declared length")
        pos = end_marker.end()

        stream_filter = _FILTER.search(header)
        if stream_filter is not None:
            if stream_filter.group(1) != b"FlateDecode":
                # e.g. embedded JPEG; not a text/content stream.
                continue
            decoder = zlib.decompressobj()
            data = decoder.decompress(raw) + decoder.flush()
            if not decoder.eof or decoder.unused_data or decoder.unconsumed_tail:
                raise ValueError("Invalid FlateDecode stream")
        else:
            data = raw
        chunks.append(data.decode("latin-1"))
    return "\n".join(chunks)
