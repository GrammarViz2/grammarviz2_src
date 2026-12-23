# Changelog

All notable changes to GrammarViz2 are documented here.
This project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

Master builds as `3.2.1-SNAPSHOT` until the next release, so a local `mvn install` of
master cannot be mistaken for the released jar.

### Results change
- **`GrammarVizAnomaly -o <prefix>`: `_distances.txt`.** A point whose intervals have no
  neighbour more than a window away got 1.7976931348623157E308 (`Double.MAX_VALUE`); it now
  gets `0.0,0.0`, like a point where no interval starts. Of several intervals that start at one
  point, the one farthest from its neighbour is written, with its length; before, the last one
  won. On the README example with `-o`, 243 of the 2,299 lines change. The discords and
  `_coverage.txt` do not change (#113).
- **A UTF-8 byte-order mark** at the start of a series file is dropped. Before, the first value
  was a skipped row, so the series lost it and every later value moved up by one (#113).
- **A first token longer than 4096 characters,** after the line's trim, is skipped as not a
  number, so later values move up by one. Before, it was read: a long `0.000…1` as 0.0, and a
  5000-digit integer as infinity, which stopped the CLIs with "series must be finite, got Inf
  at index …"; such a file now runs (#115).

### Now an error
- **`TS2SequiturGrammar --num-workers`** below 1 or above 256 (#115).

### Interface changes
- **RRA rejects a bad normalization threshold.** The three `RRAImplementation.series2RRAAnomalies`
  overloads and the two public `findBestDiscordForIntervals` overloads throw
  `IllegalArgumentException` when `zNormThreshold` is 0, negative, NaN or infinite, with the
  CLIs' message "normalization threshold must be finite and > 0, got …". Before, 0 and negative
  values let flat spans be divided by a zero deviation, which dropped discords or changed their
  distances, and NaN or +Infinity found no discord. The threshold is checked before the series
  (in `series2RRAAnomalies` after the discord count and the budget), so its error comes before
  any error about the series, and a bad threshold throws even when the interval list is empty,
  where `series2RRAAnomalies` returned no discord before and `findBestDiscordForIntervals` a
  placeholder record (position `Integer.MIN_VALUE`, distance -Infinity). The CLIs and the GUI
  already rejected these values, so their results do not change (#109).
- **`EXPERIMENT -o <prefix>` writes one pair of side files per RRAPRUNED run,** under
  `<prefix>_min_grammar`, `<prefix>_min_pruned_grammar`, `<prefix>_covered_min_grammar` and
  `<prefix>_covered_min_pruned_grammar`, and checks all eight files before it starts. Before,
  each run overwrote `<prefix>_coverage.txt` and `<prefix>_distances.txt` (#113).
- **`SeriesReader.Result.getSkipped()` keeps the first 100 skipped rows;** the new
  `getSkippedCount()` counts them all, and `SkippedRow.getToken()` keeps the first 4096
  characters of a longer token. Before, every skipped row was kept, whole (#115).

### Fixed
- **`AnomalyAlgorithm.fromValue(String)`** accepts `HOTSAX` in any case, as `-alg` does; the old
  name `hotsaxtrie` still works (#113).
- **The GUI no longer writes `density_curve.txt` unasked.** It wrote the rule density curve to
  `density_curve.txt` in the working directory each time the rule density view opened, and
  followed a symlink of that name. The file name now starts empty, like the other output names,
  and nothing is written while it is empty or blank. To get the file back, enter a name under
  Settings → GrammarViz options → Output → "Rule density curve filename:"
  (`RCode/ecg0606_density.R` reads `../density_curve.txt`) (#115).
- **Skipped rows in the CLI log.** The three CLIs logged a skipped row's first token as it was,
  so a data file could send escape sequences (ANSI colour, a window title) to the terminal. A
  control character is now logged as `?`, a token is cut at 80 characters with `...`, and after
  the first 10 skipped rows one line gives the total (#115).
- **Long lines in a series file.** `SeriesReader` split each whole line to take its first
  column, so one 16 MB line of many columns exhausted a 128 MB heap. It now reads the first
  token and drops the rest of the line (#115).
- **The `-o` side files** are closed when a write fails, and are written as UTF-8 (#115).

### Other
- **Tests:** a test pins the left edge `pos - len` of RRA's exclusion zone (#110).
  `TestRRAMemoryLean` checks the interval builder's output against the rules, a new test checks
  that the span cache is hit and that a zero budget stores nothing, and an unreachable line in
  `TestRRAanomaly` is gone (#113).
- **Build:** the build needs Maven 3.9 or newer, as maven-surefire-plugin 3.7.0 does; an
  enforcer rule now stops an older Maven at the first phase, and the README says so (#113).
- **Build:** clean, resources, jar, install, deploy and site, the plugins Maven binds by default
  that the POM did not pin, are pinned in `<pluginManagement>` (3.5.0, 3.5.0, 3.5.1, 3.2.0,
  3.2.0, 3.22.0). Before, each Maven used its own default versions (#115).
- **POM metadata:** the license and SCM URLs use `https://`; the SCM connection was
  `scm:git:git://git@…`, a `git://` URL, which GitHub stopped serving in 2022 (#113, #115).
- **CI:** every action in `maven.yml`, `publish.yml` and `repo-hygiene.yml` is pinned by commit
  SHA with its tag as a comment, as in `pr-check.yml`; `dependabot.yml` already covers
  `github-actions` (#115).
- **CI:** `publish.yml`, which deploys with `packages: write`, no longer restores the Maven
  cache. Both `maven.yml` jobs save that cache, and `build` saves it after it has run
  codecov-action, which is third-party code (#115).
- **CI:** the `quality` job also runs `clean deploy` to a local directory and builds the
  `-Psingle` jar, so CI runs the clean, install and deploy pins and the assembly (#115).

## [3.2.0] — 2026-12-23

Compared with 3.1.0.

### Results change
- **RRA: an uncovered gap at a series end is a candidate only if it is at least as long as the
  window.** A gap is a stretch of points that no grammar rule covers. One that starts at point 0
  or reaches the last point is a candidate only with at least max(2, PAA, window) points; an
  interior gap still needs max(2, PAA) (maintainer's ruling, 2026-12-15). A short gap at an end,
  compared with longer spans resampled to its length, looked far from everything and ranked
  first. Results change only where an end gap has at least max(2, PAA) points and fewer than the
  window, under every numerosity reduction, `NONE` included. The dropped gap is no longer
  reported (a run whose only reported discords were end gaps usually reports none now), and a
  candidate whose nearest neighbour was the dropped gap is measured against a farther one and
  can rank higher. On ecg0606, Sequitur `-w 100 -p 5 -a 5 --strategy EXACT`, RRA reported the
  gap at 2290 (9 points, 0.3233294843558684) first and now reports 362 (0.056949360054474735);
  RRAPRUNED reported 2290 and now 285. The GUI's chunking mode (sliding window off) has no
  window: its end gaps keep the interior minimum, and its results do not change (#107).

### Interface changes
- **Three public methods take the window; the five overloads without it are removed.**
  `GrammarVizAnomaly.filterZeroIntervalsForAnomalySearch(List)` and `(List, paaSize)` become
  `(List, seriesLength, windowSize, paaSize)`; `RRAIntervalBuilder.fromGrammarRules(rules,
  seriesLength)` and `(rules, seriesLength, paaSize)` become `(rules, seriesLength, windowSize,
  paaSize)`, and `buildFromGrammarRules(rules, seriesLength, paaSize)` becomes `(rules,
  seriesLength, windowSize, paaSize)`. No deprecated overload is kept: one without the window
  cannot apply the rule and would return the old results without a warning. Code that calls a
  removed overload does not compile against 3.2.0. After chunking, pass window 0 (#107).
- **New:** `GrammarVizAnomaly.noUncoveredCandidateMessage(coverageArray)` returns the log
  sentence for a walk that left no gap as a candidate (#107).

### Fixed
- **RRA log lines:** "the whole timeseries is covered by rule intervals" prints only when it is
  true; when gaps exist but none is long enough, the CLI and the GUI say so. The CLI's
  `found N …` line now says the gaps are the ones kept as candidates (#107).
- **About dialog:** the RRA citation no longer lists an author who is not on the paper (#106).

### Other
- **README:** brought up to date and reordered (#106, #114).
- **Build:** maven-surefire-plugin 3.6.1 → 3.7.0 (#105).
- **Dependencies:** unchanged, jmotif-sax 2.1.0 and jmotif-gi 2.2.0.
- **Version:** 3.2.0. Between 3.1.0 and this release master was `3.1.1-SNAPSHOT` (#104).

## [3.1.0] — 2026-12-07

Compared with 3.0.7. Audit evidence, with numbers and reproductions, is in
[notes/audit-2026-12.md](notes/audit-2026-12.md).

### Results change
- **jmotif-gi 2.2.0 and jmotif-sax 2.1.0.** RePair rule intervals, ties and yields, Sequitur
  occurrences, R0 and rule pruning change in GI; the corrected standard deviation and the 1e-9
  discord tolerance come from jmotif-sax. Of the 42 RRA and RRAPRUNED runs in the audit harness,
  40 report other discords than 3.0.7 (22 another top discord) and 2 change distances in the
  last digits only; HOT-SAX and brute force keep their discords, with distances moved from the
  12th decimal place (ecg0606 w100: 5.279080006170648 → 5.2790800061718395) (#97, #102).
- **The README example** (Sequitur, `-w 100 -p 5 -a 5 --strategy NONE`) finds the same five
  discords; the distances differ from the 14th decimal place (0.06262134977716174 →
  0.06262134977715346) and the distance-call counts change (#82, #102).
- **RePair under `EXACT` and `MINDIST`** ends an occurrence after every window its words stand
  for (GI-2). saxpy 2.2.0 and jmotif-R 1.4.0 keep the earlier end, so their RePair results under
  these strategies differ from GrammarViz's; with `NONE` they agree (#102).
- **RRA flat spans:** a span whose standard deviation is below the threshold, or NaN, is
  compared as zeros, as in saxpy, jmotif-R and jmotif-sax; a constant span no longer gets NaN
  distances from the one-pass SD formula (ruling 86, GV-26; #82, #99).
- **RRA neighbours and candidates:** every interval outside the exclusion zone is a neighbour,
  and a grammar-rule interval is reported only if an interval of its length starts outside its
  zone (rulings 28, 36, 47; #97).
- **RRA stops below 1e-9:** it reports no discord whose nearest-neighbour distance is below the
  tolerance and logs one INFO line, which the GUI's log pane shows too (rulings 2, 82; #95, #97).
- **NaN values are imputed** by linear interpolation in the GUI loader and the three CLIs, as in
  jmotif-sax, jmotif-R and saxpy; a blank line, `nan`, `NaN` and `NA` keep their position
  (rulings 1, 37; #95, #98).
- **RRASAMPLED and EXPERIMENT grids include their maxima** (ruling 18): the default grid visits
  windows 10 to 100, PAA 10 to 50 and alphabets 2 to 12 (3.0.7: up to 90, 40, 10) (#95).
- **SamplerAnomaly's default threshold is 0.01** (was 0.5), as in the other tools. On ecg0606
  `-w 100 -p 4 -a 4 -n 2` it finds 431 and 318 (3.0.7: 1444 and 1700); `--threshold 0.5`
  restores the threshold only and finds one discord, 411 (ruling 87; #100).
- **The GUI row limit loads N points,** not N + 1 (GV-22, #93), and **GUI RePair honours the
  sliding-window switch** (GV-4, #82).

### Now an error
- **Infinite values** (`inf`, `Infinity`, `1e400`), a series of NaN only, and a NaN fill that
  overflows (`{1.7e308, NaN, -1.7e308}`) stop the CLIs and fail the GUI load. A fill can overflow
  in an intermediate while its exact value is finite: `{0, NaN, NaN, 1e308}` is rejected at
  index 2, as in jmotif-sax 2.1.0 and saxpy (rulings 24, 49, 92; #98, #101).
- **Option values are checked while parsing, for every algorithm:** `-w` below 2, `-p` below 1 or
  above the window, `-a` outside 2..20, `-n` below 1, a negative or NaN `--span_cache_mb`, a bad
  `-b` or `--subsample` (a typed `--subsample NaN` included), and a `--threshold` that is not
  finite and > 0. In 3.0.7 some of these exited 0, for example `-p 0`, `-n 0` and BRUTEFORCE
  `-a 21`, and the others ended in a stack trace (rulings 5, 10, 19, 39, 88; #84, #95, #98,
  #101).
- **Unknown options and stray words** are refused; 3.0.7 ignored them (#88).
- **No arguments, or a missing `-i`, `-d` or `-o`,** is an argument error with the usage; 3.0.7
  printed the usage and exited 0, or ended in a `NullPointerException` (ruling 84, GV-9; #92,
  #98).
- **Grids that cannot run** (a step of 0 or less, a minimum above its maximum, a PAA minimum of 0,
  an alphabet outside 2..20, every PAA size above every window) are refused before the data is
  read, and a window or grid longer than the series right after (GV-2, ruling 6; #82, #92, #95).
- **Files:** an `-o` prefix that cannot be written is refused before the data is read; a
  read-only output fails TS2SequiturGrammar with exit 1 (3.0.7: exit 0); SamplerAnomaly refuses
  a file that is not UTF-8 (GV2-P1-07; #98).
- **The GUI's SAX and threshold fields** refuse what the CLIs refuse, with a message, and keep the
  session's settings; the threshold is read as typed, not rounded to 3 decimals (rulings 5, 10,
  19, GV-17; #84, #92, #95).
- **Every error is one `Error:` line,** with exit 1 (SamplerAnomaly 255) and no stack trace
  (rulings 39, 75, 76; #98).

### Interface changes
- **An argument that starts with `@`** is a file name, not a file of arguments (ruling 11, #95).
- **SamplerAnomaly** requires `-d` and `-o`, builds a Sequitur grammar with `--algorithm
  SEQUITUR` (it was ignored) and has `--help` (ruling 83; #88, #98).
- **`RRAImplementation.series2RRAAnomalies`** returns an `RRADiscordRecords`, whose
  `getToleranceStopMessage()` gives the tolerance-stop sentence, and throws
  `IllegalArgumentException` for a discord count below 1 (ruling 82, GV2-P1-04; #97).
- **The CLI's RRA shuffle is seeded,** so `RRA` and `RRAPRUNED` print the same distance-call
  counts on every run (GV2-P1-12, #97).
- **Logback is optional:** dependents no longer inherit it, from GrammarViz or from jmotif-gi
  (GV-10; #82, #102).
- **The Options dialog's grammar file, anomalies file and charts folder take effect:** Process
  data writes the grammar file, Find anomalies the anomalies file, and Save Chart writes into the
  charts folder (ruling 13; #85, #95).
- **`LICENSE.txt` is now `LICENSE`** (ruling 91, #101).
- **`TS2SequiturGrammar` output:** the R0 block lists `subsequences starts: [0]` and the series
  length, and Sequitur rules list every position where they appear in the parse tree, copies
  inside other rules included (jmotif-gi 2.2.0; #102).

### Fixed
- **GUI:** a header, blank or comma-separated row no longer ends the load (GV-1, #82, #98);
  numbers parse as in the CLIs (#98); Cluster rules after Prune rules no longer throws (GV-27,
  #82); the periodicity table lists every pruned rule and shows Period and Period error (GV-5,
  ruling 81; #93, #96); the parameter guesser ends when a bound is near 2147483647 (GV2-P1-08,
  #96); the inference log line prints each setting (#86, #87); Save Chart names use a 24-hour
  clock (#101); Cluster rules and the rule density leave out R0, the start rule, so no class
  spans the whole series (ECG 0606 Sequitur w100 p4 a4: 7 classes, the largest 2300, now 6, the
  largest 182) (GI3-01, #102).
- **About dialog:** it ships in the jar (it was empty in every release) and shows the version,
  the GitHub URL, the licence and the citations; its links open in the browser (GV2-P1-13,
  ruling 93; #96, #101).
- **RRA** with a negative `-n` no longer ends in `Illegal initial capacity`, and with a large
  one no longer runs out of memory (GV2-P1-04, #97).
- **Jars:** both carry GrammarViz's `META-INF/LICENSE`; the self-contained jar logs INFO, not
  DEBUG, and leaves out `simplelogger.properties` and the root `module-info.class` (ruling 91,
  GV2-P1-18; #78, #96, #101).
- **Build:** a javadoc error fails the release build (ruling 40, #96).
- **Tests:** the CLI tests kill their child JVMs on a timeout (GVD2-1; #89, #92, #101); new
  tests pin the uncovered-gap length (GV-28, #83) and a sampler grid range with min = max (V11,
  #101).

### Other
- **README:** three CLIs and the `-alg` list with EXPERIMENT (GV2-P1-16, #98); the span-cache
  table comes from `scripts/SpanBudget.java` (#81).
- **`RCode/paperworks` scripts** pass `-i` for the input file (#90, #91).
- **Javadoc** that the code contradicted is corrected (GVP3-3, #101).
- **Dependencies:** jmotif-sax 2.1.0, jmotif-gi 2.2.0 (#97, #102).
- **Version:** 3.1.0. Between 3.0.7 and this release master was `3.0.8-SNAPSHOT` (#79).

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
