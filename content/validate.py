"""Checks content/items.json against the brief. Run: python3 content/validate.py"""

import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).parent
BENGALI = re.compile(r"[ঀ-৿]")
LANGS = ("bn", "en")
errors = []


def check(cond, msg):
    if not cond:
        errors.append(msg)


def bilingual(value, where, allow_empty=False):
    if not isinstance(value, dict) or set(value) != set(LANGS):
        errors.append(f"{where}: needs exactly bn and en")
        return
    for lang in LANGS:
        text = value[lang]
        if isinstance(text, list):
            for i, t in enumerate(text):
                bilingual_text(t, lang, f"{where}.{lang}[{i}]")
        else:
            if allow_empty and text == "":
                continue
            bilingual_text(text, lang, f"{where}.{lang}")


def bilingual_text(text, lang, where):
    check(isinstance(text, str) and text.strip(), f"{where}: empty")
    # Bengali strings should use Bengali script unless they are pure maths, e.g. "√২" or "(৪, ৩)".
    if lang == "en" and isinstance(text, str):
        check(not BENGALI.search(text), f"{where}: Bengali script in English text")


content = json.loads((HERE / "items.json").read_text(encoding="utf-8"))
topics = [t["id"] for t in content["topics"]]
for t in content["topics"]:
    bilingual(t["name"], f"topic {t['id']}.name")
for key, outcome in content["outcomes"].items():
    bilingual(outcome, f"outcome {key}")

items = content["items"]
check(len(items) == 20, f"expected 20 items, found {len(items)}")
check(len(topics) == 4, f"expected 4 topics, found {len(topics)}")
ids = [i["id"] for i in items]
check(len(ids) == len(set(ids)), "item ids must be unique")

REQUIRED = {"id", "topic", "outcome", "difficulty", "type", "stem", "options", "answer", "solution", "bn_checked"}
for item in items:
    where = f"item {item.get('id')}"
    missing = REQUIRED - set(item)
    check(not missing, f"{where}: missing {sorted(missing)}")
    if missing:
        continue
    check(item["topic"] in topics, f"{where}: unknown topic {item['topic']}")
    check(item["outcome"] in content["outcomes"], f"{where}: unknown outcome {item['outcome']}")
    check(isinstance(item["difficulty"], (int, float)) and -2 <= item["difficulty"] <= 2, f"{where}: difficulty outside -2..2")
    check(isinstance(item["bn_checked"], bool), f"{where}: bn_checked must be true or false")
    bilingual(item["stem"], f"{where}.stem")
    bilingual(item["solution"], f"{where}.solution")
    check(BENGALI.search(item["stem"]["bn"]), f"{where}.stem.bn: no Bengali script")
    if item["type"] == "mcq":
        opts = item["options"]
        bilingual(opts, f"{where}.options")
        check(len(opts["en"]) == len(opts["bn"]) >= 2, f"{where}: bn and en need the same number of options (at least 2)")
        check(isinstance(item["answer"], int) and 0 <= item["answer"] < len(opts["en"]), f"{where}: answer must be an option index")
        check(len(set(opts["en"])) == len(opts["en"]), f"{where}: duplicate options")
    elif item["type"] == "numeric":
        check(item["options"] == {"bn": [], "en": []}, f"{where}: numeric items have empty options")
        check(isinstance(item["answer"], (int, float)) and not isinstance(item["answer"], bool), f"{where}: answer must be a number")
    else:
        errors.append(f"{where}: type must be mcq or numeric")
    if "hints" in item:
        check(len(item["hints"]) == 3, f"{where}: a hint ladder has exactly 3 steps")
        for n, hint in enumerate(item["hints"]):
            bilingual(hint, f"{where}.hints[{n}]")

per_topic = {t: sum(1 for i in items if i["topic"] == t) for t in topics}
check(all(n == 5 for n in per_topic.values()), f"expected 5 items per topic, found {per_topic}")
with_hints = [i["id"] for i in items if "hints" in i]
check(len(with_hints) == 3, f"expected 3 items with hints, found {with_hints}")

# items.json is generated: it must match build_items.py.
sys.path.insert(0, str(HERE))
import build_items  # noqa: E402

check(build_items.CONTENT == content, "items.json is out of date: run python3 content/build_items.py")

unchecked = sum(1 for i in items if not i["bn_checked"])
if errors:
    print("content check FAILED:")
    for e in errors:
        print("  -", e)
    sys.exit(1)
print(f"content ok: {len(items)} items, {len(topics)} topics, hints on {', '.join(with_hints)}; "
      f"{unchecked} items await a Bengali check")
