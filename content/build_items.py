"""Source for content/items.json.

Edit the items here, then run `python3 content/build_items.py` to rewrite items.json.
Every Bengali string is a draft until a native Bengali reader has checked it: set
"bn_checked" to True on an item only after that check.
"""

import json
from pathlib import Path

TOPICS = [
    {"id": "linear_equations", "name": {"en": "Linear equations in one variable", "bn": "একচলবিশিষ্ট রৈখিক সমীকরণ"}},
    {"id": "polynomials", "name": {"en": "Polynomials", "bn": "বহুপদী সংখ্যামালা"}},
    {"id": "coordinate_geometry", "name": {"en": "Coordinate geometry basics", "bn": "স্থানাঙ্ক জ্যামিতির প্রাথমিক ধারণা"}},
    {"id": "number_systems", "name": {"en": "Number systems", "bn": "সংখ্যা পদ্ধতি"}},
]

OUTCOMES = {
    "LE1": {"en": "Solve a linear equation in one variable", "bn": "একচলবিশিষ্ট রৈখিক সমীকরণের সমাধান করা"},
    "LE2": {"en": "Solve an equation with brackets or fractions", "bn": "বন্ধনী বা ভগ্নাংশযুক্ত সমীকরণের সমাধান করা"},
    "PO1": {"en": "Identify the degree of a polynomial", "bn": "বহুপদী সংখ্যামালার মাত্রা নির্ণয় করা"},
    "PO2": {"en": "Evaluate a polynomial and find its zeros", "bn": "বহুপদী সংখ্যামালার মান ও শূন্য নির্ণয় করা"},
    "PO3": {"en": "Apply the remainder and factor theorems", "bn": "ভাগশেষ উপপাদ্য ও উৎপাদক উপপাদ্য প্রয়োগ করা"},
    "CG1": {"en": "Locate points and quadrants on the Cartesian plane", "bn": "কার্তেসীয় তলে বিন্দু ও পাদ চিহ্নিত করা"},
    "CG2": {"en": "Use the coordinates of a point", "bn": "বিন্দুর স্থানাঙ্ক ব্যবহার করা"},
    "NS1": {"en": "Tell rational from irrational numbers", "bn": "মূলদ ও অমূলদ সংখ্যা চেনা"},
    "NS2": {"en": "Apply the laws of exponents", "bn": "সূচকের নিয়ম প্রয়োগ করা"},
    "NS3": {"en": "Write recurring decimals as fractions and rationalise denominators", "bn": "আবৃত্ত দশমিককে ভগ্নাংশে প্রকাশ করা ও হরের মূলদকরণ করা"},
}

NO_OPTIONS = {"en": [], "bn": []}


def mcq(id, topic, outcome, difficulty, stem, options, answer, solution, hints=None):
    return _item(id, topic, outcome, difficulty, "mcq", stem, options, answer, solution, hints)


def numeric(id, topic, outcome, difficulty, stem, answer, solution, hints=None):
    return _item(id, topic, outcome, difficulty, "numeric", stem, NO_OPTIONS, answer, solution, hints)


def _item(id, topic, outcome, difficulty, type, stem, options, answer, solution, hints):
    item = {
        "id": id,
        "topic": topic,
        "outcome": outcome,
        "difficulty": difficulty,
        "type": type,
        "stem": stem,
        "options": options,
        "answer": answer,
        "solution": solution,
    }
    if hints:
        item["hints"] = hints
    item["bn_checked"] = False
    return item


ITEMS = [
    # Linear equations in one variable
    mcq("le-01", "linear_equations", "LE1", -2,
        {"en": "Solve: x + 7 = 12", "bn": "সমাধান করো: x + ৭ = ১২"},
        {"en": ["x = 5", "x = 19", "x = 7", "x = −5"], "bn": ["x = ৫", "x = ১৯", "x = ৭", "x = −৫"]},
        0,
        {"en": "Subtract 7 from both sides: x = 12 − 7 = 5.",
         "bn": "উভয় পক্ষ থেকে ৭ বিয়োগ করো: x = ১২ − ৭ = ৫।"}),
    numeric("le-02", "linear_equations", "LE1", -1,
            {"en": "Solve 3x = 21. Enter the value of x.", "bn": "৩x = ২১ সমীকরণটির সমাধান করো। x-এর মান লেখো।"},
            7,
            {"en": "Divide both sides by 3: x = 21 ÷ 3 = 7.",
             "bn": "উভয় পক্ষকে ৩ দিয়ে ভাগ করো: x = ২১ ÷ ৩ = ৭।"}),
    numeric("le-03", "linear_equations", "LE1", 0,
            {"en": "Solve 2x + 5 = 17. Enter the value of x.", "bn": "২x + ৫ = ১৭ সমীকরণটির সমাধান করো। x-এর মান লেখো।"},
            6,
            {"en": "Subtract 5 from both sides: 2x = 12. Divide both sides by 2: x = 6.",
             "bn": "উভয় পক্ষ থেকে ৫ বিয়োগ করো: ২x = ১২। উভয় পক্ষকে ২ দিয়ে ভাগ করো: x = ৬।"},
            hints=[
                {"en": "Look again: which number is added to 2x? What would undo that first?",
                 "bn": "আবার দেখো: ২x-এর সঙ্গে কোন সংখ্যা যোগ করা আছে? প্রথমে কী করলে সেটি সরে যাবে?"},
                {"en": "Whatever you do to one side of an equation, do the same to the other side. Undo addition first, then multiplication.",
                 "bn": "সমীকরণের এক পক্ষে যা করবে, অন্য পক্ষেও ঠিক তাই করবে। আগে যোগের বিপরীত, তারপর গুণের বিপরীত ক্রিয়া করো।"},
                {"en": "Subtract 5 from both sides: 2x = 17 − 5 = 12. Now divide both sides by 2.",
                 "bn": "উভয় পক্ষ থেকে ৫ বিয়োগ করো: ২x = ১৭ − ৫ = ১২। এবার উভয় পক্ষকে ২ দিয়ে ভাগ করো।"},
            ]),
    mcq("le-04", "linear_equations", "LE2", 1,
        {"en": "Solve: 5(x − 2) = 3x + 4", "bn": "সমাধান করো: ৫(x − ২) = ৩x + ৪"},
        {"en": ["x = 3", "x = 7", "x = 1", "x = −3"], "bn": ["x = ৩", "x = ৭", "x = ১", "x = −৩"]},
        1,
        {"en": "Expand: 5x − 10 = 3x + 4. Collect terms: 2x = 14, so x = 7.",
         "bn": "বন্ধনী খোলো: ৫x − ১০ = ৩x + ৪। পদগুলি সাজাও: ২x = ১৪, তাই x = ৭।"}),
    numeric("le-05", "linear_equations", "LE2", 2,
            {"en": "Solve x/3 + x/4 = 14. Enter the value of x.", "bn": "x/৩ + x/৪ = ১৪ সমীকরণটির সমাধান করো। x-এর মান লেখো।"},
            24,
            {"en": "Multiply both sides by 12: 4x + 3x = 168, so 7x = 168 and x = 24.",
             "bn": "উভয় পক্ষকে ১২ দিয়ে গুণ করো: ৪x + ৩x = ১৬৮, তাই ৭x = ১৬৮ এবং x = ২৪।"}),

    # Polynomials
    mcq("po-01", "polynomials", "PO1", -2,
        {"en": "What is the degree of the polynomial 4x³ − 2x + 1?", "bn": "৪x³ − ২x + ১ বহুপদী সংখ্যামালাটির মাত্রা কত?"},
        {"en": ["1", "2", "3", "4"], "bn": ["১", "২", "৩", "৪"]},
        2,
        {"en": "The degree is the highest power of x. Here it is x³, so the degree is 3.",
         "bn": "x-এর সর্বোচ্চ ঘাতই মাত্রা। এখানে সর্বোচ্চ ঘাত x³, তাই মাত্রা ৩।"}),
    numeric("po-02", "polynomials", "PO2", -1,
            {"en": "If p(x) = x² − 3x + 2, find p(4).", "bn": "p(x) = x² − ৩x + ২ হলে, p(৪)-এর মান নির্ণয় করো।"},
            6,
            {"en": "p(4) = 4² − 3 × 4 + 2 = 16 − 12 + 2 = 6.",
             "bn": "p(৪) = ৪² − ৩ × ৪ + ২ = ১৬ − ১২ + ২ = ৬।"}),
    mcq("po-03", "polynomials", "PO2", 0,
        {"en": "Which of these is a zero of p(x) = x² − 5x + 6?", "bn": "নীচের কোনটি p(x) = x² − ৫x + ৬-এর একটি শূন্য?"},
        {"en": ["1", "2", "5", "6"], "bn": ["১", "২", "৫", "৬"]},
        1,
        {"en": "p(2) = 4 − 10 + 6 = 0, so 2 is a zero. (3 is the other zero.)",
         "bn": "p(২) = ৪ − ১০ + ৬ = ০, তাই ২ একটি শূন্য। (অন্য শূন্যটি ৩।)"},
        hints=[
            {"en": "Did you put each option into p(x)? A zero is not where x = 0.",
             "bn": "প্রতিটি বিকল্প কি p(x)-এ বসিয়ে দেখেছ? শূন্য মানে x = ০ নয়।"},
            {"en": "A number a is a zero of p(x) when p(a) = 0.",
             "bn": "p(a) = ০ হলে a সংখ্যাটিকে p(x)-এর একটি শূন্য বলা হয়।"},
            {"en": "Try x = 2: p(2) = 2² − 5 × 2 + 6. Work it out.",
             "bn": "x = ২ বসিয়ে দেখো: p(২) = ২² − ৫ × ২ + ৬। হিসাবটি করো।"},
        ]),
    numeric("po-04", "polynomials", "PO3", 1,
            {"en": "Find the remainder when x³ + 2x² − x + 3 is divided by x − 1.",
             "bn": "x³ + ২x² − x + ৩-কে x − ১ দিয়ে ভাগ করলে ভাগশেষ কত হবে?"},
            5,
            {"en": "By the remainder theorem the remainder is p(1) = 1 + 2 − 1 + 3 = 5.",
             "bn": "ভাগশেষ উপপাদ্য অনুযায়ী ভাগশেষ = p(১) = ১ + ২ − ১ + ৩ = ৫।"}),
    mcq("po-05", "polynomials", "PO3", 2,
        {"en": "If x − 2 is a factor of x² + kx − 6, what is k?", "bn": "x − ২ যদি x² + kx − ৬-এর একটি উৎপাদক হয়, তবে k-এর মান কত?"},
        {"en": ["−1", "1", "2", "3"], "bn": ["−১", "১", "২", "৩"]},
        1,
        {"en": "By the factor theorem p(2) = 0: 4 + 2k − 6 = 0, so 2k = 2 and k = 1.",
         "bn": "উৎপাদক উপপাদ্য অনুযায়ী p(২) = ০: ৪ + ২k − ৬ = ০, তাই ২k = ২ এবং k = ১।"}),

    # Coordinate geometry basics
    mcq("cg-01", "coordinate_geometry", "CG1", -2,
        {"en": "Where does the point (0, 5) lie?", "bn": "(০, ৫) বিন্দুটি কোথায় অবস্থিত?"},
        {"en": ["On the x-axis", "On the y-axis", "In quadrant I", "In quadrant II"],
         "bn": ["x-অক্ষের উপর", "y-অক্ষের উপর", "প্রথম পাদে", "দ্বিতীয় পাদে"]},
        1,
        {"en": "Its x-coordinate is 0, so the point lies on the y-axis.",
         "bn": "বিন্দুটির x-স্থানাঙ্ক ০, তাই এটি y-অক্ষের উপর অবস্থিত।"}),
    mcq("cg-02", "coordinate_geometry", "CG1", -1,
        {"en": "In which quadrant does the point (−3, 4) lie?", "bn": "(−৩, ৪) বিন্দুটি কোন পাদে অবস্থিত?"},
        {"en": ["Quadrant I", "Quadrant II", "Quadrant III", "Quadrant IV"],
         "bn": ["প্রথম পাদ", "দ্বিতীয় পাদ", "তৃতীয় পাদ", "চতুর্থ পাদ"]},
        1,
        {"en": "x is negative and y is positive, so the point is in quadrant II.",
         "bn": "x ঋণাত্মক এবং y ধনাত্মক, তাই বিন্দুটি দ্বিতীয় পাদে অবস্থিত।"}),
    mcq("cg-03", "coordinate_geometry", "CG2", 0,
        {"en": "What is the abscissa (x-coordinate) of the point (−6, 2)?", "bn": "(−৬, ২) বিন্দুটির ভুজ (x-স্থানাঙ্ক) কত?"},
        {"en": ["2", "−6", "6", "−2"], "bn": ["২", "−৬", "৬", "−২"]},
        1,
        {"en": "The abscissa is the first coordinate, so it is −6.",
         "bn": "ভুজ হলো প্রথম স্থানাঙ্ক, তাই এটি −৬।"}),
    numeric("cg-04", "coordinate_geometry", "CG2", 1,
            {"en": "How many units is the point (−7, 3) from the y-axis?", "bn": "(−৭, ৩) বিন্দুটি y-অক্ষ থেকে কত একক দূরে অবস্থিত?"},
            7,
            {"en": "The distance from the y-axis is |x| = |−7| = 7 units.",
             "bn": "y-অক্ষ থেকে দূরত্ব = |x| = |−৭| = ৭ একক।"},
            hints=[
                {"en": "Distance from the y-axis is measured left or right. Which coordinate tells you that?",
                 "bn": "y-অক্ষ থেকে দূরত্ব মাপা হয় বাঁদিকে বা ডানদিকে। কোন স্থানাঙ্কটি সেটি বলে দেয়?"},
                {"en": "The distance of (x, y) from the y-axis is |x|, and from the x-axis it is |y|. A distance is never negative.",
                 "bn": "(x, y) বিন্দুর y-অক্ষ থেকে দূরত্ব |x| এবং x-অক্ষ থেকে দূরত্ব |y|। দূরত্ব কখনও ঋণাত্মক হয় না।"},
                {"en": "Here x = −7. Take its absolute value: |−7|.",
                 "bn": "এখানে x = −৭। এর পরমমান নাও: |−৭|।"},
            ]),
    mcq("cg-05", "coordinate_geometry", "CG2", 2,
        {"en": "What is the mirror image of the point (4, −3) in the x-axis?", "bn": "x-অক্ষের সাপেক্ষে (৪, −৩) বিন্দুটির প্রতিবিম্ব কোনটি?"},
        {"en": ["(4, 3)", "(−4, −3)", "(−4, 3)", "(3, −4)"], "bn": ["(৪, ৩)", "(−৪, −৩)", "(−৪, ৩)", "(৩, −৪)"]},
        0,
        {"en": "Reflecting in the x-axis keeps x and changes the sign of y: (4, 3).",
         "bn": "x-অক্ষের সাপেক্ষে প্রতিফলনে x একই থাকে এবং y-এর চিহ্ন বদলে যায়: (৪, ৩)।"}),

    # Number systems
    mcq("ns-01", "number_systems", "NS1", -2,
        {"en": "Which of these numbers is irrational?", "bn": "নীচের কোন সংখ্যাটি অমূলদ?"},
        {"en": ["1/2", "0.75", "√2", "√9"], "bn": ["১/২", "০.৭৫", "√২", "√৯"]},
        2,
        {"en": "√2 cannot be written as p/q with integers p and q. √9 = 3 is rational.",
         "bn": "√২-কে p/q আকারে (p, q পূর্ণসংখ্যা) প্রকাশ করা যায় না। √৯ = ৩ একটি মূলদ সংখ্যা।"}),
    numeric("ns-02", "number_systems", "NS2", -1,
            {"en": "Find the value of 2³ × 2².", "bn": "২³ × ২²-এর মান নির্ণয় করো।"},
            32,
            {"en": "Add the exponents: 2³ × 2² = 2⁵ = 32.",
             "bn": "সূচকগুলি যোগ করো: ২³ × ২² = ২⁵ = ৩২।"}),
    mcq("ns-03", "number_systems", "NS3", 0,
        {"en": "Write 0.333… (3 recurring) in the form p/q.", "bn": "০.৩৩৩… (৩ আবৃত্ত) সংখ্যাটিকে p/q আকারে প্রকাশ করো।"},
        {"en": ["3/10", "1/3", "33/100", "1/33"], "bn": ["৩/১০", "১/৩", "৩৩/১০০", "১/৩৩"]},
        1,
        {"en": "Let x = 0.333…. Then 10x = 3.333…, so 9x = 3 and x = 1/3.",
         "bn": "ধরো x = ০.৩৩৩…। তাহলে ১০x = ৩.৩৩৩…, তাই ৯x = ৩ এবং x = ১/৩।"}),
    numeric("ns-04", "number_systems", "NS2", 1,
            {"en": "Find the value of 8^(2/3).", "bn": "৮^(২/৩)-এর মান নির্ণয় করো।"},
            4,
            {"en": "8^(1/3) = 2, so 8^(2/3) = 2² = 4.",
             "bn": "৮^(১/৩) = ২, তাই ৮^(২/৩) = ২² = ৪।"}),
    mcq("ns-05", "number_systems", "NS3", 2,
        {"en": "Rationalise the denominator of 1/(√2 + 1).", "bn": "১/(√২ + ১)-এর হরের মূলদকরণ করো।"},
        {"en": ["√2 + 1", "√2 − 1", "1 − √2", "(√2 − 1)/3"], "bn": ["√২ + ১", "√২ − ১", "১ − √২", "(√২ − ১)/৩"]},
        1,
        {"en": "Multiply top and bottom by √2 − 1: (√2 − 1)/(2 − 1) = √2 − 1.",
         "bn": "লব ও হরকে √২ − ১ দিয়ে গুণ করো: (√২ − ১)/(২ − ১) = √২ − ১।"}),
]

CONTENT = {
    "version": 1,
    "sample": True,
    "subject": {"en": "Mathematics, Class IX", "bn": "গণিত, নবম শ্রেণি"},
    "note": "Sample content drafted for the Practice Pal demo. Bengali strings marked bn_checked=false await a native reader's check.",
    "topics": TOPICS,
    "outcomes": OUTCOMES,
    "items": ITEMS,
}

if __name__ == "__main__":
    out = Path(__file__).with_name("items.json")
    out.write_text(json.dumps(CONTENT, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {len(ITEMS)} items to {out}")
