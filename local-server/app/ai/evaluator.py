"""Pronunciation estimate: aligns the recognised words with the target phrase.
Recognition is not a complete accent measure (blueprint 8.3) – results are labelled as estimates."""
from __future__ import annotations

import re
from difflib import SequenceMatcher


def _words(s: str) -> list[str]:
    return re.findall(r"[a-z0-9']+", s.lower())


def evaluate(target: str, transcript: str) -> dict:
    t_words = _words(target)
    h_words = _words(transcript)
    original = re.findall(r"[A-Za-z0-9']+", target)
    statuses = ["missing"] * len(t_words)
    sm = SequenceMatcher(a=t_words, b=h_words, autojunk=False)
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == "equal":
            for i in range(i1, i2):
                statuses[i] = "ok"
        elif tag == "replace":
            for k, i in enumerate(range(i1, i2)):
                j = j1 + k
                if j < j2 and SequenceMatcher(a=t_words[i], b=h_words[j]).ratio() >= 0.6:
                    statuses[i] = "unclear"
    if not t_words:
        return {"score": 0, "words": [], "feedback": "No target phrase."}
    points = sum(1.0 if s == "ok" else 0.5 if s == "unclear" else 0 for s in statuses)
    extra = max(0, len(h_words) - len(t_words))
    score = int(round(100 * points / len(t_words))) - min(15, extra * 3)
    score = max(0, min(100, score))
    weak = [original[i] if i < len(original) else t_words[i] for i, s in enumerate(statuses) if s != "ok"]
    if score >= 90:
        feedback = "Very clear – every word was recognised."
    elif weak:
        feedback = "Practise these words slowly: " + ", ".join(weak[:5]) + "."
    else:
        feedback = "Good. Try to speak a little more steadily."
    return {
        "score": score,
        "words": [{"word": original[i] if i < len(original) else w, "status": s} for i, (w, s) in enumerate(zip(t_words, statuses))],
        "feedback": feedback,
    }
