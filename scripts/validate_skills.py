#!/usr/bin/env python3
"""Validate the MonoUI agent skills ecosystem using only Python 3 stdlib."""

from __future__ import annotations

import json
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.parse
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SKILLS_DIR = ROOT / ".agents" / "skills"

CUSTOM_SKILLS = (
    "monoui-zero-bloat-java",
    "android-monet-oem-compat",
    "play-store-zero-priv-security",
    "android-bitmap-wallpaper",
    "adversarial-android-review",
)

KEBAB_RE = re.compile(r"^[a-z0-9]+(-[a-z0-9]+)*$")
PATH_TOKEN_RE = re.compile(
    r"(?<![A-Za-z0-9_.-])(?:references|scripts|app|\.agents)/[A-Za-z0-9_./-]+"
)
MD_LINK_RE = re.compile(r"\]\(([^)\s]+)(?:\s+[\"'][^\"']*[\"'])?\)")
URL_RE = re.compile(r"(?:https?://|mailto:)[^\s`'\"<>)]+")
PLACEHOLDER_RE = re.compile(r"\b(TODO|FIXME|TBD)\b")
ANGLE_RE = re.compile(r"<[^>\n]+>")

ROUTING_CASES = [
    (
        "Add B&W wallpaper converter for gallery photos",
        {"android-bitmap-wallpaper", "monoui-zero-bloat-java"},
        "all",
    ),
    (
        "Render live wallpaper color seeds with WallpaperColors hints",
        {"android-bitmap-wallpaper"},
        "all",
    ),
    (
        "Implement off-main icon grayscale renderer with LruCache and no recycle crash",
        {"android-bitmap-wallpaper", "monoui-zero-bloat-java"},
        "all",
    ),
    (
        "Build B&W home launcher with Text Only icons and favorites",
        {"monoui-zero-bloat-java"},
        "all",
    ),
    (
        "Audit Play Store zero-privilege permissions and UPI safety",
        {"play-store-zero-priv-security"},
        "all",
    ),
    (
        "Inspect merged APK permissions for extra INTERNET permission",
        {"play-store-zero-priv-security"},
        "all",
    ),
    (
        "Support Android 12 accent_color and Samsung One UI",
        {"android-monet-oem-compat"},
        "all",
    ),
    (
        "Fix MainActivity rotation crash when applying Monet theme",
        {"monoui-zero-bloat-java", "android-monet-oem-compat"},
        "all",
    ),
    (
        "Check if APK size, AAB, or dependencies regressed",
        {"monoui-zero-bloat-java"},
        "all",
    ),
    (
        "Run hostile pre-release review before tagging v2.0.0",
        {"adversarial-android-review"},
        "all",
    ),
    (
        "Test foldable layout on API 36 emulator via ADB",
        {"injecting-input-and-state", "android-emulator-skill"},
        "any",
    ),
    (
        "Decode 108MP photo without OOM or HARDWARE bitmap crash",
        {"android-bitmap-wallpaper"},
        "all",
    ),
    (
        "Add a Material3 Compose bottom sheet",
        {"monoui-zero-bloat-java"},
        "all",
    ),
    (
        "Tune Rec.601 ColorMatrix luminance recipe for gallery decode",
        {"android-bitmap-wallpaper"},
        "all",
    ),
    (
        "Load external icon pack appfilter with Icon Pack Studio",
        {"android-bitmap-wallpaper"},
        "all",
    ),
    (
        "Knockout flood-fill frameless icon transparency",
        {"android-bitmap-wallpaper"},
        "all",
    ),
    (
        "Smart Launcher 6 replica snap pages categories",
        {"monoui-zero-bloat-java"},
        "all",
    ),
    (
        "PIN hidden apps salted SHA-256 backoff",
        {"play-store-zero-priv-security"},
        "all",
    ),
    (
        "Built-in offline calculator evaluator for search",
        {"monoui-zero-bloat-java"},
        "all",
    ),
]

NEGATIVE_ROUTING_CASES = [
    (
        "Edit MonoUI Java source",
        "monoui-zero-bloat-java",
        {"android-cli"},
    ),
    (
        "Audit Play Store merged permissions without Shizuku",
        "play-store-zero-priv-security",
        {"monoui-zero-bloat-java"},
    ),
    (
        "Fix Samsung One UI color overlay quirk",
        "android-monet-oem-compat",
        {"monoui-zero-bloat-java"},
    ),
]

EXCLUSION_RE = re.compile(r"\bdo\s+not\s+use\b", re.IGNORECASE)

PLAIN_LEADING_INDICATORS = set("[{*&!|>'\"%@`#-?:,]}")

STOPWORDS = set(
    """
    android app apps use using add new when test run fix or the and for with
    without monoui skill task tasks files file code check support via before
    tagging why did return but change changes do not this that project feature
    features all
    a an to in on of is it if be by as at from into over under only also any
    each every your you its are was were has have had will can could should
    would may might must then than them they their there here which while
    where what how who whom whose been being one didn dont does doesn isn aren
    wasn weren won cant couldnt shouldnt wouldnt
    """.split()
)


class Report:
    def __init__(self) -> None:
        self.passed = 0
        self.failed = 0

    def category(self, title: str) -> None:
        print(f"\n== {title} ==")

    def ok(self, label: str, detail: str = "") -> None:
        self.passed += 1
        suffix = f": {detail}" if detail else ""
        print(f"PASS {label}{suffix}")

    def fail(self, label: str, detail: str = "") -> None:
        self.failed += 1
        suffix = f": {detail}" if detail else ""
        print(f"FAIL {label}{suffix}")


def read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def double_quote_closed(value: str) -> bool:
    if not value.startswith('"'):
        return False
    body = value[1:]
    escaped = False
    for index, ch in enumerate(body):
        if escaped:
            escaped = False
            continue
        if ch == "\\":
            escaped = True
            continue
        if ch == '"':
            return index == len(body) - 1
    return False


def single_quote_closed(value: str) -> bool:
    if not value.startswith("'"):
        return False
    body = value[1:]
    i = 0
    while i < len(body):
        if body[i] == "'":
            if i + 1 < len(body) and body[i + 1] == "'":
                i += 2
                continue
            return i == len(body) - 1
        i += 1
    return False


def leading_indent_has_tab(line: str) -> bool:
    stripped = line.lstrip(" \t")
    prefix = line[: len(line) - len(stripped)]
    return "\t" in prefix


def parse_frontmatter(text: str):
    lines = text.splitlines()
    if not lines or lines[0].rstrip() != "---":
        return None, "missing opening --- line at file start"
    closing = None
    for idx in range(1, len(lines)):
        if lines[idx].rstrip() == "---":
            closing = idx
            break
    if closing is None:
        return None, "missing closing --- line"
    block = lines[1:closing]
    data = {}
    i = 0
    while i < len(block):
        line = block[i]
        line_no = i + 2
        if line.strip() == "" or line.lstrip().startswith("#"):
            i += 1
            continue
        match = re.match(r"^([A-Za-z0-9_-]+):(.*)$", line)
        if not match:
            return None, f"unparseable frontmatter line {line_no}"
        key = match.group(1)
        if key in data:
            return None, f"duplicate frontmatter key {key!r} on line {line_no}"
        after = match.group(2)
        if after == "":
            rest = ""
        elif after.startswith(" "):
            rest = after.strip()
        else:
            return None, (
                f"mapping value for key {key!r} on line {line_no} "
                "must be separated from ':' by a space"
            )
        i += 1
        if rest.startswith(">") or rest.startswith("|"):
            style = rest[0]
            chomp = rest[1:].strip()
            if chomp not in ("", "-", "+"):
                return None, f"unsupported block scalar indicator on line {line_no}"
            block_lines = []
            while i < len(block):
                candidate = block[i]
                if candidate.startswith(" ") or candidate.startswith("\t") or candidate.strip() == "":
                    if leading_indent_has_tab(candidate):
                        return None, (
                            f"tab indentation in block scalar for key {key!r} "
                            f"on line {i + 2}"
                        )
                    block_lines.append(candidate)
                    i += 1
                else:
                    break
            indents = [
                len(item) - len(item.lstrip(" "))
                for item in block_lines
                if item.strip() != ""
            ]
            indent = min(indents) if indents else 0
            stripped = [
                item[indent:] if len(item) >= indent else ""
                for item in block_lines
            ]
            if style == ">":
                parts = []
                buffer = []
                for item in stripped:
                    if item.strip() == "":
                        if buffer:
                            parts.append(" ".join(piece.strip() for piece in buffer))
                            buffer = []
                        parts.append("")
                    else:
                        buffer.append(item)
                if buffer:
                    parts.append(" ".join(piece.strip() for piece in buffer))
                value = "\n".join(parts)
            else:
                value = "\n".join(stripped)
            if chomp == "+":
                pass
            elif chomp == "-":
                value = value.rstrip("\n")
            else:
                value = value.rstrip("\n")
            data[key] = value.strip() if style == ">" else value.rstrip("\n").strip("\n")
            continue
        if rest.startswith('"'):
            collected = rest
            while not double_quote_closed(collected) and i < len(block):
                if leading_indent_has_tab(block[i]):
                    return None, (
                        f"tab indentation in double-quoted continuation for key {key!r} "
                        f"on line {i + 2}"
                    )
                collected += " " + block[i].strip()
                i += 1
            if not double_quote_closed(collected):
                return None, f"unclosed double-quoted value for key {key!r} on line {line_no}"
            try:
                value = json.loads(collected)
            except Exception as exc:
                return None, f"invalid double-quoted value for key {key!r} on line {line_no}: {exc}"
            if not isinstance(value, str):
                return None, f"double-quoted value for key {key!r} must be a string on line {line_no}"
            data[key] = value.strip()
            continue
        if rest.startswith("'"):
            collected = rest
            while not single_quote_closed(collected) and i < len(block):
                if leading_indent_has_tab(block[i]):
                    return None, (
                        f"tab indentation in single-quoted continuation for key {key!r} "
                        f"on line {i + 2}"
                    )
                collected += " " + block[i].strip()
                i += 1
            if not single_quote_closed(collected):
                return None, f"unclosed single-quoted value for key {key!r} on line {line_no}"
            inner = collected[1:-1]
            data[key] = inner.replace("''", "'").strip()
            continue
        if "\t" in after:
            return None, (
                f"plain scalar for key {key!r} on line {line_no} "
                "must not contain tabs"
            )
        collected = rest
        while i < len(block):
            candidate = block[i]
            if candidate.strip() == "" or not (
                candidate.startswith(" ") or candidate.startswith("\t")
            ):
                break
            if leading_indent_has_tab(candidate):
                return None, (
                    f"tab indentation in plain scalar continuation for key {key!r} "
                    f"on line {i + 2}"
                )
            if "\t" in candidate:
                return None, (
                    f"plain scalar for key {key!r} on line {line_no} "
                    "must not contain tabs"
                )
            collected += " " + candidate.strip()
            i += 1
        value = collected.strip()
        if "\t" in value:
            return None, (
                f"plain scalar for key {key!r} on line {line_no} "
                "must not contain tabs"
            )
        if value and value[0] in PLAIN_LEADING_INDICATORS:
            return None, (
                f"plain scalar for key {key!r} on line {line_no} "
                f"must not start with YAML indicator {value[0]!r}"
            )
        if ": " in value or value.endswith(":"):
            return None, (
                f"plain scalar for key {key!r} on line {line_no} "
                "must not contain ': ' or end with ':'"
            )
        if re.search(r"(?:^|\s)#", value):
            return None, (
                f"plain scalar for key {key!r} on line {line_no} "
                "must not contain comment markers"
            )
        data[key] = value
    return data, None


def markdown_link_resolves(target: str, skill_dir: Path) -> bool:
    target = target.strip()
    if not target:
        return True
    lowered = target.lower()
    if lowered.startswith(("http://", "https://", "mailto:", "#")):
        return True
    target = target.split("#", 1)[0]
    if not target:
        return True
    decoded = urllib.parse.unquote(target)
    if decoded.startswith("/"):
        candidates = [ROOT / decoded.lstrip("/")]
    else:
        candidates = [skill_dir / decoded, ROOT / decoded]
    return any(candidate.exists() for candidate in candidates)


def path_token_resolves(token: str, skill_dir: Path) -> bool:
    if token.startswith(("references/", "scripts/")):
        candidates = [skill_dir / token, ROOT / token]
    elif token.startswith(("app/", ".agents/")):
        candidates = [ROOT / token]
    else:
        return True
    return any(candidate.exists() for candidate in candidates)


def tokenize(text: str):
    normalized = text.lower().replace("'", " ").replace("\u2019", " ")
    tokens = re.findall(r"[a-z0-9]+", normalized)
    return [token for token in tokens if len(token) >= 3 and token not in STOPWORDS]


def prompt_token_matches(prompt_token: str, description_tokens) -> bool:
    for desc_token in description_tokens:
        if prompt_token == desc_token:
            return True
        if (
            len(prompt_token) >= 4
            and len(desc_token) >= 4
            and prompt_token[:4] == desc_token[:4]
        ):
            return True
    return False


def positive_description(description: str) -> str:
    match = EXCLUSION_RE.search(description)
    if match:
        return description[:match.start()]
    return description


def score_skill(prompt: str, description: str) -> int:
    prompt_tokens = tokenize(prompt)
    description_tokens = tokenize(positive_description(description))
    return sum(
        1
        for prompt_token in prompt_tokens
        if prompt_token_matches(prompt_token, description_tokens)
    )


def extract_java_float_matrix(text: str, name: str):
    pattern = re.compile(
        r"private\s+static\s+final\s+float\s*\[\s*\]\s+"
        + re.escape(name)
        + r"\s*=\s*\{(.*?)\};",
        re.DOTALL,
    )
    match = pattern.search(text)
    if not match:
        return None, f"missing float[] {name} array"
    tokens = re.findall(r"-?\d+(?:\.\d+)?[fF]", match.group(1))
    values = [float(token[:-1]) for token in tokens]
    if len(values) != 20:
        return None, f"{name} has {len(values)} floats, expected 20"
    return values, None


def color_matrix_problems(matrix_text: str, rubric_text: str):
    problems = []
    weights = (0.299, 0.587, 0.114)
    if abs(sum(weights) - 1.0) > 1e-9:
        problems.append("Rec.601 weights do not sum to 1.000")
    if not re.search(
        r"L\s*=\s*0\.299\s*\*\s*R\s*\+\s*0\.587\s*\*\s*G\s*\+\s*0\.114\s*\*\s*B",
        matrix_text,
    ):
        problems.append("reference missing Rec.601 formula L = 0.299*R + 0.587*G + 0.114*B")
    expected = {
        "TRUE_GRAYSCALE": (1.0, 0.0),
        "NOIR_HIGH_CONTRAST": (1.5, -76.5),
        "OLED_DIMMED": (0.75, 0.0),
        "SOFT_MATTE": (0.8, 20.4),
    }
    for name, (gain, offset) in expected.items():
        values, error = extract_java_float_matrix(matrix_text, name)
        if error:
            problems.append(error)
            continue
        expected_row = [gain * weight for weight in weights] + [0.0, offset]
        for row_index in range(3):
            actual_row = values[row_index * 5:(row_index + 1) * 5]
            if any(abs(a - b) > 1e-6 for a, b in zip(actual_row, expected_row)):
                problems.append(
                    f"{name} row {row_index} is {actual_row}, expected {expected_row}"
                )
        expected_alpha = [0.0, 0.0, 0.0, 1.0, 0.0]
        actual_alpha = values[15:20]
        if any(abs(a - b) > 1e-6 for a, b in zip(actual_alpha, expected_alpha)):
            problems.append(f"{name} alpha row is {actual_alpha}, expected {expected_alpha}")
        if abs(values[4] - offset) > 1e-6:
            problems.append(f"{name} offset is {values[4]}, expected {offset}")
    if "0..255" not in matrix_text or "normalized" not in matrix_text.lower():
        problems.append(
            "color-matrix reference must distinguish normalized formulas from 0..255 matrix units"
        )
    if "-76.5" not in rubric_text or "20.4" not in rubric_text:
        problems.append("review rubric must use matrix-unit offsets -76.5 and 20.4")
    if re.search(r"offset\s+-?0?\.30\b", rubric_text) or re.search(
        r"offset\s+0?\.08\b", rubric_text
    ):
        problems.append("review rubric still lists normalized-unit offsets")
    return problems


def mutability_problems(skill_text: str, matrix_text: str, rubric_text: str):
    problems = []
    for label, text in (
        ("android-bitmap-wallpaper/SKILL.md", skill_text),
        ("color-matrix-math.md", matrix_text),
        ("review-rubric.md", rubric_text),
    ):
        if "setMutableRequired(true)" not in text:
            problems.append(f"{label} must require setMutableRequired(true)")
    if (
        "ALLOCATOR_SOFTWARE" not in skill_text
        or "setTargetSampleSize" not in skill_text
    ):
        problems.append(
            "SKILL.md must mention ALLOCATOR_SOFTWARE and setTargetSampleSize with mutability"
        )
    return problems


def run_mutability_contract(report: Report) -> None:
    report.category("Bitmap mutability contract")
    skill_path = SKILLS_DIR / "android-bitmap-wallpaper" / "SKILL.md"
    matrix_path = (
        SKILLS_DIR / "android-bitmap-wallpaper" / "references" / "color-matrix-math.md"
    )
    rubric_path = (
        SKILLS_DIR / "adversarial-android-review" / "references" / "review-rubric.md"
    )
    try:
        skill_text = read_text(skill_path)
        matrix_text = read_text(matrix_path)
        rubric_text = read_text(rubric_path)
    except OSError as exc:
        report.fail("bitmap mutability contract", f"read error: {exc}")
        return
    problems = mutability_problems(skill_text, matrix_text, rubric_text)
    if problems:
        for problem in problems:
            report.fail("bitmap mutability contract", problem)
    else:
        report.ok(
            "bitmap mutability contract",
            "setMutableRequired(true) documented in SKILL, reference, and rubric",
        )
    bad_skill = skill_text.replace("setMutableRequired(true)", "")
    bad_problems = mutability_problems(bad_skill, matrix_text, rubric_text)
    if bad_problems:
        report.ok(
            "bitmap mutability negative proof",
            "missing setMutableRequired(true) rejected",
        )
    else:
        report.fail(
            "bitmap mutability negative proof",
            "missing setMutableRequired(true) was not rejected",
        )


def run_validator_self_tests(report: Report) -> None:
    report.category("Validator self-tests")

    def expect_rejected(label: str, text: str, fragment: str) -> None:
        data, error = parse_frontmatter(text)
        if data is None and error and fragment in error.lower():
            report.ok(label, error)
        else:
            report.fail(
                label,
                f"expected rejection containing {fragment!r}, got data={data!r} error={error!r}",
            )

    def expect_description(label: str, text: str, expected: str) -> None:
        data, error = parse_frontmatter(text)
        if data is not None and error is None and data.get("description") == expected:
            report.ok(label, repr(expected))
        else:
            report.fail(
                label,
                f"expected description {expected!r}, got data={data!r} error={error!r}",
            )

    expect_rejected(
        "self-test unclosed double quote rejected",
        '---\nname: demo\ndescription: "unterminated\n---\nbody\n',
        "unclosed double",
    )
    expect_rejected(
        "self-test unclosed single quote rejected",
        "---\nname: demo\ndescription: 'unterminated\n---\nbody\n",
        "unclosed single",
    )
    expect_rejected(
        "self-test duplicate key rejected",
        '---\nname: demo\ndescription: "first"\ndescription: "second"\n---\nbody\n',
        "duplicate",
    )
    expect_rejected(
        "self-test invalid double-quoted escape rejected",
        '---\nname: demo\ndescription: "bad \\q escape"\n---\nbody\n',
        "invalid double",
    )
    expect_description(
        "self-test folded description accepted",
        "---\nname: demo\ndescription: >\n  folded line one\n  folded line two\n---\nbody\n",
        "folded line one folded line two",
    )
    expect_rejected(
        "self-test plain colon-space rejected",
        "---\nname: demo\ndescription: Use tool: value\n---\nbody\n",
        "plain scalar",
    )
    expect_rejected(
        "self-test plain trailing colon rejected",
        "---\nname: demo\ndescription: Ends with colon:\n---\nbody\n",
        "plain scalar",
    )
    expect_rejected(
        "self-test tab block scalar rejected",
        "---\nname: demo\ndescription: >\n\tindented tab line\n---\nbody\n",
        "tab indentation",
    )
    expect_rejected(
        "self-test tab plain continuation rejected",
        "---\nname: demo\ndescription: plain first\n\tcontinued line\n---\nbody\n",
        "tab indentation",
    )
    expect_rejected(
        "self-test mapping colon without space rejected",
        "---\nname:demo\ndescription: plain\n---\nbody\n",
        "separated",
    )
    for label, value in [
        ("unclosed flow sequence", "[unclosed"),
        ("alias", "*alias"),
        ("reserved @", "@reserved"),
        ("reserved percent", "%TAG"),
        ("leading comment", "# comment"),
        ("inline tab", "foo\tbar"),
        ("whitespace comment", "value # comment"),
    ]:
        expect_rejected(
            f"self-test plain {label} rejected",
            f"---\nname: demo\ndescription: {value}\n---\nbody\n",
            "plain scalar",
        )
    for indicator in ["- item", "? key", ": value", ", item", "] item", "} item", "&anchor", "!tag", "{flow}", "`tick"]:
        expect_rejected(
            f"self-test plain indicator {indicator[0]!r} rejected",
            f"---\nname: demo\ndescription: {indicator}\n---\nbody\n",
            "plain scalar",
        )
    expect_rejected(
        "self-test plain continuation inline tab rejected",
        "---\nname: demo\ndescription: plain\n  foo\tbar\n---\nbody\n",
        "must not contain tabs",
    )
    expect_description(
        "self-test plain description accepted",
        "---\nname: demo\ndescription: Plain description text\n---\nbody\n",
        "Plain description text",
    )
    expect_description(
        "self-test double-quoted description accepted",
        '---\nname: demo\ndescription: "Quoted description"\n---\nbody\n',
        "Quoted description",
    )
    expect_description(
        "self-test quoted colon-space accepted",
        '---\nname: demo\ndescription: "Use tool: value"\n---\nbody\n',
        "Use tool: value",
    )
    expect_description(
        "self-test block scalar colon-space accepted",
        "---\nname: demo\ndescription: |\n  Keep: value\n---\nbody\n",
        "Keep: value",
    )


def run_color_matrix_contract(report: Report) -> None:
    report.category("ColorMatrix contract")
    matrix_path = SKILLS_DIR / "android-bitmap-wallpaper" / "references" / "color-matrix-math.md"
    rubric_path = SKILLS_DIR / "adversarial-android-review" / "references" / "review-rubric.md"
    try:
        matrix_text = read_text(matrix_path)
    except OSError as exc:
        report.fail("color matrix reference readable", str(exc))
        return
    try:
        rubric_text = read_text(rubric_path)
    except OSError as exc:
        report.fail("review rubric readable", str(exc))
        return
    problems = color_matrix_problems(matrix_text, rubric_text)
    if problems:
        for problem in problems:
            report.fail("color matrix contract", problem)
    else:
        report.ok(
            "color matrix contract",
            "4x5 arrays, Rec.601 weights, alpha rows, and 0..255 offsets verified",
        )
    bad_matrix = matrix_text.replace("-76.5f", "-0.30f").replace("20.4f", "0.08f")
    if bad_matrix == matrix_text:
        report.fail(
            "color matrix negative proof",
            "could not construct normalized-unit offset fixture from reference",
        )
    else:
        bad_problems = color_matrix_problems(bad_matrix, rubric_text)
        if bad_problems:
            report.ok(
                "color matrix negative proof",
                "normalized-unit NOIR/SOFT offsets rejected",
            )
        else:
            report.fail(
                "color matrix negative proof",
                "normalized-unit NOIR/SOFT offsets were not rejected",
            )


EMULATOR_CLI_EXPECTED = {
    "app_launcher.py": [
        "--launch",
        "--activity",
        "--terminate",
        "--install",
        "--uninstall",
        "--list",
        "--state",
        "--serial",
    ],
    "build_and_test.py": ["--task", "--test", "--clean", "--verbose"],
    "log_monitor.py": [
        "--package",
        "--tag",
        "--priority",
        "--grep",
        "--clear",
        "--serial",
    ],
    "screen_mapper.py": ["--verbose", "--json", "--serial"],
    "navigator.py": [
        "--find-text",
        "--find-id",
        "--find-class",
        "--index",
        "--tap",
        "--enter-text",
        "--tap-at",
        "--serial",
    ],
    "gesture.py": ["--swipe", "--scroll", "--duration", "--serial"],
    "keyboard.py": ["--key", "--text", "--serial"],
    "emulator_manage.py": ["--list", "--boot", "--shutdown"],
}

EMULATOR_CLI_REMOVED = {
    "app_launcher.py": ["--json"],
    "build_and_test.py": ["--json"],
    "log_monitor.py": ["--duration", "--json"],
    "navigator.py": ["--find-type", "--json"],
    "gesture.py": ["--json"],
    "keyboard.py": ["--json"],
    "emulator_manage.py": ["--json"],
}


def script_env() -> dict:
    env = os.environ.copy()
    env["PYTHONDONTWRITEBYTECODE"] = "1"
    return env


def find_jdk17_home():
    candidates = [
        Path.home() / ".local" / "opt" / "jdk17",
        Path("/usr/lib/jvm/java-17-openjdk"),
        Path("/usr/lib/jvm/java-17-openjdk-amd64"),
        Path("/usr/lib/jvm/temurin-17-jdk-amd64"),
    ]
    for candidate in candidates:
        if (candidate / "bin" / "java").is_file() and (
            candidate / "bin" / "javac"
        ).is_file():
            return candidate
    return None


def run_emulator_cli_contract(report: Report, help_outputs: dict) -> None:
    report.category("Emulator CLI contract")
    for name, expected_flags in EMULATOR_CLI_EXPECTED.items():
        script = SKILLS_DIR / "android-emulator-skill" / "scripts" / name
        help_text = help_outputs.get(name)
        if help_text is None:
            report.fail(
                f"cli options {name}",
                "--help output unavailable (script import or CLI failed)",
            )
            continue
        missing = [flag for flag in expected_flags if flag not in help_text]
        if missing:
            report.fail(
                f"cli options {name}",
                "missing from --help: " + ", ".join(missing),
            )
        else:
            report.ok(
                f"cli options {name}",
                f"documented options present: {', '.join(expected_flags)}",
            )
    for name, removed_flags in EMULATOR_CLI_REMOVED.items():
        script = SKILLS_DIR / "android-emulator-skill" / "scripts" / name
        help_text = help_outputs.get(name, "")
        for flag in removed_flags:
            if flag in help_text:
                report.fail(
                    f"cli dead flag removed {name} {flag}",
                    "flag still appears in --help",
                )
                continue
            try:
                proc = subprocess.run(
                    [sys.executable, "-B", str(script), flag],
                    capture_output=True,
                    text=True,
                    timeout=20,
                    env=script_env(),
                    cwd=str(script.parent),
                    check=False,
                )
            except subprocess.TimeoutExpired:
                report.fail(f"cli dead flag removed {name} {flag}", "invocation timed out")
                continue
            if proc.returncode != 0:
                report.ok(
                    f"cli dead flag removed {name} {flag}",
                    f"rejected with exit {proc.returncode}",
                )
            else:
                report.fail(
                    f"cli dead flag removed {name} {flag}",
                    "unsupported flag was accepted",
                )
    try:
        emulator_skill_text = read_text(
            SKILLS_DIR / "android-emulator-skill" / "SKILL.md"
        )
    except OSError as exc:
        report.fail("emulator SKILL table readable", str(exc))
        return
    if "--find-type" in emulator_skill_text:
        report.fail("emulator SKILL table truthful", "contains unsupported --find-type")
    else:
        report.ok("emulator SKILL table truthful", "no unsupported --find-type")
    documented_rows = 0
    for line in emulator_skill_text.splitlines():
        match = re.match(r"\|\s*`scripts/([A-Za-z0-9_]+\.py)`\s*\|", line)
        if not match:
            continue
        documented_rows += 1
        name = match.group(1)
        flags = sorted(set(re.findall(r"`(--[a-z0-9-]+)`", line)))
        help_text = help_outputs.get(name, "")
        unsupported = [flag for flag in flags if flag not in help_text]
        if unsupported:
            report.fail(
                f"emulator SKILL table flags {name}",
                "documented but unsupported: " + ", ".join(unsupported),
            )
        else:
            report.ok(
                f"emulator SKILL table flags {name}",
                f"documented flags supported: {', '.join(flags) or 'none'}",
            )
    if documented_rows == 0:
        report.fail("emulator SKILL table rows", "no documented script rows found")
    for name in ("build_and_test.py", "emulator_manage.py"):
        if "--serial" in help_outputs.get(name, ""):
            report.fail(
                f"cli serial unsupported {name}",
                "--serial unexpectedly appears in --help",
            )
        else:
            report.ok(
                f"cli serial unsupported {name}",
                "--serial absent from --help",
            )
    try:
        health_help = subprocess.run(
            [
                "bash",
                str(
                    SKILLS_DIR
                    / "android-emulator-skill"
                    / "scripts"
                    / "emu_health_check.sh"
                ),
                "--help",
            ],
            capture_output=True,
            text=True,
            timeout=20,
            env=script_env(),
            check=False,
        )
    except Exception as exc:
        report.fail("cli serial unsupported emu_health_check.sh", f"harness error: {exc}")
    else:
        if health_help.returncode == 0 and "--serial" not in health_help.stdout:
            report.ok(
                "cli serial unsupported emu_health_check.sh",
                "--serial absent from --help",
            )
        else:
            report.fail(
                "cli serial unsupported emu_health_check.sh",
                f"exit {health_help.returncode} or --serial advertised",
            )


def stale_docs_guard_problems(skills_dir: Path, root: Path):
    guarded_docs = [
        skills_dir / "adversarial-android-review" / "references" / "review-rubric.md",
        skills_dir / "monoui-zero-bloat-java" / "references" / "forbidden-deps.md",
    ]
    issues = []
    guarded_text = {}
    for path in guarded_docs:
        try:
            guarded_text[path] = read_text(path)
        except OSError as exc:
            try:
                label = path.relative_to(root)
            except ValueError:
                label = path
            issues.append(f"missing/unreadable required doc {label}: {exc}")
    for path, text in guarded_text.items():
        try:
            label = path.relative_to(root)
        except ValueError:
            label = path
        lowered = text.lower()
        if "320000" not in text:
            issues.append(f"{label}: missing 320000 byte ceiling baseline")
        if "zero runtime dependencies" not in lowered:
            issues.append(f"{label}: missing zero runtime dependencies baseline")
    stale_regexes = [
        re.compile(r"\blive v1\.2\.0\b", re.IGNORECASE),
        re.compile(r"^# MonoUI v1\.2\.0\b", re.IGNORECASE | re.MULTILINE),
        re.compile(r"\bMonoUI v1\.2\.0\b", re.IGNORECASE),
        re.compile(r"Runtime dependencies are frozen to exactly", re.IGNORECASE),
        re.compile(r"runtime dependencies[^\n]{0,80}dev\.rikka\.shizuku", re.IGNORECASE),
        re.compile(r"dev\.rikka\.shizuku:(?:api|provider):13\.1\.5", re.IGNORECASE),
        re.compile(r"\bfour managed color keys\b", re.IGNORECASE),
        re.compile(r"\bthree (?:managed )?color keys\b", re.IGNORECASE),
        re.compile(r"\bremoves? the three\b", re.IGNORECASE),
        re.compile(r"backup_moto_theme\.txt|backup_theme\.txt", re.IGNORECASE),
        re.compile(r"never executes the restore", re.IGNORECASE),
        re.compile(r"current hardening gap", re.IGNORECASE),
        re.compile(r"planned v1\.2\.0[^\n]*not present", re.IGNORECASE),
        re.compile(r"\bThemeJsonMerger\b"),
        re.compile(r"\bTileService\b"),
        re.compile(r"\bShizukuGranter\b|\bShizukuGrantService\b"),
        re.compile(
            r"\b(?:live|restored|intact|keeps?|restores?|handles?|binds?)\b"
            r"[^\n]{0,40}\bShizukuGrant\b",
            re.IGNORECASE,
        ),
        re.compile(
            r"\bShizukuGrant\b[^\n]{0,50}"
            r"\b(?:live|restored|intact|remains?|handles?|binds?)\b",
            re.IGNORECASE,
        ),
        re.compile(r"\b200000\b|\b200,000\b|\b200 KB\b|\b200KB\b", re.IGNORECASE),
        re.compile(r"\b102\b[^\n]{0,30}\b(?:unit )?tests?\b", re.IGNORECASE),
        re.compile(r"moe\.shizuku\.privileged\.api", re.IGNORECASE),
        re.compile(r"\bShizuku IPC\b", re.IGNORECASE),
        re.compile(r"\bShizuku AIDL\b", re.IGNORECASE),
        re.compile(r"\bShizuku UserService\b", re.IGNORECASE),
        re.compile(r"\bGrant via Shizuku\b", re.IGNORECASE),
        re.compile(r"\bvia Shizuku\b", re.IGNORECASE),
        re.compile(r"\bprefer the on-device Shizuku\b", re.IGNORECASE),
        re.compile(r"\bShizuku plus ADB\b", re.IGNORECASE),
        re.compile(r"\bShizuku works\b", re.IGNORECASE),
        re.compile(r"\bShizuku stopped\b", re.IGNORECASE),
        re.compile(r"\buses\b[^\n]{0,12}\bShizuku\b", re.IGNORECASE),
        re.compile(r"\binstall\b[^\n]{0,12}\bShizuku\b", re.IGNORECASE),
        re.compile(r"\bOpen Shizuku\b", re.IGNORECASE),
        re.compile(
            r"\bWRITE_SECURE_SETTINGS\b[^\n]{0,80}"
            r"\b(?:is a protected permission|granted by|granted only|"
            r"writes the|writes|revokes|revoke)\b",
            re.IGNORECASE,
        ),
        re.compile(
            r"\b(?:requests?|grants?|revokes?|needs?)\b[^\n]{0,50}"
            r"\bWRITE_SECURE_SETTINGS\b",
            re.IGNORECASE,
        ),
        re.compile(r"\buniform\s+local\s+grayscale\s+icons\b", re.IGNORECASE),
        re.compile(r"\bfavorites?\s+cap(?:\s+of)?\s+6\b", re.IGNORECASE),
        re.compile(r"\bsearchable\s+drawer\b", re.IGNORECASE),
        re.compile(r"\bMONO_DARK\b", re.IGNORECASE),
        re.compile(r"\bMONO_NOIR\b", re.IGNORECASE),
        re.compile(r"\bLight\s+Mono\b"),
        re.compile(r"\bDark\s+Plate\b"),
        re.compile(r"\bNoir\s+Contrast\b"),
        re.compile(
            r"\bTier\s*3\b(?:(?!\bTier\s*2\b)[\s\S]){0,400}?\bSRC_IN\b",
            re.IGNORECASE,
        ),
        re.compile(
            r"\bcorners?\s+(?:are\s+|is\s+)?(?:already\s+)?transparent\b",
            re.IGNORECASE,
        ),
        re.compile(
            r"\btransparent\s+corners\b[^.\n]{0,60}?\b(?:confidence\s*0|"
            r"zero\s+confidence|return\w*\s+(?:0|zero|\{0,\s*0,\s*0,\s*0\}))\b",
            re.IGNORECASE,
        ),
    ]
    scan_paths = sorted(skills_dir.rglob("*.md")) + [
        root / "README.md",
        root / "AGENTS.md",
    ]
    for path in scan_paths:
        try:
            text = read_text(path)
        except OSError as exc:
            try:
                label = path.relative_to(root)
            except ValueError:
                label = path
            issues.append(f"missing/unreadable contract doc {label}: {exc}")
            continue
        for regex in stale_regexes:
            if regex.search(text):
                try:
                    label = path.relative_to(root)
                except ValueError:
                    label = path
                issues.append(f"{label}: {regex.pattern}")
    return issues


README_UNINSTALL_FORBIDDEN_PATTERNS = [
    re.compile(r"\buninstall\w*\b[^.\n]{0,80}\blong[- ]press\b", re.IGNORECASE),
    re.compile(r"\buninstall\w*\b[^.\n]{0,80}\bapp info\b", re.IGNORECASE),
    re.compile(
        r"\blong[- ]press\b[^.\n]{0,80}\bapp info\b[^.\n]{0,80}"
        r"\b(?:uninstall\w*|remove)\b",
        re.IGNORECASE,
    ),
    re.compile(
        r"\bapp info\b[^.\n]{0,80}\b(?:uninstall\w*|remove)\b[^.\n]{0,50}\bmonoui\b"
        r"|\bmonoui\b[^.\n]{0,70}\bapp info\b[^.\n]{0,80}\b(?:uninstall\w*|remove)\b",
        re.IGNORECASE,
    ),
    re.compile(
        r"\bmonoui\b[^.\n]{0,50}\b(?:appears|shows up|is listed|is visible|is shown)\b"
        r"[^.\n]{0,40}\b(?:in|inside)\b[^.\n]{0,30}\b(?:its own|own|the same)\b"
        r"[^.\n]{0,25}\b(?:launcher )?(?:catalog|app drawer|drawer)\b",
        re.IGNORECASE,
    ),
    re.compile(
        r"\b(?:uninstall\w*|remove)\b[^.\n]{0,50}\b(?:from|via|through)\b"
        r"[^.\n]{0,25}\b(?:app drawer|launcher app row|app row|app info)\b",
        re.IGNORECASE,
    ),
]


def readme_uninstall_contract_problems(text: str):
    normalized = " ".join(text.lower().replace("\u2192", "->").split())
    issues = []
    if not re.search(r"\bsettings\s*->\s*apps\b", normalized):
        issues.append("README must document uninstall via Android Settings -> Apps")
    if "uninstall" not in normalized:
        issues.append("README must include uninstall guidance")
    if not re.search(
        r"\bexcludes itself from (?:its )?(?:launcher |app )?catalog\b",
        normalized,
    ):
        issues.append(
            "README must state MonoUI excludes itself from its launcher catalog"
        )
    for pattern in README_UNINSTALL_FORBIDDEN_PATTERNS:
        if pattern.search(normalized):
            issues.append(
                "README obsolete/untrue uninstall claim matched: " + pattern.pattern
            )
    return issues


def run_documentation_contracts(report: Report) -> None:
    report.category("Documentation contracts")
    try:
        emulator_skill_text = read_text(
            SKILLS_DIR / "android-emulator-skill" / "SKILL.md"
        )
    except OSError as exc:
        report.fail("emulator SKILL serial docs", str(exc))
    else:
        serial_ok = (
            "do not take `--serial`" in emulator_skill_text
            and "`--serial SERIAL` on those commands" in emulator_skill_text
            and "on each command" not in emulator_skill_text
            and all(
                name in emulator_skill_text
                for name in (
                    "build_and_test.py",
                    "emulator_manage.py",
                    "emu_health_check.sh",
                )
            )
        )
        if serial_ok:
            report.ok(
                "emulator SKILL serial docs",
                "scoped to six serial-capable scripts; excludes build/emulator/health",
            )
        else:
            report.fail(
                "emulator SKILL serial docs",
                "serial guidance must list serial-capable scripts and non-serial exceptions",
            )
    try:
        install_text = read_text(
            SKILLS_DIR / "installing-and-managing-apps" / "SKILL.md"
        )
    except OSError as exc:
        report.fail("installing SKILL Play-safe docs", str(exc))
    else:
        normalized_install = " ".join(install_text.lower().split())
        play_safe_ok = (
            "play-safe v2.0.0" in normalized_install
            and "no shizuku" in normalized_install
            and "no adb permission grants" in normalized_install
            and "set_wallpaper" in normalized_install
            and "mainactivity" in normalized_install
            and "monohomeactivity" in normalized_install
            and "live wallpaper" in normalized_install
            and "monoui_prefs" in normalized_install
            and "device-agnostic" in normalized_install
            and "cold launch" in normalized_install
            and "--self-test" in normalized_install
            and "write_secure_settings" not in normalized_install
            and "theme_customization_overlay_packages" not in normalized_install
            and "backup_theme.txt" not in normalized_install
            and "backup_moto_theme.txt" not in normalized_install
            and "never executes the restore" not in normalized_install
        )
        if play_safe_ok:
            report.ok(
                "installing SKILL Play-safe docs",
                "describes device-agnostic v2.0.0 permission checks, cold launches, self-test; no privileged/theme backup claims",
            )
        else:
            report.fail(
                "installing SKILL Play-safe docs",
                "document device-agnostic v2.0.0 SET_WALLPAPER-only checks, no Shizuku/ADB grants, MainActivity/MonoHomeActivity cold launches, live wallpaper, monoui_prefs, self-test",
            )
    try:
        readme_text = read_text(ROOT / "README.md")
    except OSError as exc:
        report.fail("README uninstall contract", str(exc))
    else:
        readme_problems = readme_uninstall_contract_problems(readme_text)
        if readme_problems:
            for problem in readme_problems:
                report.fail("README uninstall contract", problem)
        else:
            report.ok(
                "README uninstall contract",
                "documents Settings -> Apps uninstall path and launcher-catalog self-exclusion",
            )
    with tempfile.TemporaryDirectory(prefix="monoui-readme-uninstall-test.") as temp_dir:
        temp_readme_root = Path(temp_dir)
        bad_readme = temp_readme_root / "README.md"
        bad_readme.write_text(
            "Uninstall MonoUI via long-press the MonoUI app row -> App Info -> Uninstall.\n",
            encoding="utf-8",
        )
        bad_readme_text = bad_readme.read_text(encoding="utf-8")
        bad_readme_issues = readme_uninstall_contract_problems(bad_readme_text)
        if any(
            "obsolete/untrue uninstall claim" in issue
            for issue in bad_readme_issues
        ):
            report.ok(
                "README uninstall contract negative proof",
                "launcher app row/App Info uninstall claim rejected in temp fixture",
            )
        else:
            report.fail(
                "README uninstall contract negative proof",
                "obsolete uninstall claim was not rejected: "
                + "; ".join(bad_readme_issues),
            )
        self_catalog_readme = temp_readme_root / "README-self-catalog.md"
        self_catalog_readme.write_text(
            "Uninstall MonoUI from Android Settings -> Apps -> MonoUI, or remove it "
            "from the app drawer because MonoUI appears in its own launcher catalog.\n",
            encoding="utf-8",
        )
        self_catalog_issues = readme_uninstall_contract_problems(
            self_catalog_readme.read_text(encoding="utf-8")
        )
        if any(
            "obsolete/untrue uninstall claim" in issue
            for issue in self_catalog_issues
        ):
            report.ok(
                "README uninstall contract self-catalog negative proof",
                "MonoUI-appears-in-own-catalog / app-drawer removal claim rejected in temp fixture",
            )
        else:
            report.fail(
                "README uninstall contract self-catalog negative proof",
                "self-catalog claim was not rejected: "
                + "; ".join(self_catalog_issues),
            )
        missing_path_readme = temp_readme_root / "README-missing-path.md"
        missing_path_readme.write_text(
            "Uninstall MonoUI normally.\n", encoding="utf-8"
        )
        missing_path_issues = readme_uninstall_contract_problems(
            missing_path_readme.read_text(encoding="utf-8")
        )
        if any("Settings -> Apps" in issue for issue in missing_path_issues):
            report.ok(
                "README uninstall contract missing-path negative proof",
                "missing Settings -> Apps path rejected in temp fixture",
            )
        else:
            report.fail(
                "README uninstall contract missing-path negative proof",
                "missing Settings -> Apps path was not rejected: "
                + "; ".join(missing_path_issues),
            )
        clean_readme = temp_readme_root / "README-clean.md"
        clean_readme.write_text(
            "Uninstall MonoUI from Android Settings -> Apps -> MonoUI. "
            "MonoUI excludes itself from its launcher catalog, so no launcher "
            "app row is needed.\n",
            encoding="utf-8",
        )
        clean_readme_issues = readme_uninstall_contract_problems(
            clean_readme.read_text(encoding="utf-8")
        )
        if not clean_readme_issues:
            report.ok(
                "README uninstall contract clean fixture",
                "Settings -> Apps path and self-exclusion wording accepted",
            )
        else:
            report.fail(
                "README uninstall contract clean fixture",
                "clean fixture rejected: " + "; ".join(clean_readme_issues),
            )
    guard_issues = stale_docs_guard_problems(SKILLS_DIR, ROOT)
    if guard_issues:
        report.fail("stale docs guard", "; ".join(guard_issues[:6]))
    else:
        report.ok(
            "stale docs guard",
            "zero stale v1.2 claims; v2.0.0 zero-dependency and 320000 baselines present",
        )
    with tempfile.TemporaryDirectory() as temp_dir:
        temp_root = Path(temp_dir)
        fake_skills = temp_root / ".agents" / "skills"
        rubric = fake_skills / "adversarial-android-review" / "references" / "review-rubric.md"
        forbidden = fake_skills / "monoui-zero-bloat-java" / "references" / "forbidden-deps.md"
        rubric.parent.mkdir(parents=True)
        forbidden.parent.mkdir(parents=True)
        clean_contract = "v2.0.0 zero runtime dependencies 320000\n"
        rubric.write_text(clean_contract, encoding="utf-8")
        forbidden.write_text(clean_contract, encoding="utf-8")
        missing_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if any("README.md" in issue for issue in missing_issues) and any(
            "AGENTS.md" in issue for issue in missing_issues
        ):
            report.ok(
                "stale docs guard missing contract docs",
                "missing README.md and AGENTS.md rejected (fail closed)",
            )
        else:
            report.fail(
                "stale docs guard missing contract docs",
                "missing README.md/AGENTS.md were not rejected: " + "; ".join(missing_issues),
            )
        (temp_root / "README.md").write_text(clean_contract, encoding="utf-8")
        (temp_root / "AGENTS.md").write_text(clean_contract, encoding="utf-8")
        rubric.write_text(
            clean_contract + "live v1.2.0 four managed color keys\n",
            encoding="utf-8",
        )
        stale_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if any("live v1\\.2\\.0" in issue or "four managed color keys" in issue for issue in stale_issues):
            report.ok(
                "stale docs guard v1.2 negative proof",
                "stale live v1.2.0 and four-key wording rejected in fixture",
            )
        else:
            report.fail(
                "stale docs guard v1.2 negative proof",
                "stale fixture was not rejected: " + "; ".join(stale_issues),
            )
        rubric.write_text(clean_contract + "no Shizuku; WRITE_SECURE_SETTINGS forbidden\n", encoding="utf-8")
        negative_list_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if not negative_list_issues:
            report.ok(
                "stale docs guard allows negative forbidden lists",
                "no Shizuku and WRITE_SECURE_SETTINGS forbidden accepted",
            )
        else:
            report.fail(
                "stale docs guard allows negative forbidden lists",
                "negative forbidden-list wording was rejected: " + "; ".join(negative_list_issues),
            )
        rubric.write_text(
            "v2.0.0 zero runtime dependencies 180000\n", encoding="utf-8"
        )
        old_baseline_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if any("320000" in issue for issue in old_baseline_issues):
            report.ok(
                "stale docs guard old 180000 baseline rejected",
                "missing 320000 ceiling baseline rejected in fixture",
            )
        else:
            report.fail(
                "stale docs guard old 180000 baseline rejected",
                "old fixture was not rejected: " + "; ".join(old_baseline_issues),
            )
        obsolete_v13_claims = [
            "uniform local grayscale icons",
            "favorites cap 6",
            "searchable drawer",
            "MONO_DARK",
            "MONO_NOIR",
            "Light Mono",
            "Dark Plate",
            "Noir Contrast",
        ]
        unrejected = []
        for index, claim in enumerate(obsolete_v13_claims):
            rubric.write_text(
                clean_contract + f"stale claim: {claim}\n",
                encoding="utf-8",
            )
            claim_issues = stale_docs_guard_problems(fake_skills, temp_root)
            if not claim_issues:
                unrejected.append(claim)
        if unrejected:
            report.fail(
                "stale docs guard obsolete v1.3 icon/drawer claims rejected",
                "not rejected: " + ", ".join(unrejected),
            )
        else:
            report.ok(
                "stale docs guard obsolete v1.3 icon/drawer claims rejected",
                "all 8 obsolete icon-style/drawer/favorites phrases rejected in fixtures",
            )
        rubric.write_text(
            clean_contract
            + "WallpaperMath.LiveColorSeed.MONO_LIGHT is Silver Light, not an icon style.\n",
            encoding="utf-8",
        )
        live_seed_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if not live_seed_issues:
            report.ok(
                "stale docs guard accepts WallpaperMath MONO_LIGHT seed wording",
                "legitimate LiveColorSeed.MONO_LIGHT mention accepted",
            )
        else:
            report.fail(
                "stale docs guard accepts WallpaperMath MONO_LIGHT seed wording",
                "legitimate seed wording rejected: " + "; ".join(live_seed_issues),
            )
        rubric.write_text(
            clean_contract
            + "Tier 3 renders foreground knockout and\n"
            + "tints via `PorterDuff.Mode.SRC_IN`.\n",
            encoding="utf-8",
        )
        tier3_src_in_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if any("SRC_IN" in issue or "Tier\\s*3" in issue for issue in tier3_src_in_issues):
            report.ok(
                "stale docs guard rejects Tier 3 SRC_IN tint claim",
                "obsolete Tier 3 SRC_IN tint wording rejected in temp fixture",
            )
        else:
            report.fail(
                "stale docs guard rejects Tier 3 SRC_IN tint claim",
                "obsolete Tier 3 SRC_IN claim was not rejected: "
                + "; ".join(tier3_src_in_issues),
            )
        rubric.write_text(
            clean_contract
            + "Tier 2 uses `AdaptiveIconDrawable.getMonochrome()` + optical crop + "
            + "`PorterDuff.Mode.SRC_IN` tint (Tier 2 only).\n"
            + "Tier 3 uses foreground/legacy iterative flood-fill knockout + "
            + "`IconKnockoutMath.convertToMonochromeGlyph` direct RGB glyph assignment "
            + "and >99%-erasure fail-safe restore.\n",
            encoding="utf-8",
        )
        tier2_src_in_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if not tier2_src_in_issues:
            report.ok(
                "stale docs guard accepts Tier 2 SRC_IN wording",
                "accurate Tier 2 SRC_IN + Tier 3 direct RGB fixture accepted",
            )
        else:
            report.fail(
                "stale docs guard accepts Tier 2 SRC_IN wording",
                "accurate Tier 2 SRC_IN fixture rejected: "
                + "; ".join(tier2_src_in_issues),
            )
        obsolete_corner_claims = [
            "sampleCornerPlateColor returns confidence 0 when corners are already transparent.",
            "transparent corners return confidence 0.",
        ]
        for index, claim in enumerate(obsolete_corner_claims):
            rubric.write_text(clean_contract + claim + "\n", encoding="utf-8")
            corner_issues = stale_docs_guard_problems(fake_skills, temp_root)
            if corner_issues:
                report.ok(
                    f"stale docs guard rejects obsolete corner-transparent claim [{index + 1}]",
                    "obsolete unconditional corners-transparent confidence-0 wording rejected",
                )
            else:
                report.fail(
                    f"stale docs guard rejects obsolete corner-transparent claim [{index + 1}]",
                    "obsolete corner-transparent wording was not rejected",
                )
        rubric.write_text(
            clean_contract
            + "sampleCornerPlateColor samples corner bands, edge-midpoint bands, whole-image opaque area, and outer perimeter; large-radius rounded plates with transparent corner bands qualify via perimeter/edge fallback; truly transparent/frameless icons or inconsistent ring/outline/plus/bar/corner-sparks return {0,0,0,0}; renderer treats confidence >= 45 as plate.\n",
            encoding="utf-8",
        )
        accurate_corner_issues = stale_docs_guard_problems(fake_skills, temp_root)
        if not accurate_corner_issues:
            report.ok(
                "stale docs guard accepts accurate corner/plate evidence wording",
                "edge-midpoint fallback for large-radius rounded plates accepted",
            )
        else:
            report.fail(
                "stale docs guard accepts accurate corner/plate evidence wording",
                "accurate corner/plate evidence fixture rejected: "
                + "; ".join(accurate_corner_issues),
            )
        rubric.write_text(clean_contract, encoding="utf-8")


def run_python_harness(code: str, timeout: int = 30):
    return subprocess.run(
        [sys.executable, "-B", "-"],
        input=code,
        capture_output=True,
        text=True,
        timeout=timeout,
        env=script_env(),
        cwd=str(SKILLS_DIR),
        check=False,
    )


def run_script_runtime_regressions(report: Report) -> None:
    report.category("Script runtime regressions")
    script_dir_json = json.dumps(str(SKILLS_DIR / "android-emulator-skill" / "scripts"))

    gesture_harness = f"""
import importlib.util, pathlib, sys, types
script_dir = pathlib.Path({script_dir_json})
calls = []
class Completed:
    stdout = ""
    returncode = 0
common = types.ModuleType("common")
common.resolve_serial = lambda serial=None: "emu-test"
def fake_run(cmd, serial=None, check=True):
    calls.append(list(cmd))
    return Completed()
common.run_adb_command = fake_run
common.get_screen_size = lambda serial: (1080, 1920)
sys.modules["common"] = common
spec = importlib.util.spec_from_file_location("gesture_mod", script_dir / "gesture.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
assert mod.perform_swipe("emu-test", "up", 300) is True
up = ["shell", "input", "swipe", "540", "1728", "540", "192", "300"]
assert up in calls, calls
sys.argv = ["gesture.py", "--scroll", "right", "--duration", "500", "--serial", "emu-test"]
mod.main()
right = ["shell", "input", "swipe", "108", "960", "972", "960", "500"]
assert right in calls, calls
print("GESTURE_OK")
"""
    proc = run_python_harness(gesture_harness)
    if proc.returncode == 0 and "GESTURE_OK" in proc.stdout:
        report.ok(
            "gesture mocked swipe/scroll",
            "up swipe and --scroll right executed with exit 0",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "gesture mocked swipe/scroll",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    gesture_failure_harness = f"""
import importlib.util, pathlib, subprocess, sys, types
script_dir = pathlib.Path({script_dir_json})
common = types.ModuleType("common")
common.resolve_serial = lambda serial=None: "emu-test"
common.get_screen_size = lambda serial: (1080, 1920)
def fail_run(cmd, serial=None, check=True):
    raise subprocess.CalledProcessError(1, cmd)
common.run_adb_command = fail_run
sys.modules["common"] = common
spec = importlib.util.spec_from_file_location("gesture_fail_mod", script_dir / "gesture.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
assert mod.perform_swipe("emu-test", "up") is False
assert mod.perform_swipe("emu-test", "sideways") is False
sys.argv = ["gesture.py", "--swipe", "up", "--serial", "emu-test"]
try:
    mod.main()
except SystemExit as exc:
    assert exc.code == 1, exc.code
else:
    raise AssertionError("gesture failure exited 0")
print("GESTURE_FAIL_OK")
"""
    proc = run_python_harness(gesture_failure_harness)
    if proc.returncode == 0 and "GESTURE_FAIL_OK" in proc.stdout:
        report.ok(
            "gesture failure exits nonzero",
            "ADB failure and invalid direction return False; main exits 1",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "gesture failure exits nonzero",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    navigator_harness = f"""
import importlib.util, pathlib, subprocess, sys, types
script_dir = pathlib.Path({script_dir_json})
calls = []
class Completed:
    stdout = ""
    returncode = 0
common = types.ModuleType("common")
common.resolve_serial = lambda serial=None: "emu-test"
def fake_run(cmd, serial=None, check=True):
    calls.append(list(cmd))
    return Completed()
common.run_adb_command = fake_run
sys.modules["common"] = common
screen_mapper = types.ModuleType("screen_mapper")
class FakeScreenMapper:
    def __init__(self, serial=None):
        self.serial = serial
    def analyze(self):
        return {{"all_elements": [{{
            "class": "android.widget.EditText",
            "text": "Hex color",
            "resource-id": "",
            "content-desc": "",
            "bounds": {{"center_x": 321, "center_y": 654}},
        }}]}}
screen_mapper.ScreenMapper = FakeScreenMapper
sys.modules["screen_mapper"] = screen_mapper
spec = importlib.util.spec_from_file_location("navigator_mod", script_dir / "navigator.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
if hasattr(mod, "time"):
    mod.time.sleep = lambda seconds: None
tap = ["shell", "input", "tap", "321", "654"]
text = ["shell", "input", "text", "FFFFFF"]
# --enter-text without --tap must auto-focus by tapping once, then type.
sys.argv = ["navigator.py", "--find-class", "EditText", "--enter-text", "FFFFFF", "--serial", "emu-test"]
mod.main()
assert calls == [tap, text], calls
# --tap plus --enter-text must not double-tap.
calls.clear()
sys.argv = ["navigator.py", "--find-text", "Hex", "--tap", "--enter-text", "FFFFFF", "--serial", "emu-test"]
mod.main()
assert calls == [tap, text], calls
# Tap failure must exit nonzero.
def fail_run(cmd, serial=None, check=True):
    raise subprocess.CalledProcessError(1, cmd)
mod.run_adb_command = fail_run
sys.argv = ["navigator.py", "--find-class", "EditText", "--tap", "--serial", "emu-test"]
try:
    mod.main()
except SystemExit as exc:
    assert exc.code == 1, exc.code
else:
    raise AssertionError("navigator tap failure exited 0")
print("NAVIGATOR_OK")
"""
    proc = run_python_harness(navigator_harness)
    if proc.returncode == 0 and "NAVIGATOR_OK" in proc.stdout:
        report.ok(
            "navigator mocked enter-text auto-focus",
            "taps once then types with or without --tap; failure exits 1",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "navigator mocked enter-text auto-focus",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    log_harness = f"""
import contextlib, importlib.util, io, pathlib, sys, types
script_dir = pathlib.Path({script_dir_json})
common = types.ModuleType("common")
common.resolve_serial = lambda serial=None: "emu-test"
common.run_adb_command = lambda cmd, serial=None, check=True: types.SimpleNamespace(stdout="", returncode=0)
common.ADB_PATH = "adb"
sys.modules["common"] = common
spec = importlib.util.spec_from_file_location("log_mod", script_dir / "log_monitor.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
class FakePopen:
    last_cmd = []
    def __init__(self, cmd, *args, **kwargs):
        FakePopen.last_cmd = list(cmd)
        self.stdout = ["KEEP alpha\\n", "DROP beta\\n"]
        self.returncode = 0
    def wait(self):
        return 0
    def terminate(self):
        pass
mod.subprocess.Popen = FakePopen
sys.argv = ["log_monitor.py", "--grep", "KEEP", "--serial", "emu-test"]
buf = io.StringIO()
with contextlib.redirect_stdout(buf):
    mod.main()
out = buf.getvalue()
assert "KEEP alpha" in out, out
assert "DROP beta" not in out, out
assert "|" not in FakePopen.last_cmd, FakePopen.last_cmd
assert "grep" not in FakePopen.last_cmd, FakePopen.last_cmd
# --tag keeps requested priority filter and adds *:S.
sys.argv = ["log_monitor.py", "--tag", "MyTag", "--priority", "E", "--serial", "emu-test"]
with contextlib.redirect_stdout(io.StringIO()):
    mod.main()
cmd = FakePopen.last_cmd
assert "-s" in cmd and "MyTag:E" in cmd and "*:S" in cmd, cmd
assert "-v" in cmd and "color" in cmd, cmd
print("LOG_OK")
"""
    proc = run_python_harness(log_harness)
    if proc.returncode == 0 and "LOG_OK" in proc.stdout:
        report.ok(
            "log_monitor python grep and tag priority",
            "grep filtered in Python; --tag keeps TAG:PRIORITY *:S",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "log_monitor python grep and tag priority",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    try:
        with tempfile.TemporaryDirectory(prefix="monoui-log-test.") as temp_dir:
            sdk = Path(temp_dir) / "sdk"
            platform_tools = sdk / "platform-tools"
            platform_tools.mkdir(parents=True)
            empty_bin = Path(temp_dir) / "empty-bin"
            empty_bin.mkdir()
            args_file = Path(temp_dir) / "adb-args.txt"
            fake_adb = platform_tools / "adb"
            fake_adb.write_text(
                "#!/bin/sh\n"
                'printf "%s\\n" "$*" >> "${FAKE_ADB_ARGS_FILE:-/dev/null}"\n'
                'case "$*" in\n'
                '  *"--version"*) echo "Android Debug Bridge version 1.0.41"; exit 0 ;;\n'
                '  *"devices"*) printf "List of devices attached\\nemulator-5554\\tdevice\\n"; exit 0 ;;\n'
                '  *"logcat"*)\n'
                '    if [ "${FAKE_ADB_FAIL:-0}" = "1" ]; then\n'
                '      echo "error: no devices/emulators found" >&2\n'
                "      exit 7\n"
                "    fi\n"
                "    printf 'KEEP alpha\\nDROP beta\\n'\n"
                "    exit 0\n"
                "    ;;\n"
                "  *) exit 0 ;;\n"
                "esac\n",
                encoding="utf-8",
            )
            os.chmod(fake_adb, 0o755)
            log_script = (
                SKILLS_DIR / "android-emulator-skill" / "scripts" / "log_monitor.py"
            )

            def run_log(args, extra_env=None):
                env = script_env()
                env["ANDROID_HOME"] = str(sdk)
                env["PATH"] = str(empty_bin)
                env["FAKE_ADB_ARGS_FILE"] = str(args_file)
                if extra_env:
                    env.update(extra_env)
                return subprocess.run(
                    [sys.executable, "-B", str(log_script)] + args,
                    capture_output=True,
                    text=True,
                    timeout=20,
                    env=env,
                    cwd=str(log_script.parent),
                    check=False,
                )

            # ANDROID_HOME-only discovery with PATH lacking adb.
            proc = run_log(["--grep", "KEEP", "--serial", "emulator-5554"])
            args_lines = args_file.read_text(encoding="utf-8").splitlines()
            if (
                proc.returncode == 0
                and "KEEP alpha" in proc.stdout
                and "DROP beta" not in proc.stdout
                and any("logcat -v color *:V" in line for line in args_lines)
            ):
                report.ok(
                    "log_monitor ADB_PATH discovery and grep",
                    "uses ANDROID_HOME platform-tools/adb with no adb in PATH",
                )
            else:
                report.fail(
                    "log_monitor ADB_PATH discovery and grep",
                    f"exit={proc.returncode} stdout={proc.stdout.strip()[:160]!r} stderr={proc.stderr.strip()[:160]!r}",
                )

            # Tag + priority filter args.
            args_file.write_text("", encoding="utf-8")
            proc = run_log(
                ["--tag", "MyTag", "--priority", "E", "--serial", "emulator-5554"]
            )
            args_lines = args_file.read_text(encoding="utf-8").splitlines()
            if (
                proc.returncode == 0
                and any("logcat -v color -s MyTag:E *:S" in line for line in args_lines)
            ):
                report.ok(
                    "log_monitor tag priority args",
                    "logcat -v color -s MyTag:E *:S",
                )
            else:
                report.fail(
                    "log_monitor tag priority args",
                    f"exit={proc.returncode} args={args_lines} stderr={proc.stderr.strip()[:160]!r}",
                )

            # Failing logcat must exit nonzero with a clear error.
            proc = run_log(
                ["--serial", "emulator-5554"], extra_env={"FAKE_ADB_FAIL": "1"}
            )
            combined = proc.stdout + proc.stderr
            if (
                proc.returncode != 0
                and "Error:" in combined
                and "Traceback" not in combined
            ):
                report.ok(
                    "log_monitor failing adb exit code",
                    f"nonzero exit {proc.returncode} with clear error",
                )
            else:
                report.fail(
                    "log_monitor failing adb exit code",
                    f"exit={proc.returncode} output={combined.strip()[:200]!r}",
                )
    except Exception as exc:
        report.fail("log_monitor runtime harness", f"harness error: {exc}")

    common_size_harness = f"""
import importlib.util, pathlib, types
script_dir = pathlib.Path({script_dir_json})
spec = importlib.util.spec_from_file_location("common_size_mod", script_dir / "common.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
def set_output(text):
    mod.run_adb_command = lambda cmd, serial=None, check=True: types.SimpleNamespace(stdout=text, returncode=0)
set_output("Physical size: 1080x2400\\nOverride size: 1280x1600\\n")
assert mod.get_screen_size("emu-test") == (1280, 1600)
set_output("Physical size: 1080x2400\\n")
assert mod.get_screen_size("emu-test") == (1080, 2400)
set_output("Override size: 720x1280\\nPhysical size: 1080x2400\\n")
assert mod.get_screen_size("emu-test") == (720, 1280)
set_output("garbage\\n")
assert mod.get_screen_size("emu-test") == (1080, 1920)
print("COMMON_SIZE_OK")
"""
    proc = run_python_harness(common_size_harness)
    if proc.returncode == 0 and "COMMON_SIZE_OK" in proc.stdout:
        report.ok(
            "common get_screen_size override",
            "prefers Override size, falls back to Physical and default",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "common get_screen_size override",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    build_cwd_harness = f"""
import importlib.util, os, pathlib
script_dir = pathlib.Path({script_dir_json})
root = script_dir.parents[3]
os.chdir(script_dir)
spec = importlib.util.spec_from_file_location("build_cwd_mod", script_dir / "build_and_test.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
calls = []
class FakePopen:
    def __init__(self, cmd, **kwargs):
        calls.append((cmd, kwargs))
        self.stdout = []
        self.returncode = 0
    def wait(self):
        return 0
mod.subprocess.Popen = FakePopen
assert mod.run_gradle_task("help", clean=False, verbose=True) is True
cmd, kwargs = calls[-1]
assert kwargs.get("cwd") == str(root), kwargs
assert cmd == [str(root / "gradlew"), "help"], cmd
assert "-q" not in cmd, cmd
assert mod.run_gradle_task("assembleDebug", clean=True, verbose=False) is True
cmd, kwargs = calls[-1]
assert kwargs.get("cwd") == str(root), kwargs
assert cmd == [str(root / "gradlew"), "clean", "assembleDebug", "-q"], cmd
print("BUILD_CWD_OK")
"""
    proc = run_python_harness(build_cwd_harness)
    if proc.returncode == 0 and "BUILD_CWD_OK" in proc.stdout:
        report.ok(
            "build_and_test gradle cwd",
            "runs from project root with task/clean/verbose preserved",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "build_and_test gradle cwd",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    app_launcher_harness = f"""
import contextlib, importlib.util, io, pathlib, subprocess, sys, types
script_dir = pathlib.Path({script_dir_json})
state = {{"fail": False}}
common = types.ModuleType("common")
common.resolve_serial = lambda serial=None: "emu-test"
def fake_run(cmd, serial=None, check=True):
    if state["fail"]:
        raise subprocess.CalledProcessError(1, cmd)
    return types.SimpleNamespace(stdout="package:com.monoui.app\\npackage:com.android.settings\\n", returncode=0)
common.run_adb_command = fake_run
sys.modules["common"] = common
spec = importlib.util.spec_from_file_location("app_mod", script_dir / "app_launcher.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
launcher = mod.AppLauncher("emu-test")
assert launcher.list_packages() == ["com.monoui.app", "com.android.settings"]
sys.argv = ["app_launcher.py", "--list", "--serial", "emu-test"]
buf = io.StringIO()
with contextlib.redirect_stdout(buf):
    mod.main()
assert "com.monoui.app" in buf.getvalue(), buf.getvalue()
assert "com.android.settings" in buf.getvalue(), buf.getvalue()
state["fail"] = True
assert launcher.list_packages() is None
sys.argv = ["app_launcher.py", "--list", "--serial", "emu-test"]
errbuf = io.StringIO()
try:
    with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(errbuf):
        mod.main()
except SystemExit as exc:
    assert exc.code != 0, exc.code
else:
    raise AssertionError("app_launcher --list failure exited 0")
assert "Error" in errbuf.getvalue(), errbuf.getvalue()
print("APP_LIST_OK")
"""
    proc = run_python_harness(app_launcher_harness)
    if proc.returncode == 0 and "APP_LIST_OK" in proc.stdout:
        report.ok(
            "app_launcher --list failure",
            "failure exits nonzero with error; success prints packages and exits 0",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "app_launcher --list failure",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    jdk17_home = find_jdk17_home()
    if jdk17_home is None:
        report.fail(
            "emu_health_check JDK17 zero devices",
            "JDK 17+ with javac not found for health runtime test",
        )
    else:
        try:
            with tempfile.TemporaryDirectory(prefix="monoui-health-test.") as temp_dir:
                sdk = Path(temp_dir) / "sdk"
                platform_tools = sdk / "platform-tools"
                emulator_dir = sdk / "emulator"
                platform_tools.mkdir(parents=True)
                emulator_dir.mkdir(parents=True)
                fake_adb = platform_tools / "adb"
                fake_adb.write_text(
                    "#!/usr/bin/env bash\n"
                    'case "$*" in\n'
                    '  *"--version"*) echo "Android Debug Bridge version 1.0.41"; exit 0 ;;\n'
                    '  *"devices"*) printf "List of devices attached\\n"; exit 0 ;;\n'
                    "  *) exit 0 ;;\n"
                    "esac\n",
                    encoding="utf-8",
                )
                fake_emulator = emulator_dir / "emulator"
                fake_emulator.write_text(
                    '#!/usr/bin/env bash\necho "Android emulator version 36.1.0.0"\n',
                    encoding="utf-8",
                )
                os.chmod(fake_adb, 0o755)
                os.chmod(fake_emulator, 0o755)
                env = script_env()
                env["ANDROID_HOME"] = str(sdk)
                env["JAVA_HOME"] = str(jdk17_home)
                env["PATH"] = (
                    str(jdk17_home / "bin")
                    + os.pathsep
                    + str(platform_tools)
                    + os.pathsep
                    + env.get("PATH", "")
                )
                health_script = SKILLS_DIR / "android-emulator-skill" / "scripts" / "emu_health_check.sh"
                proc = subprocess.run(
                    ["bash", str(health_script)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=env,
                    check=False,
                )
                combined = proc.stdout + proc.stderr
                if (
                    proc.returncode == 0
                    and "[6/6]" in combined
                    and "Summary" in combined
                    and "No devices connected or emulators booted" in combined
                    and "Environment is ready" in combined
                ):
                    report.ok(
                        "emu_health_check JDK17 zero devices",
                        "JDK17 accepted; zero devices warns and reaches ready Summary",
                    )
                else:
                    report.fail(
                        "emu_health_check JDK17 zero devices",
                        f"exit {proc.returncode}; expected ready Summary with zero-device warning",
                    )

                java8_bin = Path(temp_dir) / "java8-bin"
                java8_bin.mkdir()
                fake_java8 = java8_bin / "java"
                fake_java8.write_text(
                    '#!/bin/sh\necho \'openjdk version "1.8.0_514"\' >&2\nexit 0\n',
                    encoding="utf-8",
                )
                fake_javac8 = java8_bin / "javac"
                fake_javac8.write_text("#!/bin/sh\nexit 0\n", encoding="utf-8")
                os.chmod(fake_java8, 0o755)
                os.chmod(fake_javac8, 0o755)
                env8 = script_env()
                env8["ANDROID_HOME"] = str(sdk)
                env8.pop("JAVA_HOME", None)
                env8["PATH"] = (
                    str(java8_bin)
                    + os.pathsep
                    + str(platform_tools)
                    + os.pathsep
                    + env8.get("PATH", "")
                )
                proc8 = subprocess.run(
                    ["bash", str(health_script)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=env8,
                    check=False,
                )
                combined8 = proc8.stdout + proc8.stderr
                if (
                    proc8.returncode != 0
                    and "too old" in combined8
                    and "Summary" in combined8
                    and "No devices connected or emulators booted" in combined8
                    and "Checks failed" in combined8
                    and "Environment is ready" not in combined8
                ):
                    report.ok(
                        "emu_health_check Java8 rejected",
                        "Java 8 fails JDK17 check with non-ready Summary",
                    )
                else:
                    report.fail(
                        "emu_health_check Java8 rejected",
                        f"exit {proc8.returncode}; expected non-ready Summary rejecting Java 8",
                    )

                def write_exec(path, content):
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text(content, encoding="utf-8")
                    os.chmod(path, 0o755)

                def expect_health_failure(label, proc_x, expected):
                    combined_x = proc_x.stdout + proc_x.stderr
                    if (
                        proc_x.returncode != 0
                        and expected in combined_x
                        and "Summary" in combined_x
                        and "Checks failed" in combined_x
                        and "Environment is ready" not in combined_x
                    ):
                        report.ok(label, expected)
                    else:
                        report.fail(
                            label,
                            f"exit {proc_x.returncode}; expected {expected!r} with non-ready Summary",
                        )

                # Invalid SDK path.
                env_invalid_sdk = script_env()
                env_invalid_sdk["ANDROID_HOME"] = str(
                    Path(temp_dir) / "missing-sdk"
                )
                env_invalid_sdk["JAVA_HOME"] = str(jdk17_home)
                env_invalid_sdk["PATH"] = (
                    str(jdk17_home / "bin")
                    + os.pathsep
                    + env_invalid_sdk.get("PATH", "")
                )
                proc_invalid_sdk = subprocess.run(
                    ["bash", str(health_script)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=env_invalid_sdk,
                    check=False,
                )
                expect_health_failure(
                    "emu_health_check invalid SDK rejected",
                    proc_invalid_sdk,
                    "ANDROID_HOME is not a directory",
                )

                # Broken PATH adb wrapper (nonzero exit).
                valid_sdk = Path(temp_dir) / "valid-sdk"
                write_exec(
                    valid_sdk / "emulator" / "emulator",
                    '#!/bin/sh\necho "Android emulator version 36.1.0.0"\nexit 0\n',
                )
                broken_adb_bin = Path(temp_dir) / "broken-adb-bin"
                write_exec(broken_adb_bin / "adb", "#!/bin/sh\nexit 1\n")
                env_bad_adb = script_env()
                env_bad_adb["ANDROID_HOME"] = str(valid_sdk)
                env_bad_adb["JAVA_HOME"] = str(jdk17_home)
                env_bad_adb["PATH"] = (
                    str(broken_adb_bin)
                    + os.pathsep
                    + str(jdk17_home / "bin")
                    + os.pathsep
                    + env_bad_adb.get("PATH", "")
                )
                proc_bad_adb = subprocess.run(
                    ["bash", str(health_script)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=env_bad_adb,
                    check=False,
                )
                expect_health_failure(
                    "emu_health_check broken adb rejected",
                    proc_bad_adb,
                    "ADB version command failed",
                )

                # Broken PATH emulator wrapper (exit 0 with no output).
                broken_emu_bin = Path(temp_dir) / "broken-emu-bin"
                write_exec(
                    broken_emu_bin / "adb",
                    "#!/bin/sh\n"
                    'case "$*" in\n'
                    '  *"--version"*) echo "Android Debug Bridge version 1.0.41"; exit 0 ;;\n'
                    '  *"devices"*) printf "List of devices attached\\n"; exit 0 ;;\n'
                    "  *) exit 0 ;;\n"
                    "esac\n",
                )
                write_exec(broken_emu_bin / "emulator", "#!/bin/sh\nexit 0\n")
                valid_empty_sdk = Path(temp_dir) / "valid-empty-sdk"
                valid_empty_sdk.mkdir()
                env_bad_emu = script_env()
                env_bad_emu["ANDROID_HOME"] = str(valid_empty_sdk)
                env_bad_emu["JAVA_HOME"] = str(jdk17_home)
                env_bad_emu["PATH"] = (
                    str(broken_emu_bin)
                    + os.pathsep
                    + str(jdk17_home / "bin")
                    + os.pathsep
                    + env_bad_emu.get("PATH", "")
                )
                proc_bad_emu = subprocess.run(
                    ["bash", str(health_script)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=env_bad_emu,
                    check=False,
                )
                expect_health_failure(
                    "emu_health_check broken emulator rejected",
                    proc_bad_emu,
                    "Emulator version command produced no output",
                )

                # SDK-path branch: broken adb and broken emulator wrappers.
                sdk_bad_adb = Path(temp_dir) / "sdk-bad-adb"
                write_exec(
                    sdk_bad_adb / "platform-tools" / "adb", "#!/bin/sh\nexit 1\n"
                )
                write_exec(
                    sdk_bad_adb / "emulator" / "emulator",
                    '#!/bin/sh\necho "Android emulator version 36.1.0.0"\nexit 0\n',
                )
                env_sdk_bad_adb = script_env()
                env_sdk_bad_adb["ANDROID_HOME"] = str(sdk_bad_adb)
                env_sdk_bad_adb["JAVA_HOME"] = str(jdk17_home)
                env_sdk_bad_adb["PATH"] = (
                    str(jdk17_home / "bin") + os.pathsep + "/usr/bin:/bin"
                )
                proc_sdk_bad_adb = subprocess.run(
                    ["bash", str(health_script)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=env_sdk_bad_adb,
                    check=False,
                )
                expect_health_failure(
                    "emu_health_check SDK adb broken rejected",
                    proc_sdk_bad_adb,
                    "ADB version command failed",
                )

                sdk_bad_emu = Path(temp_dir) / "sdk-bad-emu"
                write_exec(
                    sdk_bad_emu / "platform-tools" / "adb",
                    "#!/bin/sh\n"
                    'case "$*" in\n'
                    '  *"--version"*) echo "Android Debug Bridge version 1.0.41"; exit 0 ;;\n'
                    '  *"devices"*) printf "List of devices attached\\n"; exit 0 ;;\n'
                    "  *) exit 0 ;;\n"
                    "esac\n",
                )
                write_exec(
                    sdk_bad_emu / "emulator" / "emulator", "#!/bin/sh\nexit 1\n"
                )
                env_sdk_bad_emu = script_env()
                env_sdk_bad_emu["ANDROID_HOME"] = str(sdk_bad_emu)
                env_sdk_bad_emu["JAVA_HOME"] = str(jdk17_home)
                env_sdk_bad_emu["PATH"] = (
                    str(jdk17_home / "bin") + os.pathsep + "/usr/bin:/bin"
                )
                proc_sdk_bad_emu = subprocess.run(
                    ["bash", str(health_script)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=env_sdk_bad_emu,
                    check=False,
                )
                expect_health_failure(
                    "emu_health_check SDK emulator broken rejected",
                    proc_sdk_bad_emu,
                    "Emulator version command failed",
                )
        except Exception as exc:
            report.fail("emu_health_check JDK17 zero devices", f"harness error: {exc}")

    try:
        with tempfile.TemporaryDirectory(prefix="monoui-emu-missing.") as temp_dir:
            env = script_env()
            env.pop("ANDROID_HOME", None)
            env["HOME"] = temp_dir
            empty_bin = Path(temp_dir) / "bin"
            empty_bin.mkdir()
            env["PATH"] = str(empty_bin)
            emulate_script = SKILLS_DIR / "android-emulator-skill" / "scripts" / "emulator_manage.py"
            proc = subprocess.run(
                [sys.executable, "-B", str(emulate_script), "--list"],
                capture_output=True,
                text=True,
                timeout=20,
                env=env,
                cwd=str(emulate_script.parent),
                check=False,
            )
            combined = proc.stdout + proc.stderr
            if (
                proc.returncode != 0
                and "Traceback" not in combined
                and "Error:" in combined
            ):
                report.ok(
                    "emulator_manage missing emulator",
                    "clean error without traceback",
                )
            else:
                report.fail(
                    "emulator_manage missing emulator",
                    f"expected clean nonzero error, exit={proc.returncode} output={combined.strip()[:200]!r}",
                )
            proc_shutdown = subprocess.run(
                [
                    sys.executable,
                    "-B",
                    str(emulate_script),
                    "--shutdown",
                    "emulator-5554",
                ],
                capture_output=True,
                text=True,
                timeout=20,
                env=env,
                cwd=str(emulate_script.parent),
                check=False,
            )
            combined_shutdown = proc_shutdown.stdout + proc_shutdown.stderr
            if (
                proc_shutdown.returncode != 0
                and "Traceback" not in combined_shutdown
                and "Failed to shutdown" in combined_shutdown
            ):
                report.ok(
                    "emulator_manage shutdown failure",
                    "returns nonzero with clear error and no traceback",
                )
            else:
                report.fail(
                    "emulator_manage shutdown failure",
                    f"exit {proc_shutdown.returncode} output={combined_shutdown.strip()[:200]!r}",
                )
    except Exception as exc:
        report.fail("emulator_manage missing emulator", f"harness error: {exc}")

    try:
        with tempfile.TemporaryDirectory(prefix="monoui-emu-manage-test.") as temp_dir:
            base = Path(temp_dir)
            sdk = base / "sdk"
            emulator_dir = sdk / "emulator"
            emulator_dir.mkdir(parents=True)
            pid_file = base / "emu.pid"
            fake_emulator = emulator_dir / "emulator"
            fake_emulator.write_text(
                "#!/bin/sh\n"
                'case "$*" in\n'
                '  *"-list-avds"*) printf "known\\nfailing\\n"; exit 0 ;;\n'
                '  *"-version"*) echo "Android emulator version 36.1.0.0"; exit 0 ;;\n'
                '  *"-avd unknown"*) echo "Unknown AVD" >&2; exit 1 ;;\n'
                '  *"-avd failing"*) echo "emulator: ERROR: acceleration unavailable" >&2; exit 2 ;;\n'
                '  *"-avd known"*) echo $$ > "$FAKE_EMULATOR_PID_FILE"; exec sleep 5 ;;\n'
                "  *) exit 0 ;;\n"
                "esac\n",
                encoding="utf-8",
            )
            os.chmod(fake_emulator, 0o755)
            emu_script = (
                SKILLS_DIR / "android-emulator-skill" / "scripts" / "emulator_manage.py"
            )
            env = script_env()
            env["ANDROID_HOME"] = str(sdk)
            env["FAKE_EMULATOR_PID_FILE"] = str(pid_file)

            def run_emu(args):
                return subprocess.run(
                    [sys.executable, "-B", str(emu_script)] + args,
                    capture_output=True,
                    text=True,
                    timeout=20,
                    env=env,
                    cwd=str(emu_script.parent),
                    check=False,
                )

            proc_unknown = run_emu(["--boot", "unknown"])
            combined_unknown = proc_unknown.stdout + proc_unknown.stderr
            unknown_ok = (
                proc_unknown.returncode != 0
                and "unknown AVD" in combined_unknown
                and "started" not in combined_unknown.lower()
            )
            proc_fail = run_emu(["--boot", "failing"])
            combined_fail = proc_fail.stdout + proc_fail.stderr
            fail_ok = (
                proc_fail.returncode != 0
                and "failed to start" in combined_fail
                and "acceleration unavailable" in combined_fail
                and "started" not in combined_fail.lower()
            )
            proc_ok = run_emu(["--boot", "known"])
            combined_ok = proc_ok.stdout + proc_ok.stderr
            pid = None
            if pid_file.exists():
                try:
                    pid = int(pid_file.read_text(encoding="utf-8").strip())
                except ValueError:
                    pid = None
            success_ok = (
                proc_ok.returncode == 0
                and "started" in combined_ok
                and pid is not None
            )
            if pid is not None:
                try:
                    os.kill(pid, 15)
                except ProcessLookupError:
                    pass
                for _ in range(40):
                    try:
                        os.kill(pid, 0)
                    except ProcessLookupError:
                        break
                    time.sleep(0.05)
            if unknown_ok and fail_ok and success_ok:
                report.ok(
                    "emulator_manage boot validation",
                    "unknown AVD fails, immediate exit fails with detail, running process succeeds",
                )
            else:
                report.fail(
                    "emulator_manage boot validation",
                    f"unknown_ok={unknown_ok} fail_ok={fail_ok} success_ok={success_ok} "
                    f"unknown={combined_unknown.strip()[:120]!r} "
                    f"fail={combined_fail.strip()[:160]!r} ok={combined_ok.strip()[:120]!r}",
                )
    except Exception as exc:
        report.fail("emulator_manage boot validation", f"harness error: {exc}")

    screen_mapper_harness = f"""
import contextlib, importlib.util, io, json, os, pathlib, sys, types
script_dir = pathlib.Path({script_dir_json})
calls = []
class Completed:
    stdout = ""
    returncode = 0
common = types.ModuleType("common")
common.resolve_serial = lambda serial=None: "emu-test"
def fake_run(cmd, serial=None, check=True):
    calls.append((list(cmd), check))
    if cmd and cmd[0] == "pull":
        target = pathlib.Path(cmd[2])
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(
            '<hierarchy>'
            '<node class="android.widget.Button" text="Apply Theme" resource-id="" '
            'content-desc="" package="com.monoui.app" clickable="true" enabled="true" '
            'focused="false" scrollable="false" bounds="[10,20][210,80]" />'
            '<node class="android.widget.EditText" text="FFFFFF" resource-id="" '
            'content-desc="" package="com.monoui.app" clickable="true" enabled="true" '
            'focused="false" scrollable="false" bounds="[10,100][210,160]" />'
            '</hierarchy>'
        )
    return Completed()
common.run_adb_command = fake_run
sys.modules["common"] = common
spec = importlib.util.spec_from_file_location("screen_mapper_mod", script_dir / "screen_mapper.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
mapper = mod.ScreenMapper("emu-test")
assert mapper.temp_file.startswith("/tmp/monoui-qa/"), mapper.temp_file
analysis = mapper.analyze()
assert "error" not in analysis, analysis
assert "Apply Theme" in analysis["buttons"], analysis["buttons"]
assert len(analysis["text_fields"]) == 1, analysis["text_fields"]
dump_calls = [cmd for cmd, _ in calls if cmd[:3] == ["shell", "uiautomator", "dump"]]
assert dump_calls and dump_calls[0][3] == "/sdcard/window_dump.xml", calls
rm_calls = [(cmd, check) for cmd, check in calls if cmd[:2] == ["shell", "rm"]]
assert rm_calls and rm_calls[0][0][3] == "/sdcard/window_dump.xml", calls
assert rm_calls[0][1] is False, rm_calls
sys.argv = ["screen_mapper.py", "--verbose", "--serial", "emu-test"]
buf = io.StringIO()
with contextlib.redirect_stdout(buf):
    mod.main()
verbose = buf.getvalue()
assert "All elements:" in verbose, verbose
assert "Apply Theme" in verbose, verbose
assert "center=(110,50)" in verbose, verbose
sys.argv = ["screen_mapper.py", "--json", "--serial", "emu-test"]
buf = io.StringIO()
with contextlib.redirect_stdout(buf):
    mod.main()
parsed = json.loads(buf.getvalue())
assert "Apply Theme" in parsed["buttons"], parsed
if os.path.exists(mapper.temp_file):
    os.remove(mapper.temp_file)
try:
    os.rmdir("/tmp/monoui-qa")
except OSError:
    pass
print("SCREEN_MAPPER_OK")
"""
    proc = run_python_harness(screen_mapper_harness)
    if proc.returncode == 0 and "SCREEN_MAPPER_OK" in proc.stdout:
        report.ok(
            "screen_mapper QA temp path, cleanup, verbose, json",
            "/tmp/monoui-qa dump, device cleanup, and verbose/json outputs verified",
        )
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "screen_mapper QA temp path, cleanup, verbose, json",
            detail[-1] if detail else f"exit {proc.returncode}",
        )


def run_guardrail_regressions(report: Report) -> None:
    report.category("Guardrail script regressions")
    audit_script = (
        SKILLS_DIR / "play-store-zero-priv-security" / "scripts" / "audit_play_safety.sh"
    )
    budget_script = (
        SKILLS_DIR / "monoui-zero-bloat-java" / "scripts" / "check_apk_budget.sh"
    )
    gate_script = (
        SKILLS_DIR / "adversarial-android-review" / "scripts" / "run_full_gate.sh"
    )

    def run_audit(args, env_extra=None):
        env = script_env()
        if env_extra:
            env.update(env_extra)
        return subprocess.run(
            ["bash", str(audit_script)] + args,
            capture_output=True,
            text=True,
            timeout=30,
            env=env,
            cwd=str(ROOT),
            check=False,
        )

    def report_audit_failure(label, proc, expected_fragments):
        combined = proc.stdout + proc.stderr
        missing = [frag for frag in expected_fragments if frag not in combined]
        if proc.returncode != 0 and not missing and "RESULT: FAIL" in combined:
            report.ok(label, "nonzero with " + ", ".join(expected_fragments))
            return True
        report.fail(
            label,
            f"exit={proc.returncode} missing={missing} output={combined.strip()[:260]!r}",
        )
        return False

    try:
        proc = run_audit([])
        combined = proc.stdout + proc.stderr
        if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
            report.ok("audit_play_safety live pass", "RESULT: PASS")
        else:
            report.fail(
                "audit_play_safety live pass",
                f"exit {proc.returncode}: {combined.strip()[:300]!r}",
            )
    except Exception as exc:
        report.fail("audit_play_safety live pass", f"harness error: {exc}")

    try:
        with tempfile.TemporaryDirectory(prefix="monoui-play-audit-test.") as temp_dir:
            base = Path(temp_dir)
            clean_src = base / "clean src"
            clean_src.mkdir()
            (clean_src / "Clean.java").write_text(
                "class Clean { void ok() {} }\n", encoding="utf-8"
            )
            (clean_src / "HardenedXml.java").write_text(
                "import javax.xml.XMLConstants;\n"
                "import javax.xml.parsers.DocumentBuilderFactory;\n"
                "import javax.xml.parsers.SAXParserFactory;\n"
                "class HardenedXml {\n"
                "  void harden() throws Exception {\n"
                "    SAXParserFactory sax = SAXParserFactory.newInstance();\n"
                '    sax.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);\n'
                "    sax.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);\n"
                "    DocumentBuilderFactory dom = DocumentBuilderFactory.newInstance();\n"
                '    dom.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);\n'
                "    dom.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);\n"
                "  }\n"
                "}\n",
                encoding="utf-8",
            )
            manifest_header = (
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android"\n'
                '    xmlns:tools="http://schemas.android.com/tools"\n'
                '    package="com.monoui.app">\n'
            )
            clean_manifest = base / "clean-manifest.xml"
            clean_manifest.write_text(
                manifest_header
                + '    <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                + '    <application android:allowBackup="false" android:label="MonoUI" />\n'
                + "</manifest>\n",
                encoding="utf-8",
            )
            clean_gradle = base / "clean-build.gradle.kts"
            clean_gradle.write_text(
                'plugins { id("com.android.application") }\n'
                "android {\n"
                "    buildFeatures {\n"
                "        aidl = false\n"
                "    }\n"
                "}\n"
                "dependencies {\n"
                "    // Zero runtime dependencies.\n"
                '    testImplementation("junit:junit:4.13.2")\n'
                '    testImplementation("org.json:json:20240303")\n'
                "}\n",
                encoding="utf-8",
            )
            clean_proguard = base / "clean-proguard.pro"
            clean_proguard.write_text(
                "# MainActivity keep\n"
                "-keep class com.monoui.app.MainActivity { *; }\n",
                encoding="utf-8",
            )

            def base_args(
                src=clean_src,
                manifest=clean_manifest,
                gradle=clean_gradle,
                proguard=clean_proguard,
            ):
                return [
                    "--src", str(src),
                    "--manifest", str(manifest),
                    "--gradle", str(gradle),
                    "--proguard", str(proguard),
                ]

            def write_manifest(name, body):
                manifest = base / name
                manifest.write_text(manifest_header + body, encoding="utf-8")
                return manifest

            proc = run_audit(base_args())
            combined = proc.stdout + proc.stderr
            if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
                report.ok(
                    "audit_play_safety clean minimal fixture passes",
                    "clean src/manifest/gradle/proguard accepted (path with space)",
                )
            else:
                report.fail(
                    "audit_play_safety clean minimal fixture passes",
                    f"exit {proc.returncode} output={combined.strip()[:260]!r}",
                )

            bad_src = base / "bad src"
            bad_src.mkdir()
            bad_files = {
                "BadShizuku.java": (
                    "class BadShizuku {\n"
                    "    // legacy shizuku bridge comment\n"
                    "}\n"
                ),
                "IPrivilege.java": "interface IPrivilegeService {}\n",
                "WriteSecure.java": (
                    'class WriteSecure { String p = "android.permission.WRITE_SECURE_SETTINGS"; }\n'
                ),
                "ShizukuGrantCls.java": 'class GrantCls { String g = "ShizukuGrant"; }\n',
                "PmGrant.java": 'class PmGrant { String c = "pm grant"; }\n',
                "ContentUpdate.java": 'class ContentUpdate { String c = "content update"; }\n',
                "BadExec.java": (
                    'class BadExec { void f() { Runtime.getRuntime().exec("sh -c id"); } }\n'
                ),
                "SpacedExec.java": (
                    'class SpacedExec { void f() { Runtime.getRuntime().exec ("sh -c id"); } }\n'
                ),
                "MultiExec.java": (
                    "class MultiExec {\n"
                    "  void f() {\n"
                    "    Runtime.getRuntime()\n"
                    '      .exec("sh -c id");\n'
                    "  }\n"
                    "}\n"
                ),
                "RawExec.java": (
                    'class RawExec { void f() { Runtime.exec("sh -c id"); } }\n'
                ),
                "ProcessSh.java": (
                    'class ProcessSh { void f() { new ProcessBuilder("sh", "-c", "id"); } }\n'
                ),
                "SpacedProcess.java": (
                    'class SpacedProcess { void f() { new ProcessBuilder ("sh", "-c", "id"); } }\n'
                ),
                "MultiProcess.java": (
                    "class MultiProcess {\n"
                    "  void f() {\n"
                    "    new ProcessBuilder(\n"
                    '      "sh", "-c", "id");\n'
                    "  }\n"
                    "}\n"
                ),
                "ShellPath.java": 'class ShellPath { String s = "/system/bin/sh"; }\n',
                "LiteralShell.java": (
                    'class LiteralShell { void f() { String a = "sh"; String b = "-c"; } }\n'
                ),
                "ContextInclude.java": (
                    "class ContextInclude { int f = 1; /* CONTEXT_INCLUDE_CODE */ }\n"
                ),
                "BindNls.java": (
                    'class BindNls { String p = "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"; }\n'
                ),
                "ExactAlarm.java": (
                    'class ExactAlarm { String p = "android.permission.SCHEDULE_EXACT_ALARM"; }\n'
                ),
                "LocationPerm.java": (
                    'class LocationPerm { String p = "ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION"; }\n'
                ),
                "ForegroundSvc.java": (
                    'class ForegroundSvc { String p = "android.permission.FOREGROUND_SERVICE_CAMERA"; }\n'
                ),
                "UnhardenedSax.java": (
                    "class UnhardenedSax { Object f() throws Exception { "
                    "return javax.xml.parsers.SAXParserFactory.newInstance(); } }\n"
                ),
                "UnhardenedDom.java": (
                    "class UnhardenedDom { Object f() throws Exception { "
                    "return javax.xml.parsers.DocumentBuilderFactory.newInstance(); } }\n"
                ),
            }
            for filename, content in bad_files.items():
                (bad_src / filename).write_text(content, encoding="utf-8")
            proc = run_audit(base_args(src=bad_src))
            expected = [
                "BadShizuku.java:2",
                "IPrivilege.java:1",
                "WriteSecure.java:1",
                "ShizukuGrantCls.java:1",
                "PmGrant.java:1",
                "ContentUpdate.java:1",
                "BadExec.java:1",
                "SpacedExec.java:1",
                "MultiExec.java:3",
                "RawExec.java:1",
                "ProcessSh.java:1",
                "SpacedProcess.java:1",
                "MultiProcess.java:3",
                "ShellPath.java:1",
                "LiteralShell.java:1",
                'literal "sh"',
                'literal "-c"',
                "ContextInclude.java:1",
                "BindNls.java:1",
                "ExactAlarm.java:1",
                "LocationPerm.java:1",
                "ForegroundSvc.java:1",
                "UnhardenedSax.java:1",
                "UnhardenedDom.java:1",
                "unhardened XML parsing",
            ]
            report_audit_failure(
                "audit_play_safety forbidden source patterns",
                proc,
                expected + ["RESULT: FAIL"],
            )

            empty_src = base / "empty-src"
            empty_src.mkdir()
            proc = run_audit(base_args(src=empty_src))
            report_audit_failure(
                "audit_play_safety empty source fails closed",
                proc,
                ["no .java files found", "RESULT: FAIL"],
            )

            bad_manifest = write_manifest(
                "bad-manifest.xml",
                '    <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                '    <uses-permission android:name="android.permission.INTERNET" />\n'
                '    <application android:allowBackup="false" android:label="Bad" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=bad_manifest))
            report_audit_failure(
                "audit_play_safety forbidden manifest INTERNET",
                proc,
                [
                    "FORBIDDEN MANIFEST",
                    "forbidden permission android.permission.INTERNET",
                    "RESULT: FAIL",
                ],
            )

            forbidden_permissions = [
                "android.permission.INTERNET",
                "android.permission.WRITE_SECURE_SETTINGS",
                "android.permission.QUERY_ALL_PACKAGES",
                "android.permission.BIND_ACCESSIBILITY_SERVICE",
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.REQUEST_DELETE_PACKAGES",
                "android.permission.RECEIVE_BOOT_COMPLETED",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
                "android.permission.SCHEDULE_EXACT_ALARM",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.FOREGROUND_SERVICE_CAMERA",
            ]
            all_failed = True
            for index, permission in enumerate(forbidden_permissions):
                manifest = write_manifest(
                    f"forbidden-{index}.xml",
                    '    <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                    f'    <uses-permission android:name="{permission}" />\n'
                    '    <application android:allowBackup="false" android:label="Bad" />\n'
                    "</manifest>\n",
                )
                proc = run_audit(base_args(manifest=manifest))
                combined = proc.stdout + proc.stderr
                if (
                    proc.returncode == 0
                    or f"forbidden permission {permission}" not in combined
                    or "RESULT: FAIL" not in combined
                ):
                    all_failed = False
                    report.fail(
                        f"audit_play_safety forbidden permission {permission}",
                        f"exit={proc.returncode} output={combined.strip()[:200]!r}",
                    )
            if all_failed:
                report.ok(
                    "audit_play_safety forbidden permission matrix",
                    "INTERNET, privileged, query-all, accessibility, media, delete, boot, FGS all fail",
                )

            spoof_manifest = write_manifest(
                "tools-name-spoof.xml",
                '    <uses-permission tools:name="android.permission.WRITE_SECURE_SETTINGS" '
                'android:name="android.permission.INTERNET" />\n'
                '    <application android:allowBackup="false" android:label="Bad" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=spoof_manifest))
            report_audit_failure(
                "audit_play_safety tools:name spoof",
                proc,
                ["FORBIDDEN MANIFEST", "forbidden permission android.permission.INTERNET"],
            )

            ignored_manifest = write_manifest(
                "tools-name-ignored.xml",
                '    <uses-permission tools:name="android.permission.INTERNET" '
                'android:name="android.permission.SET_WALLPAPER" />\n'
                '    <application android:allowBackup="false" android:label="Good" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=ignored_manifest))
            if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
                report.ok(
                    "audit_play_safety ignores tools namespace",
                    "tools:name INTERNET ignored when android:name is SET_WALLPAPER",
                )
            else:
                report.fail(
                    "audit_play_safety ignores tools namespace",
                    f"exit {proc.returncode} output={(proc.stdout + proc.stderr).strip()[:200]!r}",
                )

            backup_true = write_manifest(
                "backup-true.xml",
                '    <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                '    <application android:allowBackup="true" android:label="Bad" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=backup_true))
            report_audit_failure(
                "audit_play_safety allowBackup true",
                proc,
                ['android:allowBackup="false"', "RESULT: FAIL"],
            )

            backup_missing = write_manifest(
                "backup-missing.xml",
                '    <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                '    <application android:label="Bad" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=backup_missing))
            report_audit_failure(
                "audit_play_safety allowBackup missing",
                proc,
                ['android:allowBackup="false"', "RESULT: FAIL"],
            )

            backup_spoof = write_manifest(
                "backup-spoof.xml",
                '    <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                '    <application tools:allowBackup="false" android:label="Bad" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=backup_spoof))
            report_audit_failure(
                "audit_play_safety tools:allowBackup spoof",
                proc,
                ['android:allowBackup="false"', "RESULT: FAIL"],
            )

            missing_permission = write_manifest(
                "missing-permission.xml",
                '    <application android:allowBackup="false" android:label="Good" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=missing_permission))
            report_audit_failure(
                "audit_play_safety requires SET_WALLPAPER",
                proc,
                ["missing required android.permission.SET_WALLPAPER", "RESULT: FAIL"],
            )

            sdk23_extra = write_manifest(
                "sdk23-extra.xml",
                '    <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                '    <uses-permission-sdk-23 android:name="android.permission.READ_EXTERNAL_STORAGE" />\n'
                '    <application android:allowBackup="false" android:label="Bad" />\n'
                "</manifest>\n",
            )
            proc = run_audit(base_args(manifest=sdk23_extra))
            report_audit_failure(
                "audit_play_safety uses-permission-sdk-23 rejected",
                proc,
                ["forbidden permission android.permission.READ_EXTERNAL_STORAGE", "RESULT: FAIL"],
            )

            not_manifest = base / "not-manifest.xml"
            not_manifest.write_text(
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<notmanifest xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <application android:allowBackup="false" android:label="Bad" />\n'
                "</notmanifest>\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args(manifest=not_manifest))
            report_audit_failure(
                "audit_play_safety rejects non-manifest root",
                proc,
                ["manifest root element must be <manifest>", "RESULT: FAIL"],
            )

            clean_permissions = base / "clean-permissions.txt"
            clean_permissions.write_text(
                "package: com.monoui.app\n"
                "uses-permission: name='android.permission.SET_WALLPAPER'\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args() + ["--permissions-file", str(clean_permissions)])
            if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
                report.ok(
                    "audit_play_safety permissions file clean passes",
                    "SET_WALLPAPER only accepted",
                )
            else:
                report.fail(
                    "audit_play_safety permissions file clean passes",
                    f"exit={proc.returncode} output={(proc.stdout + proc.stderr).strip()[:200]!r}",
                )

            bad_permissions = base / "bad-permissions.txt"
            bad_permissions.write_text(
                "android.permission.SET_WALLPAPER: granted=true\n"
                "android.permission.INTERNET: granted=false\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args() + ["--permissions-file", str(bad_permissions)])
            report_audit_failure(
                "audit_play_safety permissions file forbidden fails",
                proc,
                ["forbidden permission android.permission.INTERNET", "RESULT: FAIL"],
            )

            empty_permissions = base / "empty-permissions.txt"
            empty_permissions.write_text("package: com.monoui.app\n", encoding="utf-8")
            proc = run_audit(base_args() + ["--permissions-file", str(empty_permissions)])
            report_audit_failure(
                "audit_play_safety empty permissions file fails closed",
                proc,
                ["no permission entries found", "RESULT: FAIL"],
            )

            for label, extra_permission in (
                ("shizuku", "moe.shizuku.manager.permission.API_V23"),
                ("custom", "com.example.CUSTOM_CAMERA_OVERRIDE"),
            ):
                non_android_permissions = base / f"bad-{label}-permissions.txt"
                non_android_permissions.write_text(
                    "package: com.monoui.app\n"
                    "uses-permission: name='android.permission.SET_WALLPAPER'\n"
                    f"uses-permission: name='{extra_permission}'\n",
                    encoding="utf-8",
                )
                proc = run_audit(
                    base_args() + ["--permissions-file", str(non_android_permissions)]
                )
                report_audit_failure(
                    f"audit_play_safety permissions file {label} extra fails",
                    proc,
                    [extra_permission, "RESULT: FAIL"],
                )
                dump_permissions = base / f"dumpsys-{label}-permissions.txt"
                dump_permissions.write_text(
                    "android.permission.SET_WALLPAPER: granted=true\n"
                    f"{extra_permission}: granted=true\n",
                    encoding="utf-8",
                )
                proc = run_audit(
                    base_args() + ["--permissions-file", str(dump_permissions)]
                )
                report_audit_failure(
                    f"audit_play_safety dumpsys {label} extra fails",
                    proc,
                    [extra_permission, "RESULT: FAIL"],
                )

            realistic_dumpsys_blocks = {
                "requested-restricted": (
                    "    requested permissions:\n"
                    "      android.permission.SET_WALLPAPER\n"
                    "      com.example.CUSTOM_CAMERA_OVERRIDE: restricted=true\n"
                    "    install permissions:\n"
                    "      android.permission.SET_WALLPAPER: granted=true, flags=[ USER_SET ]\n",
                    "com.example.CUSTOM_CAMERA_OVERRIDE",
                ),
                "install-flags": (
                    "    requested permissions:\n"
                    "      android.permission.SET_WALLPAPER\n"
                    "    install permissions:\n"
                    "      android.permission.SET_WALLPAPER: granted=true, flags=[ USER_SET ]\n"
                    "      moe.shizuku.manager.permission.API_V23: granted=true, flags=[ USER_SET ]\n",
                    "moe.shizuku.manager.permission.API_V23",
                ),
                "blank-line-separated": (
                    "    requested permissions:\n"
                    "      android.permission.SET_WALLPAPER\n"
                    "\n"
                    "      com.example.CUSTOM_CAMERA_OVERRIDE\n"
                    "    install permissions:\n"
                    "      android.permission.SET_WALLPAPER: granted=true\n",
                    "com.example.CUSTOM_CAMERA_OVERRIDE",
                ),
            }
            for label, (fixture_text, offending) in realistic_dumpsys_blocks.items():
                fixture = base / f"realistic-dumpsys-{label}.txt"
                fixture.write_text(fixture_text, encoding="utf-8")
                proc = run_audit(base_args() + ["--permissions-file", str(fixture)])
                report_audit_failure(
                    f"audit_play_safety realistic dumpsys {label} fails",
                    proc,
                    [offending, "RESULT: FAIL"],
                )

            realistic_clean = base / "realistic-dumpsys-clean.txt"
            realistic_clean.write_text(
                "    requested permissions:\n"
                "      android.permission.SET_WALLPAPER: restricted=true\n"
                "\n"
                "    install permissions:\n"
                "      android.permission.SET_WALLPAPER: granted=true, flags=[ USER_SET ]\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args() + ["--permissions-file", str(realistic_clean)])
            if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
                report.ok(
                    "audit_play_safety realistic dumpsys clean passes",
                    "restricted/flags metadata and blank lines accepted for SET_WALLPAPER",
                )
            else:
                report.fail(
                    "audit_play_safety realistic dumpsys clean passes",
                    f"exit={proc.returncode} output={(proc.stdout + proc.stderr).strip()[:220]!r}",
                )

            bad_gradle = base / "bad-build.gradle.kts"
            bad_gradle.write_text(
                'plugins { id("com.android.application") }\n'
                "android {\n"
                "    buildFeatures { aidl = true }\n"
                "}\n"
                "dependencies {\n"
                '    implementation("androidx.appcompat:appcompat:1.7.0")\n'
                '    testImplementation("com.github.bumptech.glide:glide:4.16.0")\n'
                "}\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args(gradle=bad_gradle))
            report_audit_failure(
                "audit_play_safety Gradle purity violations",
                proc,
                [
                    "aidl must be false",
                    "forbidden Gradle dependency configuration 'implementation'",
                    "forbidden testImplementation artifact com.github.bumptech.glide:glide:4.16.0",
                    "RESULT: FAIL",
                ],
            )

            api_gradle = base / "api-build.gradle.kts"
            api_gradle.write_text(
                'plugins { id("com.android.application") }\n'
                "dependencies {\n"
                '    api("androidx.annotation:annotation:1.3.0")\n'
                '    compileOnly("androidx.annotation:annotation:1.3.0")\n'
                '    testImplementation("junit:junit:4.13.2")\n'
                '    testImplementation("org.json:json:20240303")\n'
                "}\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args(gradle=api_gradle))
            report_audit_failure(
                "audit_play_safety Gradle api/compileOnly rejected",
                proc,
                [
                    "forbidden Gradle dependency configuration 'api'",
                    "forbidden Gradle dependency configuration 'compileOnly'",
                    "RESULT: FAIL",
                ],
            )

            clean_gradle_comments = base / "comments-build.gradle.kts"
            clean_gradle_comments.write_text(
                'plugins { id("com.android.application") }\n'
                "/* implementation(\"commented out\") */\n"
                "dependencies {\n"
                '    // implementation("also commented")\n'
                '    testImplementation("junit:junit:4.13.2")\n'
                '    testImplementation("org.json:json:20240303")\n'
                "}\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args(gradle=clean_gradle_comments))
            if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
                report.ok(
                    "audit_play_safety Gradle comments ignored",
                    "commented implementation lines do not false-positive",
                )
            else:
                report.fail(
                    "audit_play_safety Gradle comments ignored",
                    f"exit={proc.returncode} output={(proc.stdout + proc.stderr).strip()[:200]!r}",
                )

            bad_proguard = base / "bad-proguard.pro"
            bad_proguard.write_text(
                "-keep class com.monoui.app.MainActivity { *; }\n"
                "-keep class moe.shizuku.** { *; }\n",
                encoding="utf-8",
            )
            proc = run_audit(base_args(proguard=bad_proguard))
            report_audit_failure(
                "audit_play_safety ProGuard Shizuku rule rejected",
                proc,
                ["bad-proguard.pro:2", "forbidden Shizuku/privileged rule", "RESULT: FAIL"],
            )

            dummy_apk = base / "dummy.apk"
            dummy_apk.write_bytes(b"PK\x03\x04dummy")
            fake_sdk = base / "fake-sdk"
            fake_bt = fake_sdk / "build-tools" / "36.0.0"
            fake_bt.mkdir(parents=True)
            fake_aapt2 = fake_bt / "aapt2"
            fake_aapt2.write_text(
                "#!/usr/bin/env bash\n"
                'if [[ "${1:-}" == "dump" && "${2:-}" == "permissions" ]]; then\n'
                '  printf "package: com.monoui.app\\nuses-permission: name=\'android.permission.SET_WALLPAPER\'\\n"\n'
                "  exit 0\n"
                "fi\n"
                "exit 1\n",
                encoding="utf-8",
            )
            os.chmod(fake_aapt2, 0o755)
            proc = run_audit(
                base_args() + ["--root", str(base), "--apk", str(dummy_apk)],
                env_extra={"ANDROID_HOME": str(fake_sdk), "ANDROID_SDK_ROOT": str(fake_sdk)},
            )
            if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
                report.ok(
                    "audit_play_safety APK aapt2 audit passes",
                    "fake aapt2 dump with only SET_WALLPAPER accepted",
                )
            else:
                report.fail(
                    "audit_play_safety APK aapt2 audit passes",
                    f"exit={proc.returncode} output={(proc.stdout + proc.stderr).strip()[:240]!r}",
                )

            fake_aapt2.write_text(
                "#!/usr/bin/env bash\n"
                'if [[ "${1:-}" == "dump" && "${2:-}" == "permissions" ]]; then\n'
                '  printf "package: com.monoui.app\\n"\n'
                '  printf "uses-permission: name=\'android.permission.SET_WALLPAPER\'\\n"\n'
                '  printf "uses-permission: name=\'android.permission.INTERNET\'\\n"\n'
                "  exit 0\n"
                "fi\n"
                "exit 1\n",
                encoding="utf-8",
            )
            os.chmod(fake_aapt2, 0o755)
            proc = run_audit(
                base_args() + ["--root", str(base), "--apk", str(dummy_apk)],
                env_extra={"ANDROID_HOME": str(fake_sdk), "ANDROID_SDK_ROOT": str(fake_sdk)},
            )
            report_audit_failure(
                "audit_play_safety APK extra permission fails",
                proc,
                ["forbidden permission android.permission.INTERNET", "RESULT: FAIL"],
            )

            for label, extra_permission in (
                ("shizuku", "moe.shizuku.manager.permission.API_V23"),
                ("custom", "com.example.CUSTOM_CAMERA_OVERRIDE"),
            ):
                fake_aapt2.write_text(
                    "#!/usr/bin/env bash\n"
                    'if [[ "${1:-}" == "dump" && "${2:-}" == "permissions" ]]; then\n'
                    '  printf "package: com.monoui.app\\n"\n'
                    '  printf "uses-permission: name=\'android.permission.SET_WALLPAPER\'\\n"\n'
                    f'  printf "uses-permission: name=\'{extra_permission}\'\\n"\n'
                    "  exit 0\n"
                    "fi\n"
                    "exit 1\n",
                    encoding="utf-8",
                )
                os.chmod(fake_aapt2, 0o755)
                proc = run_audit(
                    base_args() + ["--root", str(base), "--apk", str(dummy_apk)],
                    env_extra={"ANDROID_HOME": str(fake_sdk), "ANDROID_SDK_ROOT": str(fake_sdk)},
                )
                report_audit_failure(
                    f"audit_play_safety APK {label} permission fails",
                    proc,
                    [extra_permission, "RESULT: FAIL"],
                )

            proc = run_audit(
                base_args() + ["--root", str(base), "--apk", str(base / "missing.apk")],
                env_extra={"ANDROID_HOME": str(fake_sdk), "ANDROID_SDK_ROOT": str(fake_sdk)},
            )
            report_audit_failure(
                "audit_play_safety missing APK fails closed",
                proc,
                ["APK not found", "RESULT: FAIL"],
            )

            empty_home = base / "empty-home"
            empty_home.mkdir()
            proc = run_audit(
                base_args() + ["--root", str(base), "--apk", str(dummy_apk)],
                env_extra={
                    "ANDROID_HOME": str(base / "missing-sdk"),
                    "ANDROID_SDK_ROOT": str(base / "missing-sdk"),
                    "HOME": str(empty_home),
                    "PATH": "/usr/bin:/bin",
                },
            )
            report_audit_failure(
                "audit_play_safety missing aapt2 fails closed",
                proc,
                ["aapt2 not found", "RESULT: FAIL"],
            )

            proc = run_audit(
                base_args() + ["--root", str(base), "--aab", str(base / "missing.aab")],
            )
            report_audit_failure(
                "audit_play_safety missing AAB fails closed",
                proc,
                ["AAB not found", "RESULT: FAIL"],
            )

            fake_aab = base / "fake.aab"
            with zipfile.ZipFile(fake_aab, "w") as archive:
                archive.writestr("base/manifest/AndroidManifest.xml", (
                    '<?xml version="1.0" encoding="utf-8"?>\n'
                    '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                    'package="com.monoui.app">\n'
                    '  <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                    '  <application android:allowBackup="false" android:label="MonoUI" />\n'
                    "</manifest>\n"
                ).encode("utf-8"))
                archive.writestr("base/dex/classes.dex", b"dex\n035\x00")
            proc = run_audit(
                base_args() + ["--root", str(base), "--aab", str(fake_aab)],
            )
            combined = proc.stdout + proc.stderr
            if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
                report.ok(
                    "audit_play_safety AAB manifest audit passes",
                    "valid AAB structure and SET_WALLPAPER/allowBackup false accepted",
                )
            else:
                report.fail(
                    "audit_play_safety AAB manifest audit passes",
                    f"exit={proc.returncode} output={combined.strip()[:240]!r}",
                )

            bad_aab = base / "bad.aab"
            with zipfile.ZipFile(bad_aab, "w") as archive:
                archive.writestr("base/manifest/AndroidManifest.xml", (
                    '<?xml version="1.0" encoding="utf-8"?>\n'
                    '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                    'package="com.monoui.app">\n'
                    '  <uses-permission android:name="android.permission.SET_WALLPAPER" />\n'
                    '  <uses-permission android:name="android.permission.INTERNET" />\n'
                    '  <application android:allowBackup="false" android:label="MonoUI" />\n'
                    "</manifest>\n"
                ).encode("utf-8"))
                archive.writestr("base/dex/classes.dex", b"dex\n035\x00")
            proc = run_audit(
                base_args() + ["--root", str(base), "--aab", str(bad_aab)],
            )
            report_audit_failure(
                "audit_play_safety AAB forbidden permission fails",
                proc,
                ["forbidden permission android.permission.INTERNET", "RESULT: FAIL"],
            )
    except Exception as exc:
        report.fail("audit_play_safety fixtures", f"harness error: {exc}")

    try:
        with tempfile.TemporaryDirectory(prefix="monoui-budget-layout-test.") as temp_dir:
            root = Path(temp_dir) / "project"
            apk_dir = root / "app" / "build" / "outputs" / "apk" / "release"
            apk_dir.mkdir(parents=True)
            apk = apk_dir / "app-release.apk"
            with zipfile.ZipFile(apk, "w") as archive:
                archive.writestr("AndroidManifest.xml", b"manifest")
            gradlew = root / "gradlew"
            clean_gradlew = (
                "#!/bin/sh\n"
                "echo '------------------------------------------------------------'\n"
                "echo \"releaseRuntimeClasspath - Runtime classpath of configuration 'releaseRuntimeClasspath'\"\n"
                "echo 'No dependencies'\n"
                "exit 0\n"
            )
            gradlew.write_text(clean_gradlew, encoding="utf-8")
            os.chmod(gradlew, 0o755)
            fake_home = root / "home"
            jdk_bin = fake_home / ".local" / "opt" / "jdk17" / "bin"
            jdk_bin.mkdir(parents=True)
            fake_java = jdk_bin / "java"
            fake_java.write_text(
                '#!/bin/sh\necho \'openjdk version "17.0.1"\' >&2\nexit 0\n',
                encoding="utf-8",
            )
            os.chmod(fake_java, 0o755)
            env = script_env()
            env["HOME"] = str(fake_home)
            env.pop("JAVA_HOME", None)

            def run_budget(extra=None):
                args = ["bash", str(budget_script), "--root", str(root)]
                if extra:
                    args.extend(extra)
                return subprocess.run(
                    args,
                    capture_output=True,
                    text=True,
                    timeout=60,
                    env=env,
                    check=False,
                )

            proc_clean = run_budget()
            clean_ok = (
                proc_clean.returncode == 0
                and "RESULT: PASS" in proc_clean.stdout
                and "forbidden_deps=0" in proc_clean.stdout
            )
            res_dir = root / "app" / "src" / "main" / "res"
            res_dir.mkdir(parents=True)
            target = root / "layout-target"
            target.mkdir()
            os.symlink(str(target), str(res_dir / "layout"))
            proc_link = run_budget()
            combined = proc_link.stdout + proc_link.stderr
            if (
                clean_ok
                and proc_link.returncode != 0
                and "forbidden res/layout symlink" in combined
                and "RESULT: FAIL" in combined
            ):
                report.ok(
                    "check_apk_budget symlink layout",
                    "clean temp root passes; res/layout symlink fails",
                )
            else:
                report.fail(
                    "check_apk_budget symlink layout",
                    f"clean_rc={proc_clean.returncode} link_rc={proc_link.returncode} output={combined.strip()[:200]!r}",
                )
            os.unlink(str(res_dir / "layout"))

            proc_tiny = run_budget(["--max-bytes", "10"])
            combined_tiny = proc_tiny.stdout + proc_tiny.stderr
            if (
                proc_tiny.returncode != 0
                and "at or above max-bytes 10" in combined_tiny
                and "RESULT: FAIL" in combined_tiny
            ):
                report.ok(
                    "check_apk_budget tiny byte cap fails",
                    "--max-bytes 10 rejects non-empty APK",
                )
            else:
                report.fail(
                    "check_apk_budget tiny byte cap fails",
                    f"exit={proc_tiny.returncode} output={combined_tiny.strip()[:200]!r}",
                )

            gradlew.write_text(
                "#!/bin/sh\n"
                "echo '+--- dev.rikka.shizuku:api:13.1.5'\n"
                "exit 0\n",
                encoding="utf-8",
            )
            os.chmod(gradlew, 0o755)
            proc_dep = run_budget()
            combined_dep = proc_dep.stdout + proc_dep.stderr
            forbidden_value = ""
            for line in proc_dep.stdout.splitlines():
                if line.startswith("forbidden_deps="):
                    forbidden_value = line.split("=", 1)[1].strip()
            if (
                proc_dep.returncode != 0
                and "RESULT: FAIL" in combined_dep
                and forbidden_value.isdigit()
                and int(forbidden_value) > 0
            ):
                report.ok(
                    "check_apk_budget runtime dependency fails",
                    f"shizuku runtime artifact rejected with forbidden_deps={forbidden_value}",
                )
            else:
                report.fail(
                    "check_apk_budget runtime dependency fails",
                    f"exit={proc_dep.returncode} forbidden={forbidden_value!r} output={combined_dep.strip()[:220]!r}",
                )
            gradlew.write_text(clean_gradlew, encoding="utf-8")
            os.chmod(gradlew, 0o755)
    except Exception as exc:
        report.fail("check_apk_budget symlink layout", f"harness error: {exc}")

    try:
        with tempfile.TemporaryDirectory(prefix="monoui-gate-xml-test.") as temp_dir:
            base = Path(temp_dir)

            def write_xml(name, tests, skipped=0, failures=0, errors=0):
                directory = base / name
                directory.mkdir()
                (directory / "TEST-fixture.xml").write_text(
                    '<?xml version="1.0" encoding="UTF-8"?>\n'
                    f'<testsuite name="Fixture" tests="{tests}" skipped="{skipped}" '
                    f'failures="{failures}" errors="{errors}"></testsuite>\n',
                    encoding="utf-8",
                )
                return directory

            def run_gate(directory):
                return subprocess.run(
                    ["bash", str(gate_script), "--check-test-results", str(directory)],
                    capture_output=True,
                    text=True,
                    timeout=30,
                    env=script_env(),
                    check=False,
                )

            proc = run_gate(write_xml("ok", 120))
            if (
                proc.returncode == 0
                and "RESULT: PASS" in proc.stdout
                and "120/120 executed" in proc.stdout
            ):
                report.ok(
                    "run_full_gate test stats accepts clean 120",
                    "120/120 executed, 0 skipped/failures/errors, baseline 120",
                )
            else:
                report.fail(
                    "run_full_gate test stats accepts clean 120",
                    f"exit {proc.returncode} output={proc.stdout.strip()[:200]!r}",
                )

            negative_cases = [
                ("skipped", (120, 1, 0, 0), "must have 0 skipped"),
                ("failures", (120, 0, 1, 0), "must have 0 failures"),
                ("errors", (120, 0, 0, 1), "must have 0 failures and 0 errors"),
                ("old 79 floor", (79, 0, 0, 0), "expected at least 120"),
                ("below baseline", (119, 0, 0, 0), "expected at least 120"),
            ]
            for label, values, expected_text in negative_cases:
                slug = label.replace(" ", "-")
                proc = run_gate(write_xml(slug, *values))
                combined = proc.stdout + proc.stderr
                if (
                    proc.returncode != 0
                    and "RESULT: FAIL" in combined
                    and expected_text in combined
                ):
                    report.ok(
                        f"run_full_gate test stats rejects {label}",
                        expected_text,
                    )
                else:
                    report.fail(
                        f"run_full_gate test stats rejects {label}",
                        f"exit {proc.returncode} output={combined.strip()[:200]!r}",
                    )
    except Exception as exc:
        report.fail("run_full_gate test stats", f"harness error: {exc}")


def run_python_script_health(report: Report) -> dict:
    report.category("Python script health")
    py_files = sorted(SKILLS_DIR.rglob("*.py"))
    if not py_files:
        report.fail("python scripts discovered", "none found")
    help_outputs = {}
    for py_file in py_files:
        rel = py_file.relative_to(ROOT)
        try:
            source = read_text(py_file)
        except Exception as exc:
            report.fail(f"python compile {rel}", f"read error: {exc}")
            continue
        try:
            compile(source, str(py_file), "exec")
            report.ok(f"python compile {rel}", "syntax OK")
        except SyntaxError as exc:
            report.fail(
                f"python compile {rel}",
                f"SyntaxError line {exc.lineno}: {exc.msg}",
            )
            continue
        if not re.search(r"\bargparse\b", source):
            continue
        try:
            proc = subprocess.run(
                [sys.executable, "-B", str(py_file), "--help"],
                capture_output=True,
                text=True,
                timeout=20,
                env=script_env(),
                cwd=str(py_file.parent),
                check=False,
            )
        except subprocess.TimeoutExpired:
            report.fail(f"python cli {rel}", "--help timed out")
            continue
        if proc.returncode == 0 and proc.stdout.strip():
            report.ok(f"python cli {rel}", "--help exit 0")
            help_outputs[py_file.name] = proc.stdout
        else:
            detail = (proc.stderr or proc.stdout).strip().splitlines()
            report.fail(
                f"python cli {rel}",
                f"--help exit {proc.returncode}: {detail[-1] if detail else 'no output'}",
            )
    return help_outputs


def main() -> int:
    report = Report()

    # ------------------------------------------------------------------
    # Discovery and naming
    # ------------------------------------------------------------------
    report.category("Discovery & naming")
    if not SKILLS_DIR.is_dir():
        report.fail("skills directory", f"missing {SKILLS_DIR}")
        print("\n== Summary ==\nRESULT: FAIL")
        return 1

    nested_git = []
    for dirpath, dirnames, _ in os.walk(SKILLS_DIR, followlinks=False):
        for dirname in dirnames:
            if dirname == ".git":
                nested_git.append(Path(dirpath) / dirname)
    if nested_git:
        for path in nested_git:
            report.fail("no nested .git directories", str(path.relative_to(ROOT)))
    else:
        report.ok("no nested .git directories", "clean")

    skill_dirs = sorted([p for p in SKILLS_DIR.iterdir() if p.is_dir()])
    if not skill_dirs:
        report.fail("skill directories discovered", "none found")
    for skill_dir in skill_dirs:
        if KEBAB_RE.fullmatch(skill_dir.name):
            report.ok(f"kebab-case directory {skill_dir.name}")
        else:
            report.fail(f"kebab-case directory {skill_dir.name}", "invalid folder name")
        skill_md = skill_dir / "SKILL.md"
        if skill_md.is_file():
            report.ok(f"SKILL.md present in {skill_dir.name}")
        else:
            report.fail(f"SKILL.md present in {skill_dir.name}", "missing SKILL.md")

    missing_custom = [
        name
        for name in CUSTOM_SKILLS
        if not (SKILLS_DIR / name / "SKILL.md").is_file()
    ]
    if missing_custom:
        report.fail("required custom MonoUI skills present", "missing: " + ", ".join(missing_custom))
    else:
        report.ok("required custom MonoUI skills present", ", ".join(CUSTOM_SKILLS))

    # ------------------------------------------------------------------
    # Validator self-tests and ColorMatrix contract
    # ------------------------------------------------------------------
    run_validator_self_tests(report)
    run_color_matrix_contract(report)
    run_mutability_contract(report)
    run_documentation_contracts(report)

    # ------------------------------------------------------------------
    # Frontmatter
    # ------------------------------------------------------------------
    report.category("Frontmatter")
    descriptions = {}
    texts = {}
    for skill_dir in skill_dirs:
        skill_md = skill_dir / "SKILL.md"
        if not skill_md.is_file():
            continue
        try:
            text = read_text(skill_md)
        except Exception as exc:
            report.fail(f"frontmatter {skill_dir.name}", f"read error: {exc}")
            continue
        texts[skill_dir.name] = text
        data, error = parse_frontmatter(text)
        if data is None:
            report.fail(f"frontmatter {skill_dir.name}", error or "invalid frontmatter")
            continue
        report.ok(f"frontmatter {skill_dir.name}", "--- blocks parsed")

        name = data.get("name")
        if not isinstance(name, str) or not name.strip():
            report.fail(f"name {skill_dir.name}", "missing or empty name")
        elif name.strip() != skill_dir.name:
            report.fail(f"name {skill_dir.name}", f"name {name!r} != folder {skill_dir.name!r}")
        else:
            report.ok(f"name {skill_dir.name}", name.strip())

        desc = data.get("description")
        if not isinstance(desc, str) or not desc.strip():
            report.fail(f"description {skill_dir.name}", "missing or empty description")
            descriptions[skill_dir.name] = ""
            continue
        desc = desc.strip()
        descriptions[skill_dir.name] = desc
        is_custom = skill_dir.name in CUSTOM_SKILLS
        max_len = 900 if is_custom else 1024
        if 80 <= len(desc) <= max_len:
            report.ok(
                f"description length {skill_dir.name}",
                f"{len(desc)} chars (80..{max_len})",
            )
        else:
            report.fail(
                f"description length {skill_dir.name}",
                f"{len(desc)} chars outside 80..{max_len}",
            )
        if is_custom:
            if "do not use" in desc.lower():
                report.ok(f"description exclusion {skill_dir.name}", "contains Do NOT use")
            else:
                report.fail(
                    f"description exclusion {skill_dir.name}",
                    "missing case-insensitive 'Do NOT use' phrase",
                )

    # ------------------------------------------------------------------
    # Progressive disclosure budgets
    # ------------------------------------------------------------------
    report.category("Progressive disclosure budgets")
    for skill_dir in skill_dirs:
        text = texts.get(skill_dir.name)
        if text is None:
            continue
        line_count = len(text.splitlines())
        word_count = len(text.split())
        if line_count <= 250 and word_count <= 2000:
            report.ok(
                f"budget {skill_dir.name}",
                f"{line_count} lines, {word_count} words (limits 250/2000)",
            )
        else:
            problems = []
            if line_count > 250:
                problems.append(f"{line_count} lines exceeds 250")
            if word_count > 2000:
                problems.append(f"{word_count} words exceeds 2000")
            report.fail(f"budget {skill_dir.name}", "; ".join(problems))

    # ------------------------------------------------------------------
    # Dead links and local path tokens in SKILL.md
    # ------------------------------------------------------------------
    report.category("Dead links")
    for skill_dir in skill_dirs:
        text = texts.get(skill_dir.name)
        if text is None:
            continue
        issues = []
        lines = text.splitlines()
        for lineno, line in enumerate(lines, 1):
            for match in MD_LINK_RE.finditer(line):
                target = match.group(1)
                if not markdown_link_resolves(target, skill_dir):
                    issues.append(f"line {lineno}: broken markdown link {target}")
            scrubbed = URL_RE.sub("", line)
            for match in PATH_TOKEN_RE.finditer(scrubbed):
                token = match.group(0).rstrip(".,;:!?")
                if not token:
                    continue
                if not path_token_resolves(token, skill_dir):
                    issues.append(f"line {lineno}: missing path {token}")
        if issues:
            seen = set()
            for issue in issues:
                if issue in seen:
                    continue
                seen.add(issue)
                report.fail(f"links {skill_dir.name}", issue)
        else:
            report.ok(f"links {skill_dir.name}", "all local links and paths resolve")

    # ------------------------------------------------------------------
    # Placeholder text scan across all .md under .agents/skills
    # ------------------------------------------------------------------
    report.category("Placeholder scan")
    md_files = sorted(SKILLS_DIR.rglob("*.md"))
    placeholder_failures = []
    for md_file in md_files:
        try:
            text = read_text(md_file)
        except Exception as exc:
            placeholder_failures.append(f"{md_file.relative_to(ROOT)}:0: read error: {exc}")
            continue
        rel = md_file.relative_to(ROOT)
        for lineno, line in enumerate(text.splitlines(), 1):
            for match in PLACEHOLDER_RE.finditer(line):
                placeholder_failures.append(
                    f"{rel}:{lineno}: forbidden marker {match.group(1)}"
                )
            for match in ANGLE_RE.finditer(line):
                token = match.group(0)
                if token in ("<init>", "<clinit>"):
                    continue
                placeholder_failures.append(
                    f"{rel}:{lineno}: angle placeholder {token}"
                )
    if placeholder_failures:
        for issue in placeholder_failures:
            report.fail("placeholder scan", issue)
    else:
        report.ok("placeholder scan", f"{len(md_files)} markdown files clean")

    # ------------------------------------------------------------------
    # Shell script hygiene
    # ------------------------------------------------------------------
    report.category("Script hygiene")
    sh_files = sorted(SKILLS_DIR.rglob("*.sh"))
    if not sh_files:
        report.fail("shell scripts discovered", "none found")
    for sh_file in sh_files:
        rel = sh_file.relative_to(ROOT)
        problems = []
        try:
            text = read_text(sh_file)
        except Exception as exc:
            report.fail("script hygiene", f"{rel}:1: read error: {exc}")
            continue
        lines = text.splitlines()
        if not lines or lines[0] != "#!/usr/bin/env bash":
            problems.append(f"{rel}:1: missing shebang '#!/usr/bin/env bash'")
        if "set -euo pipefail" not in text:
            problems.append(f"{rel}:1: missing 'set -euo pipefail'")
        if not os.access(sh_file, os.X_OK):
            problems.append(f"{rel}:1: not executable (missing chmod +x)")
        proc = subprocess.run(
            ["bash", "-n", str(sh_file)],
            capture_output=True,
            text=True,
            check=False,
        )
        if proc.returncode != 0:
            err_text = (proc.stderr or proc.stdout).strip()
            first_line = err_text.splitlines()[0] if err_text else "syntax error"
            problems.append(f"{rel}:1: bash -n failed: {first_line}")
        if problems:
            for problem in problems:
                report.fail("script hygiene", problem)
        else:
            report.ok(
                f"script {rel}",
                "shebang, strict mode, executable, bash -n",
            )

    # ------------------------------------------------------------------
    # Python script health, emulator CLI contract, runtime regressions
    # ------------------------------------------------------------------
    help_outputs = run_python_script_health(report)
    run_emulator_cli_contract(report, help_outputs)
    run_script_runtime_regressions(report)
    run_guardrail_regressions(report)

    # ------------------------------------------------------------------
    # Symlink integrity
    # ------------------------------------------------------------------
    report.category("Symlink integrity")
    try:
        canonical = SKILLS_DIR.resolve(strict=True)
    except (OSError, RuntimeError) as exc:
        report.fail("canonical skills realpath", str(exc))
        canonical = None

    internal_symlink_issues = []
    for dirpath, dirnames, filenames in os.walk(SKILLS_DIR, followlinks=False):
        for name in list(dirnames) + list(filenames):
            candidate = Path(dirpath) / name
            if candidate.is_symlink():
                try:
                    candidate.resolve(strict=True)
                except (OSError, RuntimeError) as exc:
                    internal_symlink_issues.append(
                        f"{candidate.relative_to(ROOT)}: {exc}"
                    )
    if internal_symlink_issues:
        for issue in internal_symlink_issues:
            report.fail("internal symlink", issue)
    else:
        report.ok("no circular or broken symlinks inside .agents/skills")

    alias_links = [ROOT / ".claude" / "skills", ROOT / ".opencode" / "skills"]
    for alias in alias_links:
        rel_alias = alias.relative_to(ROOT)
        if not os.path.lexists(alias):
            report.fail(f"discovery link {rel_alias}", "missing")
            continue
        try:
            resolved = alias.resolve(strict=True)
        except (OSError, RuntimeError) as exc:
            report.fail(f"discovery link {rel_alias}", f"broken or circular: {exc}")
            continue
        if alias.is_symlink():
            if canonical is not None and resolved == canonical:
                report.ok(
                    f"discovery link {rel_alias}",
                    f"symlink resolves to .agents/skills",
                )
            else:
                report.fail(
                    f"discovery link {rel_alias}",
                    f"resolves to {resolved}, expected {canonical}",
                )
        elif alias.is_dir():
            problems = []
            skill_names = [skill_dir.name for skill_dir in skill_dirs]
            for name in skill_names:
                entry = alias / name
                if not os.path.lexists(entry):
                    problems.append(f"missing per-skill link for {name}")
                    continue
                try:
                    entry_resolved = entry.resolve(strict=True)
                except (OSError, RuntimeError) as exc:
                    problems.append(f"broken or circular link {name}: {exc}")
                    continue
                expected = (SKILLS_DIR / name).resolve(strict=True)
                if entry_resolved != expected:
                    problems.append(
                        f"link {name} resolves to {entry_resolved}, expected {expected}"
                    )
            for entry in alias.iterdir():
                if entry.is_symlink() and entry.name not in skill_names:
                    problems.append(f"extra symlink {entry.name} is not a skill directory")
            if problems:
                for problem in problems:
                    report.fail(f"discovery link {rel_alias}", problem)
            else:
                report.ok(
                    f"discovery link {rel_alias}",
                    f"per-skill symlinks valid for {len(skill_names)} skills",
                )
        else:
            report.fail(f"discovery link {rel_alias}", "not a symlink or directory")

    # ------------------------------------------------------------------
    # Trigger disambiguation (frontmatter description scoring only)
    # ------------------------------------------------------------------
    report.category("Trigger disambiguation")
    for index, (prompt, expected, mode) in enumerate(ROUTING_CASES, 1):
        names = set(descriptions.keys()) | set(expected)
        scores = {
            name: score_skill(prompt, descriptions.get(name, ""))
            for name in names
        }
        if mode == "all":
            expected_ok = all(scores.get(name, 0) > 0 for name in expected)
        else:
            expected_ok = any(scores.get(name, 0) > 0 for name in expected)
        overall_max = max(scores.values()) if scores else 0
        expected_max = max(scores.get(name, 0) for name in expected)
        top_ok = overall_max > 0 and overall_max == expected_max
        top_names = sorted(
            name for name, value in scores.items() if value == overall_max and value > 0
        )
        if expected_ok and top_ok:
            report.ok(
                f"trigger[{index}] {prompt}",
                f"mode={mode}; expected={','.join(sorted(expected))}; "
                f"top={','.join(top_names)}; score={overall_max}",
            )
        else:
            reasons = []
            if not expected_ok:
                reasons.append("expected skill score missing")
            if not top_ok:
                reasons.append(
                    f"unexpected top or zero score (overall max {overall_max}, "
                    f"expected max {expected_max})"
                )
            nonzero = [
                f"{name}={value}"
                for name, value in sorted(scores.items(), key=lambda item: (-item[1], item[0]))
                if value > 0
            ]
            report.fail(
                f"trigger[{index}] {prompt}",
                f"mode={mode}; expected={','.join(sorted(expected))}; "
                f"nonzero={'; '.join(nonzero) if nonzero else 'none'}; "
                f"{'; '.join(reasons)}",
            )
    for index, (prompt, expected_winner, excluded) in enumerate(
        NEGATIVE_ROUTING_CASES, 1
    ):
        names = set(descriptions.keys()) | {expected_winner} | set(excluded)
        scores = {
            name: score_skill(prompt, descriptions.get(name, ""))
            for name in names
        }
        overall_max = max(scores.values()) if scores else 0
        top_names = sorted(
            name for name, value in scores.items() if value == overall_max and value > 0
        )
        expected_score = scores.get(expected_winner, 0)
        winner_ok = expected_score > 0 and expected_score == overall_max
        excluded_ok = all(
            scores.get(name, 0) < overall_max for name in excluded
        ) and not (set(excluded) & set(top_names))
        if winner_ok and excluded_ok:
            report.ok(
                f"negative-trigger[{index}] {prompt}",
                f"expected={expected_winner}; excluded={','.join(sorted(excluded))}; "
                f"top={','.join(top_names)}; score={overall_max}",
            )
        else:
            reasons = []
            if not winner_ok:
                reasons.append(
                    f"expected {expected_winner} to win (score {expected_score}, max {overall_max})"
                )
            if not excluded_ok:
                reasons.append(
                    f"excluded skills won or tied: {', '.join(sorted(excluded))}"
                )
            nonzero = [
                f"{name}={value}"
                for name, value in sorted(scores.items(), key=lambda item: (-item[1], item[0]))
                if value > 0
            ]
            report.fail(
                f"negative-trigger[{index}] {prompt}",
                f"expected={expected_winner}; excluded={','.join(sorted(excluded))}; "
                f"top={','.join(top_names)}; "
                f"nonzero={'; '.join(nonzero) if nonzero else 'none'}; "
                f"{'; '.join(reasons)}",
            )

    # ------------------------------------------------------------------
    # Summary
    # ------------------------------------------------------------------
    report.category("Summary")
    total = report.passed + report.failed
    print(f"PASS checks: {report.passed}, FAIL checks: {report.failed}, total: {total}")
    if report.failed == 0:
        print("RESULT: PASS")
        return 0
    print("RESULT: FAIL")
    return 1


if __name__ == "__main__":
    sys.exit(main())
