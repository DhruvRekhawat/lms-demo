#!/usr/bin/env python3
"""Writes bkt_vectors.json: answer sequences and the mastery expected after each answer.

The numbers are computed here, independently of the Kotlin engine and the TypeScript server,
straight from the rules in CLAUDE.md and the parameters in bkt_params.json. Both the engine's
tests and the server's tests replay these sequences and must reach the same values.
"""
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
P = json.loads((HERE / "bkt_params.json").read_text())


def guess(item_type, correct, hints):
    base = P["pGuessMcq"] if item_type == "mcq" else P["pGuessNumeric"]
    return max(base, P["pGuessAfterHint"]) if correct and hints > 0 else base


def update(p, correct, item_type, hints):
    g, s, t = guess(item_type, correct, hints), P["pSlip"], P["pTransit"]
    known = p * (1 - s) if correct else p * s
    unknown = (1 - p) * g if correct else (1 - p) * (1 - g)
    total = known + unknown
    post = p if total == 0 else known / total
    return post + (1 - post) * t


CASES = {
    "mcq right then wrong": [("mcq", True, 0), ("mcq", False, 0)],
    "numeric wrong (demo step 5)": [("numeric", False, 0)],
    "numeric wrong, then right after one hint": [("numeric", False, 0), ("numeric", True, 1)],
    "mcq right after hints is weaker": [("mcq", True, 2), ("mcq", True, 0)],
    "wrong after a hint uses the normal guess": [("mcq", False, 3)],
    "five mcq right": [("mcq", True, 0)] * 5,
    "mixed": [("mcq", False, 0), ("numeric", True, 0), ("mcq", True, 1), ("numeric", False, 2), ("mcq", True, 0)],
}

vectors = []
for name, steps in CASES.items():
    p, expected = P["pInit"], []
    for item_type, correct, hints in steps:
        p = update(p, correct, item_type, hints)
        expected.append(round(p, 12))
    vectors.append({
        "name": name,
        "answers": [{"itemType": t, "correct": c, "hintsUsed": h} for t, c, h in steps],
        "expected": expected,
    })

text = json.dumps({"tolerance": 1e-9, "vectors": vectors}, indent=2, ensure_ascii=False) + "\n"
out = HERE / "bkt_vectors.json"
if "--check" in sys.argv:
    if not out.exists() or out.read_text() != text:
        sys.exit("bkt_vectors.json is out of date: run python3 content/make_bkt_vectors.py")
    print(f"bkt_vectors.json ok: {len(vectors)} vectors")
else:
    out.write_text(text)
    print(f"wrote {len(vectors)} vectors to bkt_vectors.json")
