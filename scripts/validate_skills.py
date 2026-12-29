#!/usr/bin/env python3
"""Validate the MonoUI agent skills ecosystem using only Python 3 stdlib."""

from __future__ import annotations

import json
import os
import re
import subprocess
import sys
import tempfile
import urllib.parse
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SKILLS_DIR = ROOT / ".agents" / "skills"

CUSTOM_SKILLS = (
    "monoui-zero-bloat-java",
    "android-monet-oem-compat",
    "shizuku-ipc-hardening",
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
        "Add setThemedIcons to Shizuku UserService",
        {"shizuku-ipc-hardening"},
        "all",
    ),
    (
        "Support Android 12 accent_color and Samsung One UI",
        {"android-monet-oem-compat"},
        "all",
    ),
    (
        "Check if APK size or dependencies regressed",
        {"monoui-zero-bloat-java"},
        "all",
    ),
    (
        "Run hostile pre-release review before tagging v1.2.0",
        {"adversarial-android-review"},
        "all",
    ),
    (
        "Test foldable layout on API 36 emulator via ADB",
        {"injecting-input-and-state", "android-emulator-skill"},
        "any",
    ),
    (
        "Fix MainActivity rotation crash when applying Monet theme",
        {"monoui-zero-bloat-java", "android-monet-oem-compat"},
        "all",
    ),
    (
        "Why did content update return exit 0 but icons didn't change?",
        {"shizuku-ipc-hardening"},
        "all",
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
]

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
        match = re.match(r"^([A-Za-z0-9_-]+):(?:\s*(.*))?$", line)
        if not match:
            return None, f"unparseable frontmatter line {line_no}"
        key = match.group(1)
        if key in data:
            return None, f"duplicate frontmatter key {key!r} on line {line_no}"
        rest = (match.group(2) or "").strip()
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
                collected += " " + block[i].strip()
                i += 1
            if not single_quote_closed(collected):
                return None, f"unclosed single-quoted value for key {key!r} on line {line_no}"
            inner = collected[1:-1]
            data[key] = inner.replace("''", "'").strip()
            continue
        collected = rest
        while i < len(block) and (block[i].startswith(" ") or block[i].startswith("\t")) and block[i].strip() != "":
            collected += " " + block[i].strip()
            i += 1
        data[key] = collected.strip()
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


def score_skill(prompt: str, description: str) -> int:
    prompt_tokens = tokenize(prompt)
    description_tokens = tokenize(description)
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
    "log_monitor.py": ["--package", "--tag", "--priority", "--grep", "--clear"],
    "screen_mapper.py": ["--verbose", "--json", "--serial"],
    "navigator.py": [
        "--find-text",
        "--find-id",
        "--find-class",
        "--index",
        "--tap",
        "--enter-text",
        "--tap-at",
    ],
    "gesture.py": ["--swipe", "--scroll", "--duration"],
    "keyboard.py": ["--key", "--text"],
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
mod.perform_swipe("emu-test", "up", 300)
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
        report.ok("gesture mocked swipe/scroll", "up swipe and --scroll right executed")
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "gesture mocked swipe/scroll",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    navigator_harness = f"""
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
sys.argv = ["navigator.py", "--find-text", "Hex", "--tap", "--enter-text", "FFFFFF", "--serial", "emu-test"]
mod.main()
tap = ["shell", "input", "tap", "321", "654"]
text = ["shell", "input", "text", "FFFFFF"]
assert tap in calls, calls
assert text in calls, calls
print("NAVIGATOR_OK")
"""
    proc = run_python_harness(navigator_harness)
    if proc.returncode == 0 and "NAVIGATOR_OK" in proc.stdout:
        report.ok("navigator mocked tap/enter-text", "tap and text calls executed")
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "navigator mocked tap/enter-text",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

    log_harness = f"""
import contextlib, importlib.util, io, pathlib, sys, types
script_dir = pathlib.Path({script_dir_json})
common = types.ModuleType("common")
common.resolve_serial = lambda serial=None: "emu-test"
common.run_adb_command = lambda cmd, serial=None, check=True: types.SimpleNamespace(stdout="", returncode=0)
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
print("LOG_OK")
"""
    proc = run_python_harness(log_harness)
    if proc.returncode == 0 and "LOG_OK" in proc.stdout:
        report.ok("log_monitor python grep", "only matching lines emitted without pipe args")
    else:
        detail = (proc.stderr or proc.stdout).strip().splitlines()
        report.fail(
            "log_monitor python grep",
            detail[-1] if detail else f"exit {proc.returncode}",
        )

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
            env["PATH"] = str(platform_tools) + os.pathsep + env.get("PATH", "")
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
                "[6/6]" in combined
                and "Summary" in combined
                and "No devices connected or emulators booted" in combined
            ):
                report.ok(
                    "emu_health_check zero devices",
                    "warns and reaches Summary under pipefail",
                )
            else:
                report.fail(
                    "emu_health_check zero devices",
                    f"did not reach Summary with zero devices (exit {proc.returncode})",
                )
    except Exception as exc:
        report.fail("emu_health_check zero devices", f"harness error: {exc}")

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
    except Exception as exc:
        report.fail("emulator_manage missing emulator", f"harness error: {exc}")

    screen_mapper_harness = f"""
import contextlib, importlib.util, io, json, pathlib, sys, types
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
        SKILLS_DIR / "shizuku-ipc-hardening" / "scripts" / "audit_shizuku_ipc.sh"
    )
    live_manifest = ROOT / "app" / "src" / "main" / "AndroidManifest.xml"
    try:
        proc = subprocess.run(
            ["bash", str(audit_script)],
            capture_output=True,
            text=True,
            timeout=30,
            env=script_env(),
            cwd=str(ROOT),
            check=False,
        )
    except Exception as exc:
        report.fail("audit_shizuku_ipc live pass", f"harness error: {exc}")
    else:
        if proc.returncode == 0 and "RESULT: PASS" in proc.stdout:
            report.ok("audit_shizuku_ipc live pass", "RESULT: PASS")
        else:
            detail = (proc.stderr or proc.stdout).strip().splitlines()
            report.fail(
                "audit_shizuku_ipc live pass",
                f"exit {proc.returncode}: {detail[-1] if detail else 'no output'}",
            )
    try:
        with tempfile.TemporaryDirectory(prefix="monoui-audit-test.") as temp_dir:
            src = Path(temp_dir) / "bad src"
            src.mkdir()
            (src / "Bad.java").write_text(
                'class Bad { void f() { Runtime.getRuntime().exec("sh -c id"); } }\n',
                encoding="utf-8",
            )
            (src / "Spaced.java").write_text(
                'class Spaced { void f() { Runtime.getRuntime().exec ("sh -c id"); } }\n',
                encoding="utf-8",
            )
            (src / "Multi.java").write_text(
                'class Multi {\n  void f() {\n    Runtime.getRuntime()\n      .exec("sh -c id");\n  }\n}\n',
                encoding="utf-8",
            )
            (src / "RawExec.java").write_text(
                'class RawExec { void f() { Runtime.exec("sh -c id"); } }\n',
                encoding="utf-8",
            )
            (src / "LiteralShell.java").write_text(
                'class LiteralShell { void f() { String a = "sh"; String b = "-c"; } }\n',
                encoding="utf-8",
            )
            proc = subprocess.run(
                [
                    "bash",
                    str(audit_script),
                    "--src",
                    str(src),
                    "--manifest",
                    str(live_manifest),
                ],
                capture_output=True,
                text=True,
                timeout=30,
                env=script_env(),
                check=False,
            )
            required = [
                "Bad.java:1",
                "Spaced.java:1",
                "Multi.java:3",
                "RawExec.java:1",
                "LiteralShell.java:1",
            ]
            missing = [item for item in required if item not in proc.stdout]
            if (
                proc.returncode != 0
                and not missing
                and "RESULT: FAIL" in proc.stdout
                and 'literal "sh"' in proc.stdout
                and 'literal "-c"' in proc.stdout
            ):
                report.ok(
                    "audit_shizuku_ipc negative fixtures",
                    "spaced, multiline, Runtime.exec, literal sh/-c, spaces in path all fail nonzero",
                )
            else:
                report.fail(
                    "audit_shizuku_ipc negative fixtures",
                    f"exit {proc.returncode}, missing={missing}",
                )

            clean_src = Path(temp_dir) / "clean"
            clean_src.mkdir()
            bad_manifest = Path(temp_dir) / "bad-manifest.xml"
            bad_manifest.write_text(
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                'package="com.monoui.app">\n'
                '    <uses-permission android:name="android.permission.INTERNET" />\n'
                '    <application android:allowBackup="false" android:label="Bad" />\n'
                "</manifest>\n",
                encoding="utf-8",
            )
            proc = subprocess.run(
                [
                    "bash",
                    str(audit_script),
                    "--src",
                    str(clean_src),
                    "--manifest",
                    str(bad_manifest),
                ],
                capture_output=True,
                text=True,
                timeout=30,
                env=script_env(),
                check=False,
            )
            if (
                proc.returncode != 0
                and "FORBIDDEN MANIFEST" in proc.stdout
                and "forbidden permission android.permission.INTERNET" in proc.stdout
                and "RESULT: FAIL" in proc.stdout
            ):
                report.ok(
                    "audit_shizuku_ipc forbidden manifest",
                    "INTERNET permission fails nonzero",
                )
            else:
                report.fail(
                    "audit_shizuku_ipc forbidden manifest",
                    f"exit {proc.returncode}, output={proc.stdout.strip()[:200]!r}",
                )
    except Exception as exc:
        report.fail("audit_shizuku_ipc negative fixtures", f"harness error: {exc}")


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
