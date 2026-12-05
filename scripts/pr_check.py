#!/usr/bin/env python3
"""Check a pull request against the review knowledge base in review/checks.toml.

Usage:
  pr_check.py --repo OWNER/NAME --pr N           # reads the PR with `gh`
  pr_check.py --diff FILE --repo-name jmotif-sax # an offline unified diff
  pr_check.py --list                             # entries by area, as Markdown

It prints the automatic hits (check id, file, line, matched text), then the
manual checks whose paths the PR touches, as a checklist. It exits 0 unless
--strict is given and an automatic check hit. Standard library only.
"""

from __future__ import annotations

import argparse
import fnmatch
import json
import re
import subprocess
import sys
import tomllib
from dataclasses import dataclass, field
from pathlib import Path

DEFAULT_CHECKS = Path(__file__).resolve().parent.parent / "review" / "checks.toml"
ON_VALUES = ("added-lines", "paths", "whole-file", "line-endings")
KINDS = ("auto", "manual")
MAX_TEXT = 120
# Files whose added lines are matched across one line break as well.
PROSE_SUFFIXES = (".md", ".Rd", ".rst", ".txt", "NEWS")


@dataclass
class FileDiff:
    path: str
    status: str = "modified"  # added, deleted, renamed, modified
    binary: bool = False
    added: list[tuple[int, str]] = field(default_factory=list)  # (line number, raw text)
    removed_crlf: int = 0
    context_crlf: int = 0


@dataclass
class Hit:
    check_id: str
    path: str
    line: int | None
    text: str


# ---------------------------------------------------------------- diff parsing


def _strip_prefix(p: str) -> str:
    p = p.strip()
    if p.startswith('"') and p.endswith('"'):
        p = p[1:-1]
    if p.startswith(("a/", "b/")):
        p = p[2:]
    return p


def parse_diff(text: str) -> list[FileDiff]:
    """Parse a unified diff as `git diff` or `gh pr diff` prints it.

    Lines are split on LF only, so a trailing CR stays on the line; that is
    how a CRLF file shows up, and the line-endings check needs it. Hunk bodies
    are read by the counts in their headers, so a removed line that starts
    with "--" is not taken for a file header.
    """
    files: list[FileDiff] = []
    cur: FileDiff | None = None
    new_line = old_left = new_left = 0
    for raw in text.split("\n"):
        if old_left > 0 or new_left > 0:
            tag, body = raw[:1], raw[1:]
            if tag == "+":
                cur.added.append((new_line, body))
                new_line += 1
                new_left -= 1
            elif tag == "-":
                cur.removed_crlf += body.endswith("\r")
                old_left -= 1
            elif tag == "\\":
                pass  # "\ No newline at end of file"
            else:  # context; some tools drop the space on empty lines
                cur.context_crlf += body.endswith("\r")
                new_line += 1
                old_left -= 1
                new_left -= 1
            continue
        line = raw.rstrip("\r")
        if line.startswith("diff --git "):
            m = re.match(r'diff --git ("?a/.+?"?) ("?b/.+"?)$', line)
            cur = FileDiff(path=_strip_prefix(m.group(2)) if m else line.split()[-1])
            files.append(cur)
        elif cur is None or line.startswith("\\"):
            continue
        elif line.startswith("@@"):
            m = re.match(r"@@ -\d+(?:,(\d+))? \+(\d+)(?:,(\d+))? @@", line)
            if m:
                old_left = int(m.group(1) if m.group(1) is not None else 1)
                new_line = int(m.group(2))
                new_left = int(m.group(3) if m.group(3) is not None else 1)
        elif line.startswith("new file mode"):
            cur.status = "added"
        elif line.startswith("deleted file mode"):
            cur.status = "deleted"
        elif line.startswith("rename to "):
            cur.status = "renamed"
            cur.path = line[len("rename to "):]
        elif line.startswith(("Binary files ", "GIT binary patch")):
            cur.binary = True
        elif line.startswith("+++ ") and line[4:] != "/dev/null":
            cur.path = _strip_prefix(line[4:])
    return files


# ---------------------------------------------------------------- globs


def glob_to_regex(glob: str) -> re.Pattern[str]:
    """Compile a path glob. `**` spans directories, `*` and `?` stay within one.

    A glob without a slash matches the file name at any depth, as in .gitignore.
    """
    if "/" not in glob:
        glob = "**/" + glob
    out = []
    i = 0
    while i < len(glob):
        c = glob[i]
        if glob.startswith("**/", i):
            out.append("(?:.*/)?")
            i += 3
        elif glob.startswith("**", i):
            out.append(".*")
            i += 2
        elif c == "*":
            out.append("[^/]*")
            i += 1
        elif c == "?":
            out.append("[^/]")
            i += 1
        else:
            out.append(re.escape(c))
            i += 1
    return re.compile("".join(out) + r"\Z")


def path_matches(path: str, globs: list[str]) -> bool:
    return any(glob_to_regex(g).match(path) for g in globs)


# ---------------------------------------------------------------- knowledge base


def load_checks(path: Path = DEFAULT_CHECKS) -> dict:
    with open(path, "rb") as fh:
        return tomllib.load(fh)


def applies_to_repo(check: dict, repo_name: str) -> bool:
    repos = check.get("repos", ["all"])
    return "all" in repos or repo_name in repos


def touched_files(check: dict, files: list[FileDiff], exclude: list[str]) -> list[FileDiff]:
    """Files the check reads. A check with `all_paths = true` ignores `exclude`."""
    if check.get("all_paths"):
        exclude = []
    return [
        f for f in files
        if path_matches(f.path, check["paths"]) and not path_matches(f.path, exclude)
    ]


def _clip(s: str) -> str:
    s = s.strip()
    return s if len(s) <= MAX_TEXT else s[: MAX_TEXT - 3] + "..."


def run_auto(check: dict, files: list[FileDiff], whole_file) -> tuple[list[Hit], list[str]]:
    """Return the hits of one automatic check and notes on what it could not read."""
    hits: list[Hit] = []
    notes: list[str] = []
    on = check["on"]
    rx = re.compile(check["pattern"], re.MULTILINE) if check.get("pattern") else None
    for f in files:
        if on == "paths":
            if f.status != "deleted" and rx.search(f.path):
                hits.append(Hit(check["id"], f.path, None, f.status))
        elif on == "added-lines":
            lines = [(n, t.rstrip("\r")) for n, t in f.added]
            prose = f.path.endswith(PROSE_SUFFIXES)
            for i, (n, text) in enumerate(lines):
                m = rx.search(text)
                if not m and prose and i + 1 < len(lines) and lines[i + 1][0] == n + 1:
                    # Prose wraps: "since the tools were / added" spans two lines.
                    joined = text + " " + lines[i + 1][1].lstrip()
                    m = rx.search(joined)
                    if m and not (m.start() < len(text) < m.end()):
                        m = None  # the match lies in the next line alone
                if m:
                    hits.append(Hit(check["id"], f.path, n, _clip(text)))
        elif on == "whole-file":
            if f.status == "deleted" or f.binary:
                continue
            content = whole_file(f)
            if content is None:
                notes.append(f"{check['id']}: {f.path} not read (pass --tree DIR)")
                continue
            m = rx.search(content)
            if m:
                line = content.count("\n", 0, m.start()) + 1
                hits.append(Hit(check["id"], f.path, line, _clip(m.group(0)) or check["title"]))
        elif on == "line-endings":
            had_crlf = f.removed_crlf + f.context_crlf > 0
            lf_lines = [n for n, t in f.added if not t.endswith("\r")]
            if had_crlf and lf_lines:
                hits.append(Hit(check["id"], f.path, lf_lines[0],
                                f"{len(lf_lines)} added LF line(s) in a CRLF file"))
    return hits, notes


def added_file_text(f: FileDiff) -> str | None:
    """The whole text of a file the diff adds; None for other files."""
    if f.status != "added":
        return None
    return "\n".join(t.rstrip("\r") for _, t in f.added) + "\n"


def evaluate(kb: dict, files: list[FileDiff], repo_name: str, whole_file=added_file_text):
    """Return (hits, manual checks that apply, notes)."""
    exclude = kb.get("exclude", [])
    hits: list[Hit] = []
    manual: list[dict] = []
    notes: list[str] = []
    for check in kb["check"]:
        if not applies_to_repo(check, repo_name):
            continue
        touched = touched_files(check, files, exclude)
        if not touched:
            continue
        if check["kind"] == "auto":
            h, n = run_auto(check, touched, whole_file)
            hits.extend(h)
            notes.extend(n)
        else:
            manual.append(check)
    return hits, manual, notes


# ---------------------------------------------------------------- output


def group_hits(hits: list[Hit]) -> list[tuple[str, str, list[int | None], str]]:
    """One group per check and file: (check id, path, line numbers, first matched text)."""
    groups: dict[tuple[str, str], list[Hit]] = {}
    for h in hits:
        groups.setdefault((h.check_id, h.path), []).append(h)
    return [(cid, path, [h.line for h in hs], hs[0].text) for (cid, path), hs in groups.items()]


def render_report(kb: dict, files, repo_name, label, hits, manual, notes) -> str:
    by_id = {c["id"]: c for c in kb["check"]}
    added = sum(len(f.added) for f in files)
    groups = group_hits(hits)
    out = [f"pr_check: {label} ({repo_name}): {len(files)} files, {added} added lines, "
           f"{len(kb['check'])} entries in the knowledge base", ""]
    out.append(f"Automatic hits ({len(hits)} lines in {len(groups)} check-file pairs)")
    if not groups:
        out.append("  none")
    for cid, path, lines, text in groups:
        where = f"{path}:{lines[0]}" if lines[0] else path
        more = ""
        if len(lines) > 1:
            shown = ", ".join(str(n) for n in lines[1:6])
            more = f"  (also lines {shown}{', ...' if len(lines) > 6 else ''})"
        out.append(f"  {cid:<10} {where}  {text}{more}")
    if groups:
        out.append("")
        out.append("  What each hit asks for:")
        for cid in dict.fromkeys(g[0] for g in groups):
            out.append(f"  {cid:<10} {by_id[cid]['rule']}")
    out.append("")
    out.append(f"Manual checks for the touched paths ({len(manual)})")
    if not manual:
        out.append("  none")
    for c in manual:
        out.append(f"  - [ ] {c['id']}: {c['rule']}")
        out.append(f"        How: {c['how']}")
    if notes:
        out.append("")
        out.append("Not checked")
        out.extend(f"  {n}" for n in notes)
    return "\n".join(out) + "\n"


def render_list(kb: dict) -> str:
    """The entries by area, as Markdown. review/README.md carries this output."""
    out = []
    for area in kb["areas"]:
        entries = [c for c in kb["check"] if c["area"] == area["key"]]
        if not entries:
            continue
        out.append(f"### {area['title']} ({len(entries)})")
        out.append("")
        out.append("| id | kind | seen | rule |")
        out.append("|---|---|---|---|")
        for c in entries:
            rule = c["rule"].replace("|", "\\|")
            out.append(f"| {c['id']} | {c['kind']} | {len(c['seen'])} | {rule} |")
        out.append("")
    return "\n".join(out).rstrip("\n") + "\n"


# ---------------------------------------------------------------- gh access


def _gh(*args: str) -> str:
    """Run gh and return its output with CR bytes kept.

    Text mode would translate CRLF to LF and hide CRLF files from the
    line-endings check, so the output is read as bytes and decoded here.
    """
    out = subprocess.run(["gh", *args], check=True, capture_output=True).stdout
    return out.decode("utf-8", errors="replace")


def repo_name_for(kb: dict, slug: str) -> str:
    for name, s in kb["repos"].items():
        if s.lower() == slug.lower():
            return name
    sys.exit(f"pr_check: {slug} is not in [repos] of the knowledge base")


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--repo", help="OWNER/NAME on GitHub (with --pr)")
    ap.add_argument("--pr", type=int, help="pull request number (with --repo)")
    ap.add_argument("--diff", help="read a unified diff from FILE ('-' for stdin)")
    ap.add_argument("--repo-name", help="short repository name, e.g. jmotif-sax (with --diff)")
    ap.add_argument("--tree", help="checkout of the PR head, for whole-file checks")
    ap.add_argument("--checks", default=str(DEFAULT_CHECKS), help="knowledge base TOML")
    ap.add_argument("--strict", action="store_true", help="exit 1 if any automatic check hits")
    ap.add_argument("--list", action="store_true", help="print the entries by area and exit")
    args = ap.parse_args(argv)

    kb = load_checks(Path(args.checks))
    if args.list:
        sys.stdout.write(render_list(kb))
        return 0

    head_sha = None
    if args.pr is not None:
        if not args.repo:
            ap.error("--pr needs --repo OWNER/NAME")
        repo_name = repo_name_for(kb, args.repo)
        try:
            diff_text = _gh("pr", "diff", str(args.pr), "--repo", args.repo)
            view = json.loads(_gh("pr", "view", str(args.pr), "--repo", args.repo,
                                  "--json", "headRefOid,title"))
        except (OSError, subprocess.CalledProcessError) as e:
            err = getattr(e, "stderr", None) or b""
            msg = err.decode("utf-8", errors="replace").strip().splitlines()
            print(f"pr_check: gh failed for {args.repo}#{args.pr}: {msg[-1] if msg else e}",
                  file=sys.stderr)
            return 2
        head_sha = view["headRefOid"]
        label = f"{args.repo}#{args.pr} at {head_sha[:7]}: {view['title']}"
    elif args.diff:
        if not args.repo_name:
            ap.error("--diff needs --repo-name")
        if args.repo_name not in kb["repos"]:
            ap.error(f"unknown --repo-name {args.repo_name}; known: {', '.join(kb['repos'])}")
        repo_name = args.repo_name
        if args.diff == "-":
            diff_text = sys.stdin.buffer.read().decode("utf-8", errors="replace")
        else:
            try:
                diff_text = Path(args.diff).read_bytes().decode("utf-8", errors="replace")
            except OSError as e:
                print(f"pr_check: cannot read --diff {args.diff}: {e.strerror}", file=sys.stderr)
                return 2
        label = args.diff
    else:
        ap.error("give --repo and --pr, or --diff and --repo-name, or --list")

    files = parse_diff(diff_text)

    def whole_file(f: FileDiff) -> str | None:
        if args.tree:
            p = Path(args.tree) / f.path
            return p.read_bytes().decode("utf-8", errors="replace") if p.is_file() else None
        if head_sha:
            try:
                return _gh("api", "-H", "Accept: application/vnd.github.raw",
                           f"repos/{args.repo}/contents/{f.path}?ref={head_sha}")
            except subprocess.CalledProcessError:
                return None
        return added_file_text(f)

    hits, manual, notes = evaluate(kb, files, repo_name, whole_file)
    sys.stdout.write(render_report(kb, files, repo_name, label, hits, manual, notes))
    return 1 if args.strict and hits else 0


if __name__ == "__main__":
    sys.exit(main())
