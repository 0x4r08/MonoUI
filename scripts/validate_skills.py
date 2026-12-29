#!/usr/bin/env python3
"""Validate the MonoUI agent skills ecosystem using only Python 3 stdlib."""

from __future__ import annotations

import json
import os
import re
import subprocess
import sys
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
    escaped = False
    for ch in value[1:]:
        if escaped:
            escaped = False
            continue
        if ch == "\\":
            escaped = True
            continue
        if ch == '"':
            return True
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
            return True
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
        if line.strip() == "" or line.lstrip().startswith("#"):
            i += 1
            continue
        match = re.match(r"^([A-Za-z0-9_-]+):(?:\s*(.*))?$", line)
        if not match:
            return None, f"unparseable frontmatter line {i + 2}"
        key = match.group(1)
        rest = (match.group(2) or "").strip()
        i += 1
        if rest.startswith(">") or rest.startswith("|"):
            style = rest[0]
            chomp = rest[1:].strip()
            if chomp not in ("", "-", "+"):
                return None, f"unsupported block scalar indicator on line {i + 1}"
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
            try:
                value = json.loads(collected)
            except Exception:
                inner = collected[1:-1] if len(collected) >= 2 and collected.endswith('"') else collected[1:]
                value = inner.replace('\\"', '"').replace("\\n", "\n").replace("\\\\", "\\")
            data[key] = str(value).strip()
            continue
        if rest.startswith("'"):
            collected = rest
            while not single_quote_closed(collected) and i < len(block):
                collected += " " + block[i].strip()
                i += 1
            inner = collected[1:-1] if len(collected) >= 2 and collected.endswith("'") else collected[1:]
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
