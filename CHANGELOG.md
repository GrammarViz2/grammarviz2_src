# Changelog

All notable changes to GrammarViz2 are documented here.
This project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

Master builds as `3.0.8-SNAPSHOT` until the next release, so a local `mvn install` of
master cannot be mistaken for the released jar.

### Fixed
- **Fat jar logs INFO.** `grammarviz2-*-jar-with-dependencies.jar` had no Logback
  configuration, so Logback fell back to DEBUG and the CLIs printed jmotif-sax's discord-search
  debug lines. The jar now carries an INFO configuration in the same console format
  (`src/assembly/logback.xml`, added by a custom assembly descriptor). The library jar on
  Maven Central still carries none. `-Dlogback.configurationFile=<file>` overrides it.

## [3.0.7] — 2026-12-04

### Fixed
- **RRA with RePair never exited.** `GrammarVizAnomaly -alg RRA -g REPAIR` (and `RRAPRUNED`)
  printed its discords and then hung: the parallel SAX pool's threads are not daemons and were
  never shut down. Every `ParallelSAXImplementation` is now shut down after use. The GUI no
  longer leaks two pool threads on every RePair run.
- **`-o` accepts an absolute prefix.** The output prefix was always appended to the working
  directory, so an absolute path failed with `FileNotFoundException`. A relative prefix still
  resolves against the working directory.
- **`--help` and the bare commands.** `GrammarVizAnomaly -h` threw an exception instead of
  printing the usage text. `TS2SequiturGrammar` printed its usage text and then threw a
  `NullPointerException`, with no arguments and with `-h`. Both now print the usage and exit.
- **Release content:** `density_curve.txt` (1.6 MB, written by the GUI while testing #71) was
  committed to the repository root and shipped in the 3.0.6 source. It is removed.

### Changed
- The GUI's grammar option reads "RePair", the spelling used across the stack (was "Re-Pair").
- **Dependencies:** jmotif-gi 2.1.1. Its `GIAlgorithm.toString()` returns "RePair", so the
  CLI usage text lists `-g` values as `[Sequitur, RePair]`.

## [3.0.6] — 2026-12-03

### Added
- **GUI: progress while guessing parameters.** While the parameter guesser samples the
  window/PAA/alphabet grid, a progress bar next to the **Stop!** button counts grid points
  (`done / total`), and the chart shows a wait cursor. Both clear when the guess finishes,
  fails or is stopped.
- **GUI: Guess explains itself.** Pressing **Guess** now shows what the guesser does: it
  tries every window/PAA/alphabet in the ranges, prunes each grammar to the rules needed to
  cover the selected interval, and keeps the one that prunes to the fewest rules while meeting
  the cover threshold. The popup ties this to MDL and Kolmogorov (algorithmic) complexity, then
  lists the next steps. It replaces the old one-line warning.
- **RRA span-cache budget:** `--span_cache_mb` on `GrammarVizAnomaly` and
  `RRAImplementation.series2RRAAnomalies(..., Random, spanCacheMb)` cap the cache's memory
  (default 256 MiB, `0` disables it). The cache grows only to what the search needs; when the
  cap is reached, new spans are computed on every call. Results are identical for every
  setting. The README lists search times for several budgets.

### Performance
- **RRA: each span is z-normalized once.** One RRA search compares the same grammar spans
  many times, and every comparison copied both spans, PAA-reduced the longer one and
  z-normalized both. `RRAImplementation` now caches each span per compared length for the
  whole search. The arithmetic is unchanged, so discords, NN distances and distance-call
  counts are bit-identical; the search is 2.1--2.5× faster on stdb_308, mitdbx_108 and
  dutch_power (`w=100, p=4, a=4`, RePair; 6.5 s → 3.0 s on dutch_power). ecg0606 is too
  short to gain (0.08 s → 0.14 s).

### Changed
- **Dependencies:** jmotif-sax 2.0.3 (HOT-SAX and brute-force discord search consider the last
  window; HOT-SAX is about 3× faster with identical results), MigLayout 11.5.2 (was 5.2), and
  minor and patch updates of the Maven plugins and libraries.
- **Build:** the code passes PMD 7.17 ahead of the plugin bump.

## [3.0.5] — 2026-12-02

### Fixed
- **GUI: timeseries chart no longer starves the layout.** JFreeChart 1.5.x raised
  `ChartPanel`'s default preferred size from 680×420 to 1024×768, so after the 3.0.2
  upgrade the chart rows out-claimed the rule tables, workflow bar, and log pane. All four
  `ChartPanel` construction sites now pin the 1.0.x-era 680×420 preferred size and let
  MigLayout's fill/grow do the actual sizing (completes the 3.0.2-era table-viewport cap,
  which fixed the same regression from the tables' side).
- **CLI: `findRRASampled` / `findRRAExperiment` honor `--gi`** — the parameter-grid
  sampler hardcoded `GIAlgorithm.REPAIR`, silently ignoring `--gi SEQUITUR`.

### Changed
- **Dependencies:** jmotif-sax bumped **2.0.1 → 2.0.2** and jmotif-gi **2.0.1 → 2.1.0**
  (Sequitur state is per-grammar now; `MovieMaker` no longer calls the deprecated
  `SAXRule.reset()`).
- **Dependencies:** `com.apporiented:hierarchical-clustering` replaced by the maintained
  drop-in fork **`net.seninp:hierarchical-clustering` 2.0.0** (same Java packages).
- **CI:** removed the source-install of jmotif-sax/jmotif-gi from all workflows — the
  pom's pinned versions resolve from Central, so the source-built jars were never used
  (CI silently tested against different dependency code than local builds).
- **CI/security:** workflows default to a read-only `GITHUB_TOKEN`; Maven Central
  429/503 responses are retried; weekly Dependabot updates; `SECURITY.md` with private
  vulnerability reporting; a repo-hygiene check keeps build output and IDE files out.

### Removed
- `data/anomaly_pruned.gpx` and `data/anomaly_pruned.csv` (a raw personal GPS track).
  The *Daily commute* benchmark, `data/anomaly_pruned_hilbert_curve_4Sequitur.csv`, stays.

## [3.0.4] — 2026-07-22

Memory and allocation lean-down for long series and deep grammars.

### Added
- **`TestRRAMemoryLean`** — smoke tests on ECG and Dutch-power subsamples.

### Changed
- **RRA discord search** — precomputed rule-occurrence index (once per discord), sort
  indices instead of cloning all `RuleInterval`s, reuse exclusion-band `HashSet`.
- **RRA normalized distance** — thread-local scratch buffers for subsequence extraction,
  in-place z-norm, and Euclidean distance (drops per-call `copyOfRange` / `znorm` arrays).
- **`RRAIntervalBuilder.BuildResult`** — single-pass interval + coverage construction for CLI
  export (drops redundant `computePointCoverage` call).

### Fixed
- **GUI memory retention** — null `model.chartData` on reload; cancel orphan RRA worker on
  reload/discretize; cap log pane at 2000 lines; clear `PackedRulesPanel` on chart replacement.

## [3.0.3] — 2026-07-22

RRA anomaly discovery hardening: fixes zero NN distances, interval accounting drift,
and GUI/CLI path inconsistencies surfaced by dual-model code audits.

### Added
- **`RRAIntervalBuilder`** — canonical candidate-interval construction (clone grammar
  intervals, point-coverage array, filtered uncovered gaps).
- **`RRAValidation`** — shared discord validity gate (finite positive NN distance, minimum
  length, valid position).
- **Regression tests:** `TestRRACrossDataset` (7 dataset/algorithm/param scenarios),
  `TestRRAValidation`, `TestRRAMultiDiscordOverlap`, `TestAnomalyCandidateFilter`,
  `TestSampledPointPool`, `TestRRATierBConformance` (jmotif-conformance tier-B pins).

### Changed
- **RRA search semantics aligned with saxpy / jmotif-R** — start-index neighbor exclusion
  (not full-interval overlap), symmetric multi-discord mark `[start−length, end)`, stable
  frequency-only sort (no start tie-break); retains validation and zero-distance guards.
- **Zero-gap filter** — `max(2, paa_size)` via `filterZeroIntervalsForAnomalySearch` /
  `RRAIntervalBuilder.fromGrammarRules(..., paaSize)`.
- **GUI anomaly finder** delegates to `series2RRAAnomalies` instead of a hand-rolled outer
  loop (single RNG lifecycle, shared validation).
- **CLI `findRRA` / `findRRAPruned`** and tinker tools route interval construction through
  `RRAIntervalBuilder`.

### Fixed
- **Zero NN distances in the anomaly table** — filter one-point boundary gaps; reject
  duplicate-subsequence discords (NN distance ≤ 0); use raw distance when z-normalization is
  degenerate (std below threshold).
- **Uncovered-gap rule IDs (`-1`, `-2`)** — displayed as `uncovered gap #N` in the anomaly
  table; single-point artifacts no longer rank as top anomalies.
- **Tier-B cross-language drift** — restored saxpy/jmotif-R registry and sort semantics so
  Java passes `jmotif-conformance` `rra_discord` cases (ecg0606 w100/w120).
- **Sampled/experiment CLI paths** — `findRRAPruned` was called with PAA and alphabet
  arguments swapped in `findRRASampled` / `findRRAExperiment`.
- **GUI infinite loop on RRA exception** — replaced duplicate outer loop; empty grammar
  guard added.
- **`PaperDiscordFinder` / `SamplerAnomaly`** — no longer mutate grammar-owned intervals in
  place or double-add zero-gap candidates.
- **`RRAValidation`** — rejects non-finite NN distances (NaN/Infinity).
- **Experiment/sampled CLI paths** — guard empty parameter grids and fall back to the full
  sample pool when no point meets the 0.99 coverage threshold (avoids `IndexOutOfBoundsException`
  on `res.get(0)` / `resCovered.get(0)`).

## [3.0.2] — 2026-07-22

GUI modernization and concurrency hardening: retires deprecated/abandoned UI
dependencies, refactors the MVC wiring, and makes long GUI workflows safe on the
Swing event-dispatch thread (EDT). No changes to the command line or output formats.

### Changed
- **Dependencies:** dropped the abandoned **SwingX** (`swingx-all` 1.6.5-1, unmaintained
  since 2011) — the rule/anomaly tables now use plain `javax.swing.JTable`; upgraded
  **JFreeChart 1.0.19 → 1.5.6** (maintained line; drops the old `jcommon` transitive
  dependency, `org.jfree.ui.*` → `org.jfree.chart.ui.*`, `ChartUtilities` → `ChartUtils`).
- **MVC event wiring:** replaced the deprecated `java.util.Observable`/`Observer`
  (deprecated since Java 9) with a typed `GrammarVizListener` and a thread-safe
  `GrammarVizMessageBoard` (composition instead of inheritance), and centralized all view
  UI updates on the Swing event-dispatch thread.
- **Logging hygiene:** routed stray `System.out`/`System.err`/`printStackTrace` through
  SLF4J and removed dead commented-out debug prints across the GUI/view/model classes
  (intentional CLI output and the GUI startup banner unchanged).
- **Build / CI:** added a **PMD + SpotBugs** quality gate (`-Pquality`); dropped the
  orphaned SonarCloud "Build and analyze" job (no `SONAR_TOKEN`, no Sonar badge).

### Fixed
- **Anomaly search no longer freezes the GUI.** The RRA discord search runs on a
  `SwingWorker` off the event-dispatch thread; progress streams to the log pane live, a
  wait cursor is shown, and the UI stays responsive (browse rules/charts/tabs) while the
  results are computed.
- **Workflow concurrency.** Load, discretize, prune, and cluster run on background
  `SwingWorker`s with a single-flight `workflowBusy` latch; toolbar buttons stay disabled
  until each operation completes. `handleMessage()` no longer re-enables buttons while a
  long operation is still in flight.
- **Parameter guesser** is single-flight and terminable: a `GuessPhase` state machine,
  session-scoped sampling context, and EDT-marshalled sampler callbacks prevent overlapping
  guess runs, infinite cancel waits, and off-EDT Swing updates. Selection is clamped to
  series bounds; the guesser dialog resets its cancel flag before each display.
- **Anomaly worker guards** are chart-aware: a stale search on a replaced chart no longer
  blocks load/discretize or a new search on the current chart; duplicate searches on the
  same chart are still rejected.
- **Prune/cluster stale-chart guards:** `done()` skips pane refresh when the session chart
  was replaced mid-operation; `endLongOperation()` still restores cursor and buttons.
- **Rule-length histogram** on an empty or R0-only grammar shows an info dialog instead
  of crashing on sort/index; the panel title is reset when there is nothing to show.
- **Rule-density file write** runs on a named daemon thread from a defensive copy of the
  coverage array (large/slow disk writes no longer block the EDT).
- **Save Chart** always saves the time-series chart, not the histogram view left active
  after "Show histogram".
- **Duplicate Exit menu listener** registration removed (one clean shutdown path).
- **Rule-density guard**, CLI nearest-neighbour loop bound, `--bounds` validation, and
  pruned-RRA aliasing fixes.
- **`getZeroIntervals()`** no longer drops trailing or all-zero coverage runs.
- **Rule/anomaly table sizing** after the SwingX removal: capped the preferred viewport
  height so the tables panel no longer over-claims vertical space from the neighbouring
  chart and workflow rows.

## [3.0.1] — 2026-07-09

Stack alignment release: no application behavior changes.

### Changed
- **Dependencies:** `jmotif-sax` and `jmotif-gi` **2.0.0 → 2.0.1**; SLF4J **2.0.9**,
  Logback **1.3.14** (`runtime` scope), JUnit **`test`** scope.
- **JaCoCo** **0.8.13 → 0.8.15** (JDK 25/26); stop excluding the `view` package now
  covered by unit tests (`TestGrammarReductor`, `TestParamsSampler*`).
- **CI / publish:** clone and `mvn install` SAX + GI from source before build/deploy
  (until `jmotif-sax` 2.0.1 is on Maven Central).
- **CI:** drop the orphaned SonarCloud "Build and analyze" job (no `SONAR_TOKEN`,
  no Sonar badge/usage); remove `sonar.*` properties from `pom.xml`.

### Added
- README link to [jmotif-conformance](https://github.com/jMotif/jmotif-conformance).

## [3.0.0] — 2026-06-30

Modernization + correctness release: upgrades to the jMotif 2.0.0 line, moves the
build to Java 21, and fixes a cluster of long-standing defects in the GUI
"Guess parameters" (automated SAX parameter selection) workflow.

### Added
- **`CHANGELOG.md`** (this file).
- **Coverage-aware parameter selection.** The guesser now selects, among the sampled
  (window, PAA, alphabet) points, those whose pruned grammar covers at least the user's
  **minimal rule-cover threshold**, and returns the most concise of those — instead of
  ignoring coverage entirely. (`GrammarvizParamsSampler.selectBest`)
- **User feedback when sampling cannot satisfy the request:**
  - `SAMPLING_BELOW_THRESHOLD` — best params applied, but no point reached the cover
    threshold; an informational dialog tells the user which params were used instead.
  - `SAMPLING_FAILED` — no usable parameters (empty grid or sampler error); a warning
    dialog suggests widening the ranges, and the "Guess" button is reset.
  (`GrammarvizChartPanel`)
- **Input validation on the guesser dialog.** Invalid ranges (MIN > MAX, non-positive
  step, empty interval, alphabet outside [2, 20], cover outside [0, 1]) are rejected with
  a message and the dialog stays open for correction. (`GrammarvizGuesserDialog`,
  `GrammarvizGuesserPane.saveValues`)
- **Test coverage for the grammar reductor and parameter selector** (previously almost
  none — only one `TestRulePruner` in jmotif-gi and zero in this repo):
  - `TestGrammarReductor` (9) — contract tests against the public jmotif-gi 2.0.0 reductor
    API GrammarViz depends on: the byte-cost model (`computeGrammarSize`/`computeRuleSize`),
    the coverage primitives (`computeCover`/`isCovered`/`hasEmptyRanges`/`updateRanges`,
    including the `isCovered() ⟺ coverage==1.0` invariant behind the P1 fix), pruning
    size + idempotence, and an end-to-end `RulePruner.sample()` golden test on a bundled
    series for both Sequitur and RePair.
  - `TestParamsSamplerGrid` (5) — the extracted pure grid scan (`sampleGrid`): inclusive
    MAX bounds, multi-step coverage, PAA>window skip, degenerate→empty, and bad-alphabet
    point skipped (not fatal).
  - `TestParamsSamplerSelection` (6) — the selection core (`selectBest`): empty, threshold
    filter, fallback, deterministic tie-break, covered-beats-uncovered, full-tie stability.
  Suite total: **26 tests** (was 6).

### Fixed
- **Guesser dialog edits were silently discarded.** The dialog populated its fields from
  the session but never read them back; the OK handler was a no-op (`// set params`). All
  typed window/PAA/alphabet ranges, steps, interval, and cover threshold were dropped, so
  the sampler always ran the hardcoded default grid. The OK handler now commits and
  validates the fields into the session via the new `saveValues()`.
  (`GrammarvizGuesserDialog`, `GrammarvizGuesserPane`)
- **Coverage threshold had no effect.** `minimalCoverThreshold` was shown in the dialog but
  never read by the sampler; selection ranked purely by rule-reduction. Now filtered by
  `getCoverage() >= threshold` (see Added). (`GrammarvizParamsSampler`)
- **Silent UI hang on an empty/degenerate grid.** When the sampling grid produced no points
  (e.g. a short selected interval), `res.get(0)` threw inside a `Future` whose result was
  never read, so the exception was swallowed and the executor was never shut down —
  `awaitTermination` blocked for the full 10 minutes with the button stuck on "Stop!".
  Now: the grid is guarded (empty → `SAMPLING_FAILED`), `call()` is wrapped so it always
  fires a terminal event, and the executor is `shutdown()` right after submit so
  `awaitTermination` returns promptly. The same unguarded `res.get(0)` on the
  interrupt/Stop path is fixed too. (`GrammarvizParamsSampler`, `GrammarvizChartPanel`)
- **Maximum range bounds were exclusive.** The sampling loops used `<`, so the user's typed
  MAX (window/PAA/alphabet) was never actually evaluated. Now `<=` (inclusive).
  (`GrammarvizParamsSampler`)
- **One bad parameter point aborted the whole grid.** A `SAXException` from a single
  `RulePruner.sample()` call (e.g. an out-of-range alphabet) previously propagated and
  killed the run; such points are now logged and skipped. (`GrammarvizParamsSampler`)
- **Shared static Swing widgets in the guesser pane.** The dialog's text fields/labels were
  `static final` although a new pane is constructed on every invocation; they are now
  instance fields, removing a cross-instance aliasing hazard.
  (`GrammarvizGuesserPane`)

### Changed
- **Extracted `GrammarvizParamsSampler.sampleGrid(...)`** as a pure, Swing-free static method
  (the grid loop formerly inline in `call()`), so the sampling behavior is unit-testable.
  Behavior is unchanged; `call()` now delegates to it.
- **Dependencies:** `jmotif-sax` 1.2.0 → **2.0.0**, `jmotif-gi` 1.1.0 → **2.0.0**
  (the aligned, Maven-Central 2.0.0 line). No source changes were required — the existing
  code compiles unchanged against the 2.0.0 API.
- **Build:** Java target `1.8` → **`<release>21`**; maven-compiler 3.8.0 → 3.13.0,
  surefire 2.22.2 → 3.2.5, jacoco 0.8.7 → 0.8.13.
- **CI:** build matrix `java [8, 11, 17]` → **`[21, 25]`**; publish matrix `[8, 11]` and
  publish step `11` → **`21`**; actions bumped (checkout/setup-java v2 → v4,
  codecov-action v2 → v4).
- **Default grammar-induction algorithm is now RePair** (was Sequitur), via
  `UserSession.DEFAULT_GI_ALGORITHM`. This affects the whole app — grammar inference in the
  model and the parameter guesser — for users who don't explicitly pick an algorithm in
  Options.
- **Project version:** `1.0.1-SNAPSHOT` → **`3.0.0`**.

### Behavior changes (note for existing users)
The guesser may now return **different "best parameters"** than pre-3.0.0 for the same
input — these are intentional consequences of the fixes above:
- **GI algorithm:** the guesser previously always scored with **RePair** (hardcoded); it now
  honors the session's GI algorithm, matching what the rest of the app uses. The session
  default is **RePair** (see Changed), so the guesser's default algorithm is unchanged from
  pre-3.0.0 — but it now follows the user's choice if they switch to Sequitur in Options.
  (`GrammarvizParamsSampler` issue #3)
- **Normalization threshold:** the guesser previously used a hardcoded `0.01`; it now uses
  the session's normalization threshold (default **0.05**), affecting SAX discretization
  during scoring.
- **Tie-breaking:** points with equal reduction are now ordered deterministically by grammar
  size (previously: arbitrary grid-iteration order).
- **Coverage filter + inclusive bounds** (above) also shift which point wins.

### Known follow-ups (not in this release)
- README still brands "GrammarViz 3.0" with stale build traces / a phantom
  `0.0.1-SNAPSHOT` jar name — prose refresh pending.
- Publish workflow deploys to **GitHub Packages** (default `distributionManagement`);
  a Maven Central profile would need separate activation.
- CLI `GrammarVizAnomaly` passes PAA/alphabet **transposed** to `findRRAPruned` at 5 sites
  (separate from the guesser; not addressed here).
- A fresh "Stop!" `ActionListener` is added to the operational button on every guess run and
  never removed (listeners accumulate across runs — benign for a single run).
- Pre-existing off-EDT Swing updates in the sampler callbacks (new user dialogs are
  correctly marshalled via `SwingUtilities.invokeLater`; the surrounding `resetChartPanel`
  calls were left as-is, matching prior behavior).

### Verification
- `mvn clean test` green on JDK 25 / `<release>21` against jmotif 2.0.0 — **26 tests pass**
  (1 RRA + 9 reductor + 5 grid + 6 selection + 5 interval).
- Design + implementation reviewed by adversarial verify/critic passes; all changed GUI
  flows re-walked by fake-user UX traces (edits-honored, invalid-input, empty-grid-no-hang,
  below-threshold, coverage-met + issue #3, Stop-interrupt) — all pass, no regressions.
