"""Prints the student QR sign-in cards: two cards on one A4 page.

    pip install -r content/requirements.txt
    python3 content/cards.py                 # writes content/cards/student-cards.pdf
    python3 content/cards.py --token-only    # prints the tokens, for testing

Each QR holds a signed token (see CardToken.kt): PP1.<payload>.<signature>, where the payload is
"studentId\\nclassId\\ndisplayName" and the signature is HMAC-SHA256 with the demo card key. The
key comes from PRACTICEPAL_CARDKEY or android/demo-secrets.properties, which the first Android
build generates. Cards printed with one key only work with an app built with the same key.
"""

import argparse
import base64
import hashlib
import hmac
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SECRETS = ROOT / "android" / "demo-secrets.properties"

# Sample roster for the demo. Names are invented.
STUDENTS = [
    {"id": "S-001", "class": "IX-A", "name": "Ananya"},
    {"id": "S-002", "class": "IX-A", "name": "Rahul"},
]


def b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def sign(student_id: str, class_id: str, name: str, key: bytes) -> str:
    for field in (student_id, class_id, name):
        if "\n" in field:
            raise ValueError("fields cannot contain newlines")
    payload = b64url(f"{student_id}\n{class_id}\n{name}".encode("utf-8"))
    signed = f"PP1.{payload}"
    signature = hmac.new(key, signed.encode("ascii"), hashlib.sha256).digest()
    return f"{signed}.{b64url(signature)}"


def card_key() -> bytes:
    hex_key = os.environ.get("PRACTICEPAL_CARDKEY")
    if not hex_key and SECRETS.exists():
        for line in SECRETS.read_text().splitlines():
            if line.startswith("cardKey="):
                hex_key = line.split("=", 1)[1].strip()
    if not hex_key:
        sys.exit(f"No card key: build the app once (it creates {SECRETS}) or set PRACTICEPAL_CARDKEY.")
    return bytes.fromhex(hex_key)


def write_pdf(path: Path, key: bytes) -> None:
    import qrcode
    from reportlab.lib.colors import HexColor
    from reportlab.lib.pagesizes import A4
    from reportlab.lib.units import mm
    from reportlab.lib.utils import ImageReader
    from reportlab.pdfgen import canvas

    path.parent.mkdir(parents=True, exist_ok=True)
    page_w, page_h = A4
    card_w, card_h = 150 * mm, 110 * mm
    c = canvas.Canvas(str(path), pagesize=A4)
    c.setTitle("Practice Pal student cards (sample)")
    for n, student in enumerate(STUDENTS[:2]):
        x = (page_w - card_w) / 2
        y = page_h - 25 * mm - (n + 1) * card_h - n * 15 * mm
        c.setStrokeColor(HexColor("#1F5F8B"))
        c.setLineWidth(1.5)
        c.roundRect(x, y, card_w, card_h, 6 * mm)
        # Sample content strip
        c.setFillColor(HexColor("#FFE08A"))
        c.rect(x + 1, y + card_h - 10 * mm, card_w - 2, 9 * mm, stroke=0, fill=1)
        c.setFillColor(HexColor("#4A3B00"))
        c.setFont("Helvetica-Bold", 10)
        c.drawCentredString(x + card_w / 2, y + card_h - 7 * mm, "Sample content")
        # Text
        c.setFillColor(HexColor("#1F5F8B"))
        c.setFont("Helvetica-Bold", 20)
        c.drawString(x + 10 * mm, y + card_h - 25 * mm, "Practice Pal")
        c.setFillColor(HexColor("#1D232A"))
        c.setFont("Helvetica-Bold", 26)
        c.drawString(x + 10 * mm, y + card_h - 45 * mm, student["name"])
        c.setFont("Helvetica", 13)
        c.drawString(x + 10 * mm, y + card_h - 55 * mm, f"Class {student['class']}")
        c.drawString(x + 10 * mm, y + card_h - 63 * mm, f"ID {student['id']}")
        c.setFont("Helvetica", 11)
        c.setFillColor(HexColor("#5B6670"))
        c.drawString(x + 10 * mm, y + 7 * mm, "Scan this card on a class phone to sign in.")
        # QR code
        token = sign(student["id"], student["class"], student["name"], key)
        qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, border=2, box_size=10)
        qr.add_data(token)
        qr.make(fit=True)
        image = qr.make_image(fill_color="black", back_color="white").get_image()
        size = 70 * mm
        c.drawImage(ImageReader(image), x + card_w - size - 8 * mm, y + 15 * mm, size, size)
    c.showPage()
    c.save()


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", type=Path, default=ROOT / "content" / "cards" / "student-cards.pdf")
    parser.add_argument("--token-only", action="store_true", help="print the tokens instead of writing the PDF")
    args = parser.parse_args()
    key = card_key()
    if args.token_only:
        for s in STUDENTS:
            print(s["id"], sign(s["id"], s["class"], s["name"], key))
        return
    write_pdf(args.out, key)
    print(f"wrote {args.out}")


if __name__ == "__main__":
    main()
