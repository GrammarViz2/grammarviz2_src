"""Tests for scripts/pr_check.py and review/checks.toml. Standard library only.

Run from the repository root:  python3 -B -m unittest discover -s review/tests -v
"""

from __future__ import annotations

import contextlib
import io
import re
import subprocess
import sys
import unittest
from types import SimpleNamespace
from unittest import mock
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))
sys.dont_write_bytecode = True  # keep scripts/ free of __pycache__

import pr_check as pc  # noqa: E402

KB = pc.load_checks(ROOT / "review" / "checks.toml")
FIXTURE = ROOT / "review" / "tests" / "fixtures" / "sample.diff"
README = ROOT / "review" / "README.md"

REQUIRED = ("id", "area", "title", "repos", "paths", "mistake", "caught_by", "seen",
            "rule", "why", "how", "kind")
CAUGHT_BY = {"validator", "reviewer", "author", "CI", "recheck", "audit", "maintainer",
             "not caught"}
# A public reference: repo#N with a short name from [repos], a commit SHA, or an audit
# finding id. A dated validator run or recheck is not public and does not count.
REF = re.compile(r"\b([\w-]+)#(\d+)\b|\b[0-9a-f]{7,40}\b|\b[A-Z]{1,4}-\d+\b")


def one_line_diff(path: str, line: str) -> str:
    return (f"diff --git a/{path} b/{path}\n--- a/{path}\n+++ b/{path}\n"
            f"@@ -1,0 +1,1 @@\n+{line}\n")


def new_file_diff(path: str, content: str) -> str:
    lines = content.rstrip("\n").split("\n")
    body = "".join(f"+{x}\n" for x in lines)
    return (f"diff --git a/{path} b/{path}\nnew file mode 100755\n--- /dev/null\n"
            f"+++ b/{path}\n@@ -0,0 +1,{len(lines)} @@\n{body}")


def any_repo(check: dict) -> str:
    repos = check["repos"]
    return next(iter(KB["repos"])) if "all" in repos else repos[0]


class KnowledgeBaseTest(unittest.TestCase):
    def test_entry_count_in_range(self):
        self.assertGreaterEqual(len(KB["check"]), 40)
        self.assertLessEqual(len(KB["check"]), 80)

    def test_ids_unique(self):
        ids = [c["id"] for c in KB["check"]]
        self.assertEqual(len(ids), len(set(ids)), [i for i in ids if ids.count(i) > 1])

    def test_required_fields_and_values(self):
        areas = {a["key"]: a["prefix"] for a in KB["areas"]}
        for c in KB["check"]:
            with self.subTest(c.get("id")):
                for f in REQUIRED:
                    self.assertIn(f, c)
                self.assertIn(c["area"], areas)
                self.assertRegex(c["id"], rf"^{areas[c['area']]}-\d+$")
                self.assertIn(c["kind"], pc.KINDS)
                self.assertIn(c["caught_by"], CAUGHT_BY)
                for r in c["repos"]:
                    self.assertTrue(r == "all" or r in KB["repos"], r)
                self.assertTrue(c["paths"])
                for f in ("mistake", "rule", "why", "how", "title"):
                    self.assertTrue(c[f].strip(), f)

    def test_every_entry_has_a_public_reference(self):
        for c in KB["check"]:
            with self.subTest(c["id"]):
                self.assertTrue(c["seen"])
                for item in c["seen"]:
                    self.assertRegex(item, REF)
                    self.assertNotRegex(item, r"(?i)\b(validator run|recheck) \d{4}-")
                    for name, _ in re.findall(r"\b([\w-]+)#(\d+)\b", item):
                        self.assertIn(name, KB["repos"], f"unknown repository name in {item!r}")

    def test_repeated_manual_mistakes_say_why_no_pattern(self):
        for c in KB["check"]:
            if c["kind"] == "manual" and len(c["seen"]) >= 2:
                with self.subTest(c["id"]):
                    self.assertTrue(c.get("why_manual", "").strip(),
                                    "a mistake seen twice is auto, or says why it cannot be")

    def test_auto_fields(self):
        for c in KB["check"]:
            if c["kind"] != "auto":
                self.assertNotIn("pattern", c, c["id"])
                continue
            with self.subTest(c["id"]):
                self.assertIn(c["on"], pc.ON_VALUES)
                self.assertIn("example", c)
                if c["on"] != "line-endings":
                    self.assertIn("pattern", c)

    def test_every_regex_compiles(self):
        for c in KB["check"]:
            if "pattern" in c:
                with self.subTest(c["id"]):
                    re.compile(c["pattern"], re.MULTILINE)


class ExampleTest(unittest.TestCase):
    """Each automatic check fires on its own example and stays quiet on its clean line."""

    def hits_for(self, check, diff_text):
        files = pc.parse_diff(diff_text)
        hits, _ = pc.run_auto(check, pc.touched_files(check, files, KB["exclude"]),
                                 lambda f: "\n".join(t for _, t in f.added) + "\n")
        return hits

    def test_examples(self):
        for c in KB["check"]:
            if c["kind"] != "auto":
                continue
            ex = c["example"]
            with self.subTest(c["id"]):
                self.assertTrue(pc.path_matches(ex["path"], c["paths"]),
                                f"example path {ex['path']} is outside the check's paths")
                self.assertFalse(pc.path_matches(ex["path"], KB["exclude"]))
                self.assertTrue(pc.applies_to_repo(c, any_repo(c)))
                if c["on"] == "added-lines":
                    self.assertTrue(self.hits_for(c, one_line_diff(ex["path"], ex["line"])))
                    self.assertIn("clean", c)
                    self.assertFalse(self.hits_for(c, one_line_diff(ex["path"], c["clean"])),
                                     f"clean line hits: {c['clean']!r}")
                elif c["on"] == "paths":
                    self.assertTrue(self.hits_for(c, new_file_diff(ex["path"], "x\n")))
                elif c["on"] == "whole-file":
                    self.assertTrue(self.hits_for(c, new_file_diff(ex["path"], ex["content"])))
                    self.assertFalse(self.hits_for(c, new_file_diff(ex["path"],
                                                                    c["clean_content"])))
                elif c["on"] == "line-endings":
                    crlf = (f"diff --git a/{ex['path']} b/{ex['path']}\n--- a/{ex['path']}\n"
                            f"+++ b/{ex['path']}\n@@ -1,2 +1,2 @@\n a\r\n-b\r\n+c\n")
                    self.assertTrue(self.hits_for(c, crlf))
                    kept = crlf.replace("+c\n", "+c\r\n")
                    self.assertFalse(self.hits_for(c, kept))


class GlobTest(unittest.TestCase):
    def test_globs(self):
        cases = [
            ("*.java", "src/main/java/A.java", True),
            ("*.java", "A.java", True),
            ("src/**.cpp", "src/a/b.cpp", True),
            ("src/**.cpp", "inst/src/b.cpp", False),
            ("src/main/**", "src/main/x/y.java", True),
            ("src/main/**/view/**", "src/main/java/net/view/A.java", True),
            ("CHANGELOG.md", "CHANGELOG.md", True),
            ("CHANGELOG.md", "docs/CHANGELOG.md", True),
            ("README.md", "README.md.bak", False),
            (".github/workflows/**", ".github/workflows/ci.yml", True),
            ("src/Makevars*", "src/Makevars.win", True),
            ("review/**", "review/checks.toml", True),
        ]
        for glob, path, want in cases:
            with self.subTest(glob=glob, path=path):
                self.assertEqual(pc.path_matches(path, [glob]), want)


class DiffParserTest(unittest.TestCase):
    def setUp(self):
        self.files = {f.path: f for f in pc.parse_diff(
            FIXTURE.read_bytes().decode("utf-8", errors="replace"))}

    def test_files_and_status(self):
        self.assertEqual(self.files["tools/old.txt"].status, "deleted")
        self.assertEqual(self.files["tools/run.sh"].status, "added")
        self.assertEqual(self.files["data/moved_after.txt"].status, "renamed")
        self.assertTrue(self.files["data/shot.png"].binary)

    def test_line_numbers(self):
        self.assertEqual(self.files["CHANGELOG.md"].added[0][0], 5)
        self.assertEqual([n for n, _ in self.files[".github/workflows/ci.yml"].added], [7, 8])

    def test_removed_line_starting_with_dashes_is_not_a_header(self):
        self.assertEqual(len(self.files), 7)
        self.assertNotIn("old dashes line", self.files)

    def test_crlf_kept(self):
        a = self.files["src/main/java/x/A.java"]
        self.assertEqual(a.removed_crlf, 1)
        self.assertGreater(a.context_crlf, 0)
        self.assertFalse(a.added[0][1].endswith("\r"))

    def test_expected_hits(self):
        hits, manual, _ = pc.evaluate(KB, list(self.files.values()), "GrammarViz")
        got = {(h.check_id, h.path, h.line) for h in hits}
        want = {
            ("DATING-1", "CHANGELOG.md", 5),
            ("FIXED-1", "CHANGELOG.md", 5),
            ("CI-1", ".github/workflows/ci.yml", 7),
            ("CI-1", ".github/workflows/ci.yml", 8),
            ("CI-4", "src/main/java/x/A.java", 3),
            ("CI-6", "tools/run.sh", 1),
            ("CI-8", "tools/run.sh", None),
            ("DOCS-3", "data/shot.png", None),
        }
        self.assertEqual(got, want)
        self.assertIn("DATING-3", {c["id"] for c in manual})

    def test_repo_filter(self):
        hits, _, _ = pc.evaluate(KB, list(self.files.values()), "jmotif-conformance")
        self.assertNotIn("CI-8", {h.check_id for h in hits})


class WrappedProseTest(unittest.TestCase):
    """A claim wrapped over two changelog lines is found once, at its first line."""

    def test_claim_across_a_line_break(self):
        diff = ("diff --git a/CHANGELOG.md b/CHANGELOG.md\n--- a/CHANGELOG.md\n"
                "+++ b/CHANGELOG.md\n@@ -1,0 +1,3 @@\n"
                "+- Unknown options: since the tools were\n"
                "+  added, every argument went to a list.\n"
                "+  The tools now reject them.\n")
        hits, _, _ = pc.evaluate(KB, pc.parse_diff(diff), "jmotif-sax")
        self.assertEqual([(h.check_id, h.line) for h in hits if h.check_id == "DATING-2"],
                         [("DATING-2", 1)])

    def test_code_is_not_joined(self):
        diff = ("diff --git a/src/main/java/A.java b/src/main/java/A.java\n"
                "--- a/src/main/java/A.java\n+++ b/src/main/java/A.java\n@@ -1,0 +1,2 @@\n"
                "+  @Parameter(names = { \"-d\" }, required =\n+      true)\n")
        hits, _, _ = pc.evaluate(KB, pc.parse_diff(diff), "jmotif-sax")
        self.assertFalse([h for h in hits if h.check_id == "CLI-5"])


def hits_of(check_id: str, path: str, line: str, repo: str = "GrammarViz") -> list:
    hits, _, _ = pc.evaluate(KB, pc.parse_diff(one_line_diff(path, line)), repo)
    return [h for h in hits if h.check_id == check_id]


class PatternCaseTest(unittest.TestCase):
    """Cases a validator found with synthetic diffs: misses and noise."""

    def test_sha_at_the_end_of_a_sentence(self):
        self.assertTrue(hits_of("DATING-5", "NEWS.md", "- Fixed in 4b2e5f4.", "jmotif-R"))
        self.assertFalse(hits_of("DATING-5", "NEWS.md", "- Version 1.0.8.abcdef1 is not a SHA.",
                                 "jmotif-R"))

    def test_noise_cases_stay_quiet(self):
        cases = [
            ("CLI-1", "src/main/java/net/seninp/gi/Params.java", "  @Parameter("),
            ("FIXED-1", "NEWS.md", "- Needs R-4.1 or later."),
            ("HYG-3", "README.md", "git clone git@github.com:jMotif/GI.git"),
            ("HYG-3", "CHANGELOG.md", "Co-Authored-By: Claude <noreply@anthropic.com>"),
        ]
        for cid, path, line in cases:
            with self.subTest(cid):
                self.assertFalse(hits_of(cid, path, line, "GI"), line)
        diff = new_file_diff("src/main/java/net/seninp/build/Tool.java", "class Tool {}\n")
        hits, _, _ = pc.evaluate(KB, pc.parse_diff(diff), "GI")
        self.assertNotIn("HYG-1", {h.check_id for h in hits})

    def test_finding_ids_still_hit(self):
        self.assertTrue(hits_of("FIXED-1", "NEWS.md", "- Rule strings (R-4).", "jmotif-R"))
        self.assertTrue(hits_of("HYG-3", "README.md", "mail jane.doe\x40mailhost.de", "GI"))

    def test_exclude_does_not_hide_privacy_checks(self):
        hits = hits_of("HYG-3", "review/checks.toml", "seen = [\"run on 192\x2e168.1.20\"]")
        self.assertTrue(hits)
        self.assertFalse(hits_of("DATING-1", "review/checks.toml", "since 2014 (abc1234)"))

    def test_knowledge_base_passes_its_own_privacy_checks(self):
        text = (ROOT / "review" / "checks.toml").read_text(encoding="utf-8")
        diff = new_file_diff("review/checks.toml", text)
        hits, _, _ = pc.evaluate(KB, pc.parse_diff(diff), "GrammarViz")
        self.assertEqual([h for h in hits if h.check_id in ("HYG-2", "HYG-3")], [])


class GhModeTest(unittest.TestCase):
    """--pr mode reads gh's output with CR bytes kept, so CI-4 can fire."""

    DIFF = (b"diff --git a/src/main/java/A.java b/src/main/java/A.java\n"
            b"--- a/src/main/java/A.java\n+++ b/src/main/java/A.java\n"
            b"@@ -1,2 +1,2 @@\n a\r\n-b\r\n+c\n")

    @staticmethod
    def fake_run(cmd, check=False, capture_output=False, text=False, **kw):
        if cmd[1:3] == ["pr", "diff"]:
            out = GhModeTest.DIFF
        else:
            out = b'{"headRefOid": "0123456789abcdef0123456789abcdef01234567", "title": "t"}'
        if text:  # what text mode would hand back: universal newlines
            out = out.decode("utf-8").replace("\r\n", "\n")
        return SimpleNamespace(stdout=out, returncode=0)

    def test_crlf_survives_the_gh_path(self):
        out = io.StringIO()
        with mock.patch.object(pc.subprocess, "run", self.fake_run), \
                contextlib.redirect_stdout(out):
            code = pc.main(["--repo", "GrammarViz2/grammarviz2_src", "--pr", "1"])
        self.assertEqual(code, 0)
        self.assertIn("CI-4", out.getvalue())

    def test_gh_failure_is_one_line(self):
        def failing(cmd, **kw):
            raise subprocess.CalledProcessError(1, cmd, stderr=b"HTTP 406: diff too large\n")
        err = io.StringIO()
        with mock.patch.object(pc.subprocess, "run", failing), contextlib.redirect_stderr(err):
            code = pc.main(["--repo", "GrammarViz2/grammarviz2_src", "--pr", "1"])
        self.assertEqual(code, 2)
        self.assertEqual(err.getvalue().count("\n"), 1)
        self.assertIn("diff too large", err.getvalue())


class CommandLineTest(unittest.TestCase):
    def run_main(self, *args):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = pc.main(list(args))
        return code, out.getvalue()

    def test_offline_diff_exits_0_without_strict(self):
        code, out = self.run_main("--diff", str(FIXTURE), "--repo-name", "GrammarViz")
        self.assertEqual(code, 0)
        self.assertIn("Automatic hits", out)
        self.assertIn("- [ ] DATING-3", out)

    def test_strict_exits_1_on_a_hit(self):
        code, _ = self.run_main("--diff", str(FIXTURE), "--repo-name", "GrammarViz", "--strict")
        self.assertEqual(code, 1)

    def test_missing_diff_file_is_one_line(self):
        err = io.StringIO()
        with contextlib.redirect_stderr(err):
            code = pc.main(["--diff", str(FIXTURE) + ".missing", "--repo-name", "GrammarViz"])
        self.assertEqual(code, 2)
        self.assertEqual(err.getvalue().count("\n"), 1)
        self.assertIn("cannot read --diff", err.getvalue())

    def test_list_equals_readme(self):
        _, listing = self.run_main("--list")
        text = README.read_text(encoding="utf-8")
        m = re.search(r"<!-- BEGIN pr_check --list -->\n(.*?)<!-- END pr_check --list -->",
                      text, re.S)
        self.assertIsNotNone(m, "README lacks the generated list markers")
        self.assertEqual(m.group(1), listing,
                         "review/README.md is stale: paste `scripts/pr_check.py --list` "
                         "between the markers")


if __name__ == "__main__":
    unittest.main()
