# Changelog

All notable changes to GrammarViz2 are documented here.
This project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

Master builds as `3.0.8-SNAPSHOT` until the next release, so a local `mvn install` of
master cannot be mistaken for the released jar.

### Command lines and file readers (audit 2)
- **Missing values keep their position (GV2-P1-02, ruling 37).** The three CLIs and the GUI
  loader read through one reader: a blank line, `nan`, `NaN` and `NA` become NaN and are
  imputed. Before, all but `NaN` were skipped and later points moved up (ECG 0606 with `nan` at
  rows 400-403: first RRA discord at 415, not 419). Other text rows are still skipped: the CLIs
  log one INFO line per row, now from the CLI's own logger instead of jmotif-sax's
  `TSProcessor`, and the GUI logs the count. A trailing blank line now adds one point, equal to
  the last value.
- **Infinite values are rejected (GV2-P1-03, ruling 24).** `inf`, `-inf`, `Infinity` and
  numbers that overflow, such as `1e400`, stop the CLIs with
  `Error: series must be finite, got Inf at index N` and fail the GUI load with the same text.
  Before, the CLIs ran on them and exited 0, and the GUI skipped `Infinity` but loaded `1e400`.
- **The GUI parses numbers as the CLIs do (GV2-P1-02).** The loader used `BigDecimal`; it now
  uses `Double.parseDouble`. `1.5d`, `1.5f` and hex such as `0x1p1` now load (they were
  skipped), `-0` keeps its sign, and Arabic-Indic and fullwidth digits (`١`, `１`), which
  loaded before, are now skipped as text.
- **SamplerAnomaly rejects a file that is not UTF-8.** It prints
  `Error: cannot read input file x: it is not UTF-8 text`; before, it replaced the bad bytes.
  The other CLIs failed on such a file before too, with a stack trace.
- **An imputed value that overflows is rejected (ruling 49).** `NaNImputation.interpolateNaN`
  fails on `{1.7e308, NaN, -1.7e308}` with `series must be finite, got -Inf at index 1` (the
  filled position), and on an infinite input value (ruling 32), as jmotif-sax 2.1.0 does.
  Before, the gap was filled with -Infinity and the CLIs exited 0; the CLIs now print the
  message as an `Error:` line and the GUI as a load error. Other inputs keep their bits.
- **Every error is one `Error:` line (GV2-P1-05, -07; rulings 39, 75, 76).** Argument errors,
  a missing or unreadable input, an unwritable output, an empty, NaN-only or too-short series,
  with exit 1 (SamplerAnomaly 255) and no stack trace. Messages without the prefix now have it.
  The file messages are jMotif/GI's (`cannot write output file x: no such directory d`).
- **`-w`, `-p`, `-a`, `-n` and `--span_cache_mb` are checked while parsing (GV2-P1-04, -05;
  rulings 5, 39).** Now refused: window below 2, PAA below 1, PAA above the window (HOTSAX, RRA,
  RRAPRUNED, TS2SequiturGrammar, SamplerAnomaly), alphabet outside 2..20, `-n` below 1, a
  negative or NaN cache budget. Before, `-w 1`, `-p 0`, `-n 0`, and BRUTEFORCE's `-w 0` and
  `-n -1` exited 0 with no discord; the others ended in a stack trace. The ranges apply even
  to an option the algorithm ignores: `-alg RRASAMPLED -w 1` now exits 1, and so do a bad `-b`
  or `--subsample` with any algorithm (next entry).
- **`-b` and `--subsample` are checked while parsing, for every algorithm (GVD2-2, ruling 88).**
  Before, only RRASAMPLED and EXPERIMENT checked them, so `-alg RRA -w 100 --subsample 2 -b
  '1 2 3 4 5 6 7 8 9'` exited 0 with 5 discords. The messages are unchanged
  (`--subsample must be a fraction in (0, 1], got 2.0`). A `--subsample NaN` typed on the
  command line is refused too; RRASAMPLED took it as "not set". Whether the grid fits the
  series, or the part `--subsample` keeps, still needs the series and is checked after reading
  it.
- **A fill that overflows in an intermediate is rejected (GVP3-5, ruling 92; no code change).**
  Linear interpolation computes `x0 + (x1 - x0) * (k - i0) / (i1 - i0)` from left to right, so
  a gap whose exact fill is finite can still fail with `got Inf at index ...`:
  `{0, NaN, NaN, 1e308}` is rejected at index 2, whose exact fill is 6.67e307, because
  `(x1 - x0) * (k - i0)` = 2e308 overflows. jmotif-sax 2.1.0 and saxpy behave the same.
- **GrammarVizAnomaly checks the `-o` files before reading the data (GV2-P1-07).** Before, an
  unwritable prefix failed after the discords were printed. HOTSAX and BRUTEFORCE write no file
  and do not check it.
- **TS2SequiturGrammar no longer exits 0 on a read-only output file (GV2-P1-07).** It prints
  `Error: cannot write output file x: permission denied` and exits 1. `RulesWriter.write` now
  throws IOException instead of logging the error.
- **No arguments is an argument error (ruling 84).** Each CLI prints an `Error:` line naming
  its missing required options, then the usage, on stderr, and exits 1 (SamplerAnomaly 255),
  as GI's CLIs do; before, it printed the usage and exited 0. `--help` still exits 0.
- **SamplerAnomaly is a CLI like the others (GV2-P1-06, ruling 83).** `-d` and `-o` are
  required, `--algorithm SEQUITUR` now builds a Sequitur grammar (it was ignored; the default is
  RePair, as before), and the parameters are printed.
- **SamplerAnomaly's default normalization threshold is 0.01, not 0.5 (ruling 87),** as in the
  other CLIs, GI's RulePrunerPrinter and the ports, so the parameters a minimal-grammar
  selection picks at 0.01 run at the same threshold. At 0.5 almost every span of a series such
  as ecg0606 (SD 0.376) is flat; flat spans compare as zeros (ruling 86), so at
  `-w 100 -p 4 -a 4 -n 2` the sampler stopped after one discord. It now finds 2.
  `--threshold 0.5` gives the old behaviour.
- **README:** three CLIs, not two; the `-alg` list includes EXPERIMENT (GV2-P1-16).

### RRA results and the jmotif-sax 2.1.0 pin
- **jmotif-sax 2.0.3 → 2.1.0.** BRUTEFORCE and HOTSAX now stop below the 1e-9 tolerance (a
  repeating sine gives no discord; 2.0.3 gave as many as asked, at about 1e-14) and their
  distances move in the 12th digit from 2.1.0's corrected SD (ecg0606 w100:
  5.279080006170648 → 5.2790800061718395, same positions). The same SD change flips a PAA
  segment sitting at its window's mean across the 0 cut in 17 of 306,525 SAX words (seven
  bundled series, five SAX settings), so RRA changes where those words fall. On stdb_308 w60
  p4 a4 EXACT, Sequitur keeps its discords, with 7 of the 10 rule numbers one lower; RePair's
  top discord at 3613 moves from 0.13288107499909857 to 0.13539318015067647, 2789 and 3117
  leave and 2705 and 2774 enter. The pin also moves discords on asys40 w80 p3 a3 EXACT (both
  algorithms; RePair's 5505 rises from 0.09328825051753802 to 0.09329656207207433) and on
  300_signal1 RePair w150 p6 a4 NONE (442 and 5219 replace 2102 and 444). The README's RRA
  example and every ecg0606 RRA run are unchanged.
  The new cut tables move no word in these runs; GrammarViz already imputed NaN with the same
  expression, and it does not use EMMA. No GrammarViz test expectation moved.
  `TestJmotifSaxPin`.
- **RRA neighbours are the intervals outside the exclusion zone (ruling 28).** The random phase
  skipped every interval that shared a start with a compared same-rule occurrence, so it could
  miss the nearest neighbour. **Results change:** NN distances go down where that happened,
  and the ranks with them; the README example is unchanged. `TestRRAExclusionZone`.
- **RRA reports a grammar-rule interval only when an interval of its length starts outside its
  exclusion zone (rulings 36 and 47).** Without one, its distance came from resampling a longer
  or shorter interval. Uncovered gaps are reported as before. With ruling 28, 7 of 15 ecg0606
  runs change, none in its top discord (the PR lists them); the overlapping pair of GV2-P1-11
  on ecg0606 Sequitur w120 is gone. jmotif-R 1.4.0 and saxpy 2.2.0 do the same.
  `TestRRAEligibility`.
- **RRA rejects a discord count below 1 and caps its registry at the series length (GV2-P1-04).**
  `-n -1` ended in `Illegal initial capacity: -222`, a large `-n` ran out of memory, and
  `Integer.MAX_VALUE` overflowed. `series2RRAAnomalies` now throws `IllegalArgumentException:
  number of discords must be > 0, got -1`. `TestRRADiscordCount`.
- **The CLI's RRA shuffle is seeded (GV2-P1-12),** so `RRA` and `RRAPRUNED` print the same
  distance-call counts on every run; the README example shows them. Discords never depended on
  the shuffle. `TestRRAGolden` pins the README example and an RRAPRUNED run through the CLI,
  and two RePair runs, one with a tie between bit-equal distances (GV2-P1-10).
  `TestRRAFlatThreshold` pins that a span whose SD equals the threshold is not flat.
- **The GUI's log pane prints RRA's tolerance-stop sentence (ruling 82).** `series2RRAAnomalies`
  still declares `DiscordRecords` but returns the new subclass `RRADiscordRecords`, which
  implements `ToleranceStopReport`: `getToleranceStopMessage()` holds the sentence RRA logs when
  the 1e-9 tolerance stops the search, or `null`. `TestGuiFinderToleranceStop`.
- **RRA compares a flat span as zeros (ruling 86).** When one span's SD was below the threshold,
  or NaN because the span holds NaN or ±Inf, RRA compared both spans raw. Now the flat span is
  zeros and the other is z-normalized, as in saxpy, jmotif-R and jmotif-sax 2.1.0; other
  comparisons keep their bits. **Results change** in 5 of 45 test runs. On stdb_308 RePair
  w60 p4 a4 EXACT, the top discord is 421 (0.1359743676666654), not 3613; 421, 4847, 846, 512
  and 2745 enter, and 819, 2705, 2774, 1711 and 3117 leave. On TEK14 RePair w60 EXACT, the top
  discord is the gap at 4993 (0.1719837308775977), not 4309; 4993, 1805, 1647, 1734, 3937 and
  1876 enter, and 1239, 3275, 1943, 3992, 2604 and 580 leave. On TEK16 EXACT, RePair w60 keeps
  its top discord, and 3909, 2834, 2305, 4017 and 4765 replace 3921, 4830, 2713, 2806 and 2014.
  RePair w120 takes 1893 for 654, and Sequitur w60 takes 3850, 2726, 3309, 2975 and 4183 for
  3341, 2296, 2194, 4205 and 3223. All five runs now match saxpy master on the same intervals,
  except the gap's rule label (-2 here, -1 in saxpy). The README example and every ecg0606 run
  are unchanged. `TestRRAFlatSpan`, `TestRRAGolden`.

### RRA results and the jmotif-gi 2.2.0 pin
- **jmotif-gi 2.1.1 → 2.2.0.** GI 2.2.0 changes RePair intervals and yields, RePair's tie order
  (now saxpy's), Sequitur occurrences, R0 and rule pruning, so RRA results move:
  - The README example (Sequitur, `-w 100 -p 5 -a 5 --strategy NONE`) finds the same five
    discords at the same distances; the distance-call counts change (430: 14310 → 14944).
  - RRAPRUNED with the same parameters no longer reports a discord at position 0 (rule 255,
    0.0454); GI 2.2.0 drops the false position-0 intervals. Its first discord is now 441.
  - RePair on ECG 0606 (w100 p4 a4): with `NONE`, all ten discords equal saxpy 2.2.0's bit for
    bit; under 2.1.1 the fifth and sixth tied (160 and 1781), and that tie is gone. With
    `EXACT`, the discords change (first 381 → 383).
  - RePair on stdb_308_0 (w60 p4 a4 `EXACT`): the first discord is 2753, not 421.
  - Under `EXACT` and `MINDIST` GrammarViz's RePair results now differ from saxpy 2.2.0's: GI
    2.2.0 ends an occurrence after every window its words stand for (GI-2), saxpy after the
    first window of its last word. On stdb_308_0 the 983 candidate intervals have the same
    starts and 720 end 1 to 17 points later (627 by 1 to 5, 93 by 6 to 17); saxpy still reports
    421 first.
  - The rule pruner on ECG 0606 (Sequitur w100 p5 a4 `EXACT`) keeps 5 rules covering 2296 of
    2299 points; 2.1.1 kept 8 covering all.
  - `TS2SequiturGrammar` output: the R0 block lists `subsequences starts: [0]` and
    `subsequences lengths: [n]` (ruling 71), and Sequitur rules list every position where they
    appear in the parse tree, copies inside other rules included (GI ruling 23).
- **R0 is not a motif (GI3-01).** The GUI's rule density and the motif list behind Cluster rules
  took in R0, the start rule, whose interval is the whole series: Sequitur under GI 2.1.1 too,
  RePair from GI 2.2.0 (ruling 71). They now skip it, as the chart panel and RRA do. On ECG 0606
  (w100 p4 a4 `EXACT`, Cluster rules with its defaults) RePair gives 6 classes, the largest 186
  (before: 7, the largest 2300), and Sequitur 6, the largest 182 (before, with GI 2.1.1 and
  2.2.0 alike: 7, the largest 2300). The density drops by one at every point.
  `TestR0NotAMotif`.
- **No Logback exclusion.** GI 2.2.0 declares Logback optional, as GrammarViz does, so the
  exclusion on jmotif-gi and its test are gone. Neither jmotif-gi 2.2.0 nor jmotif-sax 2.1.0
  ships a `simplelogger.properties`; the assembly still excludes one.

### Added
- **The Options dialog's grammar file, anomalies file and charts folder take effect (ruling 13
  of 2026-12-05).** The three settings have been in the dialog since the GUI's user session was
  added (a05c357, September 2014), but nothing used them: in 3.0.7, Process data with a grammar
  file set wrote no file, and Save Chart always wrote into the working directory. Now, when a
  setting is not blank, Process data writes the grammar to the grammar file (a header with the
  data file, the sliding-window flag, the window, PAA and alphabet sizes, then the rule lines
  `TS2SequiturGrammar` writes); Find anomalies writes the anomalies to the anomalies file, one
  line per anomaly under the header `rank,position,length,nn_distance,rule`, with the rank
  counted from 0 as in the anomalies table and a negative rule number for an uncovered gap; and
  Save Chart writes its PNG into the charts folder. A blank setting, the default, writes nothing
  new, and Save Chart then writes into the working directory as before. A failed write is
  logged; the run itself is not affected. `TestGrammarOutputFile`, `TestAnomaliesOutputFile`
  and `TestChartFile` cover the three; the PNG write needs a display and is not tested.
- **Tests for the uncovered-gap length (GV-28).** `TestRRAGapFilterLength` (7 tests) calls
  `RRAIntervalBuilder.buildFromGrammarRules`, the path the CLI uses, and checks that a gap
  becomes an RRA candidate only with at least max(2, PAA) points: at PAA 4 a 3-point gap is
  dropped and a 4-point gap kept, at PAA 1 and 2 a 1-point gap is dropped and a 2-point gap
  kept, and gaps at the start and the end of the series follow the same rule. Before, a filter
  that used the PAA size alone, a fixed 2, or `>` for `>=`, and a builder that ignored the PAA
  size, passed every GrammarViz test. Results do not change.
- **A test for a sampler grid range whose minimum equals its maximum (V11).**
  `TestParamsSamplerGrid` counts 10 points and a progress of 10/10 on the grid
  `30 30 1 2 40 3 4 4 1`; a `max <= min` in `valuesInRange` counted 0 and passed every test.

### Documentation
- **Javadoc the code contradicted (GVP3-3).** `NaNImputation` no longer says jmotif-sax lacks
  `TSProcessor.interpolateNaN` (2.1.0 has it); `RRAImplementation`'s `@throws` lists name an
  infinite value and an overflowing fill; `SamplerAnomalyParameters` describes SamplerAnomaly,
  not "the bitmap printer".
- **RRA span-cache table regenerated by a script.** The README table under "Memory vs speed in
  RRA" now comes from `scripts/SpanBudget.java`, a single-file program run against the fat jar.
  It builds the CLI's RePair intervals, times only the RRA search with `Random(0)` after an
  untimed JIT warm-up, keeps the best of 5, and exits if any budget finds different discords.
  It also rewrites the table in the README. The old values, from the 3.0.6 span-cache PR (#74),
  could not be reproduced: dutch_power 6.5 s off and 3.0 s at 256 MiB, where 3.0.7 and master
  measure 0.46 s and 0.21 s. The speedup is about the same (2.2×), and the discords are the
  same. The program behind the old values was not committed.
- **`RCode/paperworks/run_anomaly.sh` and `run_sampling.sh` pass `-i`.** Their 70 commands gave
  the input file as `-d`, which GrammarVizAnomaly renamed to `-i` (`--data`) in September 2015
  (02fdb7e), two weeks after the scripts were added and before grammarviz2-1.0.0 (2021), the
  first release that contains them; every command has failed since. (Correction, 2026-12-05:
  this entry said "before the first release", but the EDBT'15 release, tag 1.0 of March 2015,
  predates the rename; it has no scripts.) The other options they
  pass (`-alg`, `-n`, `-w`, `-p`, `-a`, `-b`, `--subsample`, `--strategy`) are current. The
  scripts still name the fat jar `grammarviz2-0.0.1-SNAPSHOT-jar-with-dependencies.jar`.

### Fixed
- **GrammarViz's own licence is in both jars (GVP3-4, ruling 91).** `LICENSE.txt` is now
  `LICENSE` (the same GPL v2 text), and the build copies it to `META-INF/LICENSE` in the library
  jar, which had no licence file, and in the self-contained jar, where `META-INF/LICENSE` was
  jmotif-sax's copy.
- **The About dialog shows the current version (ruling 93).** It showed the 2014 text of
  GrammarViz 2.0 (`beta.09.02`, affiliations, an e-mail address). It now shows the version,
  filled in from the pom at build time, the GitHub URL, the licence and the citations. Its
  links open in the browser (before, a click did nothing), the window fits the text without
  scrolling, and its title bar reads "About GrammarViz".
- **Save Chart file names use a 24-hour clock.** The pattern had `hh`, so charts saved at
  01:00 and 13:00 got the same name.
- **TestRRAGolden kills its child JVM when the test times out (GVD2-1).** JUnit's timeout
  interrupted the wait and the child kept running; it is now killed, as in
  `TestCliOptionsExit` and `TestCliThresholdExit` (#89).
- **RRASAMPLED and EXPERIMENT reject the remaining grids that cannot run (GV-2).** Since the
  sampler was added (a9356cb, 2015; first released in grammarviz2-1.0.0), a grid with a PAA
  minimum of 0 ended in `ArrayIndexOutOfBoundsException` and a negative one in
  `NegativeArraySizeException`; a range whose minimum equals its maximum visits no point, so
  the CLI logged "no valid parameter samples" and exited 0; window minima below 2, negative
  ones included, were accepted; and a grid window longer than the series, or than the part
  `--subsample` keeps (including a fraction that keeps 0 points), ended in `SAXException`. The
  CLI now prints one line and exits 1, as for the other grid errors: before reading the data
  for the grid itself (`the PAA minimum must be at least 1, got 0: "..."`,
  `the window minimum 100 equals its maximum, which is exclusive, so the grid is empty: "..."`,
  `the window minimum must be at least 2, got -10: "..."`), and right after reading it for the
  series length (`the grid visits window sizes up to 3000, which exceeds the series length
  2299`, `--subsample 1.0E-9 keeps 0 of the 2299 points`). The grid checks run in the order of
  jMotif/GI's `GridBoundariesValidator` (RulePrunerPrinter's `-b`), so a grid with two faults
  gets the same line from both, and their messages and the `--subsample` message are GI's.
  The two window-versus-series messages are GrammarViz's own; GI has no such check.
  BRUTEFORCE, HOTSAX, RRA and RRAPRUNED check `-w` against the series the same way
  (`the window size 3000 exceeds the series length 2299`); before, they ended in
  `SAXException` or, in BRUTEFORCE, a `RuntimeException`. **Some grids
  that ran now fail:** a window minimum of 0, 1 or below (`0 20 10 2 4 1 3 5 1`) used to run
  on the windows of at least 2 that the grid visits, because the PAA loop skipped the others.
  A grid in which every PAA size exceeds every window size never samples a point, so it used
  to exit 0 with "no valid parameter samples" even when its largest window exceeds the series
  or the part `--subsample` keeps, or `--subsample` keeps 0 points; such a grid now fails with
  the series-length line (`2300 2310 10 2400 2410 10 3 5 1` on 2,299 points). Without a window
  that long, it is still accepted and exits 0 with "no valid parameter samples"; that waits for
  a ruling. Every other grid that now fails after reading the data ended in `SAXException`
  before. Valid grids give the same output as before. *Superseded in part (rulings 6, 7 and 18
  of 2026-12-05, under Changed):* the maxima are inclusive, so a minimum equal to its maximum
  is one value and the `equals its maximum` message is gone; a grid in which every PAA size
  exceeds every window size is rejected before the data is read; an empty series gets `the
  series is empty`.
- **Missing input and output options give one line (GV-9).** In every release with these CLIs
  (from grammarviz2-1.0.0), `GrammarVizAnomaly` without `-i` and `TS2SequiturGrammar` without
  `-d` or `-o` ended in a `NullPointerException` stack trace. The options are now required:
  the CLIs print `The following option is required: [--data | -i]` (JCommander's message) and
  exit 1. `--help` works without them. `TS2SequiturGrammar` also checks, before reading the
  data, that `-o` names a file in an existing, writable directory
  (`cannot write the output file /nonexistent-dir/out.txt: the directory /nonexistent-dir does
  not exist`, exit 1); since the converter was added (6422a34, 2017), `RulesWriter` logged the
  failed write and the CLI exited 0. A write that fails later, for example on a full disk, is
  still only logged, because `RulesWriter.write` catches the `IOException`.
- **The GUI checks its SAX and cluster fields (GV-17).** Since 2014, before tag 1.0, Process
  data read the window, PAA and alphabet fields with `Integer.valueOf` (0eb6da7) and the
  cluster dialog read its two thresholds with `Double.parseDouble` (1f9eabc). Text that was
  not a number ended the action with a `NumberFormatException` on the event thread, after the
  fields read before it had been saved in the session. The view now shows a message
  (`window size must be an integer >= 1, got "abc"`) and keeps the session's settings. It
  refuses only values with which Process data or the rule-length histogram failed before: a
  window below 1 (SAX fails with a sliding window; with chunking, Process data runs but the
  histogram divides by the window), a negative PAA size, and an alphabet size outside 2..20.
  Window 1, PAA 0 and any number as a cluster threshold are accepted, as before. Leading and
  trailing spaces in the SAX fields are now accepted. *Superseded in part (ruling 5 of
  2026-12-05, under Changed):* window 1, PAA 0 and, with a sliding window, a PAA size larger
  than the window are now refused, and the messages say `>= 2` and `>= 1`.
- **CLI tests kill their child JVMs.** `TestCliOptionsExit` killed the child when `waitFor`
  timed out but not when the test's own timeout interrupted the wait, and
  `TestCliThresholdExit` killed it in neither case, so a hanging CLI outlived the build. Both
  now kill it in both cases.
- **The GUI row limit loads that many points (GV-22).** A row limit of N loaded N + 1 points:
  the loader added a value, then stopped only once the count exceeded N. It now stops at N, as
  jmotif-sax `TSProcessor.readTS` does for the CLI. The off-by-one dates from the first GUI
  loader (1f9eabc, August 2014) and is in every release. **Results change** for GUI sessions
  that set a row limit: the series is one point shorter (on `ecg0606_1.csv`, limit 1000 loads
  1,000 points, not 1,001), and so are the grammar, the rules and the anomalies computed from
  it. A blank or 0 limit, or one at least the file's length, loads the whole file as before.
  Skipped non-numeric rows do not count toward the limit. The CLI is not affected.
- **The periodicity table lists every rule after Prune rules (GV-5).** Pruning keeps the rules'
  original numbers, so they have gaps, but the table looked rules up by number 0 to size − 1 and
  silently left out every rule numbered size or higher. On `ecg0606_1.csv` (Sequitur, window
  170, PAA 4, alphabet 4) it showed 1 of the 3 pruned rules; over 48 settings (both algorithms,
  windows 60 to 250, PAA 3 to 6, alphabet 3 and 4) it showed 99 of 269. It now iterates the
  rules, as the rules table does. The lookup dates from the table's first version (1f9eabc,
  August 2014); the loop that skips the missing numbers came in e1cb91e (June 2015), before
  grammarviz2-1.0.0. The rules table probed numbers until it had found every rule; it now
  iterates them too, with the same rows. Before pruning, both tables are unchanged.
- **The Options dialog shows the session's output names.** It loaded only the rule-density
  file name. The grammar file, anomalies file and charts folder fields kept the text last typed
  into them, even after Cancel (empty text on the first open), and Save wrote that text into the
  session. It now loads all four. No result changes: of the four names only the rule-density
  file is used, by the chart panel. The grammar file name reaches `GrammarVizModel.processData`,
  which ignores it; the anomalies and charts names appear only in the dialog's log line.
  *Superseded (ruling 13 of 2026-12-05, under Added):* all four names are now used.
- **The inference log line shows the settings it names.** Since 2015 (1df371f) the
  "running inference with settings" line printed the sliding-window flag in place of the SAX
  window, PAA, alphabet, numerosity reduction, threshold and grammar file name. It now prints
  each value.
- **RRA compares flat spans (GV-26).** RRA computed a span's standard deviation with the
  one-pass formula sqrt((n·Σx² − (Σx)²) / n²). On a constant span whose value is not exactly
  representable, such as asys40's 168-point flatline at 30.4, rounding made the radicand
  negative, so the deviation, the z-normalized span and every distance to it were NaN. RRA then
  never reported the span and skipped it as a neighbour, which inflated other spans' distances.
  The same happened to constant integer spans once PAA shortened them to a compared length. The
  formula dates from the first release. RRA now uses the corrected two-pass formula of jmotif-sax
  master (e66ecee), var = (Σd² − (Σd)²/n) / n, clamped at 0, and treats a NaN deviation as below
  the threshold. **Results change.** Distances differ in the last digits on every series (at most
  3e-8 relative where the discords stay the same). On 73 sample-data runs, 71 report the same
  discords. In the other two, `asys40` with RePair (w=100, p=4, a=4, EXACT) now reports the
  flatline (4200, length 54) as its top discord, and `usgs_james_river` (Sequitur, w=100, p=4,
  a=4, NONE) swaps its second and third discords: the flat span at 181103 had NaN distances to
  shorter spans, which inflated its nearest-neighbour distance (0.526 → 0.437), while 117944
  stays at 0.461.
- **GUI file loading (GV-1).** A non-numeric row (a header, a blank line, a comma-separated row)
  ended the load. On the first load the model threw `NullPointerException`; after an earlier
  load the GUI showed the previous file's series under the new file's name; a blank line in
  mid-file truncated the series. This dates from the first GUI. The loader now skips such rows,
  as the CLI's reader does, and reports how many it skipped. A file with no numeric rows, or a
  row limit that is not a non-negative integer, fails the load with a message and leaves no
  series loaded.
- **'Cluster rules' after 'Prune rules' (GV-27).** Pruning keeps the original rule numbers, so
  they have gaps, and clustering looked rules up by 0..size−1 and threw
  `NullPointerException` at the first gap. This dates from 3.0.0, which added pruning.
  Clustering now iterates the rules it has. Unpruned grammars cluster as before.
- **RRASAMPLED and EXPERIMENT check their parameters (GV-2).** A grid step of 0 or less made the
  grid loop endless; `--subsample` above 1 sampled the parameters on the series padded with
  zeros; an alphabet size outside 2..20 made one grid point abort the whole run. The CLI now
  stops before reading the data, with a message naming the bad value, when a step is not
  positive, a minimum exceeds its maximum, the grid visits an alphabet size outside 2..20, or
  `--subsample` is outside (0, 1]. The grid maxima stay exclusive; making them inclusive waits
  for 3.1 (GV-3). *Superseded (ruling 18 of 2026-12-05, under Changed):* the maxima are
  inclusive now, and the alphabet check counts the maximum.
- **GUI RePair honours the 'sliding window' switch (GV-4).** With the switch off, RePair still
  ran a sliding window, with the hidden window field's value and the 'Segments number' as the
  PAA size; this dates from 2015, when RePair joined the GUI (issue #10). RePair now chunks the
  series as Sequitur does: one SAX letter per segment, rule intervals from the segment
  positions. With the switch on nothing changes.
- **Fat jar logs INFO.** `grammarviz2-*-jar-with-dependencies.jar` had no Logback
  configuration, so Logback fell back to DEBUG and the CLIs printed jmotif-sax's discord-search
  debug lines. The jar now carries an INFO configuration in the same console format
  (`src/assembly/logback.xml`, added by a custom assembly descriptor). The library jar on
  Maven Central still carries none. `-Dlogback.configurationFile=<file>` overrides it.
- **The normalization threshold must be > 0.** Since the options were added (the GUI field in
  1.0, the CLI options in 2015), `GrammarVizAnomaly`, `TS2SequiturGrammar`, the tinker tool
  `SamplerAnomaly` and the GUI's Options dialog accepted any z-normalization threshold. At 0,
  a negative value or NaN, jmotif-sax 2.0.3 divides a flat window by its standard deviation
  of 0 and maps the NaN values to the letter `a`. On ecg0606 with 200 points of 0.5 inserted
  at 1000 (window 100, PAA 4, alphabet 4) the window at 1050 became `aaaa` instead of `cccc`;
  RRA's first discord, at 1005, had a nearest-neighbour distance of 0.110 at 0 and -0.01
  where 0.01 gives 0.474, and at NaN the second discord moved from 419 to 1177. The CLIs
  exited 0 with no warning. They now stop while parsing the arguments, print
  `normalization threshold must be finite and > 0, got 0.0` (the value given) without a stack
  trace, and
  exit non-zero: `GrammarVizAnomaly` and `TS2SequiturGrammar` 1, `SamplerAnomaly` 255, the
  codes their other parsing errors use. Their other parsing errors, such as
  `--threshold abc`, now also print only the message. `TestCliThresholdExit` runs each CLI in
  a child JVM and checks its stderr and exit code. The Options dialog shows the message,
  stays open and saves nothing, so the session keeps its threshold; before, it saved the
  value. `+Infinity` is rejected too (see "The normalization threshold must be finite" under
  Changed). Passing 0 now fails; the defaults
  (`GrammarVizAnomaly` and `TS2SequiturGrammar` 0.01, `SamplerAnomaly` 0.5, GUI 0.05) are
  unchanged here; ruling 87 later set SamplerAnomaly's to 0.01 (above). The check matches
  jmotif-sax's pending rule (jMotif/SAX#46). (Corrected
  2026-12-05: this entry gave the message as `must be > 0`; ruling 19 changed it to `must be
  finite and > 0` before any release printed it.)
- **The Options dialog reads the threshold as typed.** Since the field was added (1.0), it
  used a US number format that rounded the text to 3 decimals when the field lost focus,
  wrote 1000 as `1,000`, and read `1e-3` as 1 and `0,05` as 5. A threshold of 0.0005 or less
  was saved as 0, and 0.0006 as 0.001, with no message; `Infinity` was reverted to the last
  value. The field is now plain text, read with `Double.parseDouble`: 0.0005, 1000, `1e-3`
  and `Infinity` are saved as typed, and text that is not a number, such as `0,05`, gets the
  warning (`normalization threshold must be a number > 0, got "0,05"`). The field shows the
  session's value with `Double.toString`, which reads back to the same value. *Superseded in
  part (rulings 10 and 19 of 2026-12-05, under Changed):* `Infinity` is now refused, and the
  warning reads `must be a finite number > 0`.
- **The CLIs reject unknown options.** In every release with these CLIs (from
  grammarviz2-1.0.0, 2021), JCommander put every argument they did not recognise into an
  unused list, so `--bogus 5`, a stray word or `--threshold=0.5` (JCommander reads only
  `--threshold 0.5`) was ignored and the CLI ran on its defaults with exit 0. Before that
  release the CLIs existed only on master and in the 2015 tag `cli_pre-release`, with
  JCommander 1.48, which rejected an unknown option with `ParameterException: Unknown option`
  and ignored only stray words; f276598 (2021-12-29) moved to 1.78, which ignores both.
  `SamplerAnomaly --help` was ignored the same way: with `-d` and `-o` the run went ahead,
  and without one of them it ended in a `NullPointerException`. The three CLIs now stop
  while parsing the arguments and print one line without a stack trace,
  `unknown option: --bogus` or `unexpected argument: stray`, and exit with the codes of their
  other parsing errors (`GrammarVizAnomaly` and `TS2SequiturGrammar` 1, `SamplerAnomaly`
  255). `SamplerAnomaly --help` and `-h` print the usage and exit 0, as the other two already
  did. A bad `-b` or `--subsample` with
  `RRASAMPLED` or `EXPERIMENT` (GV-2 above) now also prints only its message, with exit 1 as
  before; it printed the `IllegalArgumentException` with a stack trace. The other algorithms
  still ignore `-b` and `--subsample`. Valid command lines give the same output as before.
  `TestOptionParameters` checks the parameter classes and `TestCliOptionsExit` runs each CLI
  in a child JVM.

### Fixed: GUI and packaging
- **The parameter guesser ends when a PAA bound or a step is near 2147483647 (GV2-P1-08).** Its
  int loop counters wrapped round, so the run never ended and Stop could not end it. The loops
  now use long counters and stop the PAA at the window; Stop ends the run.
- **The Rules periodicity tab shows Period and Period error (GV2-P1-09, ruling 81).** Every
  release showed 0 for both: the code that set them was commented out from the start (1f9eabc,
  August 2014). Period is the mean gap between consecutive occurrence starts, in points; Period
  error is the population standard deviation of those gaps. A rule with one occurrence shows
  blank cells.
- **The About dialog shows its text (GV2-P1-13).** `AboutText.html` sat in `src/resources`,
  which Maven does not package, so no jar on Maven Central (1.0.0, 3.0.0 to 3.0.7) had it and
  the dialog was empty. It is now in `src/main/resources`.
- **The release build checks the javadoc (GV2-P1-18, ruling 40).** The release profile no longer
  turns doclint off, and a javadoc error fails it; the five errors (`<tt>` in
  `tinker/Interval.java`) are fixed.
- **The self-contained jar leaves out two dependency files (GV2-P1-18).** jmotif-sax 2.0.3's
  `simplelogger.properties` and the root `module-info.class` (logback-classic's, which won over
  logback-core's and MigLayout's) are excluded with SLF4J's under `META-INF/versions/9`, as in
  GI.

### Changed
- **RRASAMPLED and EXPERIMENT grid maxima are inclusive (ruling 18 of 2026-12-05, GV-3).** A
  `-b` grid now visits `min, min + step, ...` up to and including the largest value that does
  not exceed the maximum, as jMotif/GI's `RulePrunerPrinter` does with GI#46. Since the sampler
  was added (a9356cb, September 2015; its parent has no grid loop; first released in
  grammarviz2-1.0.0) the loops stopped before the maximum: in 1.0.0 and 3.0.7 EXPERIMENT with
  `-b "100 120 20 4 5 1 3 4 1"` sampled one point, 100,4,3; it now samples eight, windows 100
  and 120, PAA 4 and 5, alphabets 3 and 4. A minimum equal to its maximum is one value, so
  `100 100 10 4 4 1 4 4 1` samples 100,4,4 where it was rejected as an empty grid. The alphabet
  check counts the maximum, so `2 21 1` is rejected (`the grid visits alphabet sizes 2..21,
  outside 2..20, ...`). **Results change** for every grid in which a step reaches a maximum,
  including the default `10 100 10 10 50 10 2 12 2`, which now visits windows 10 to 100, PAA
  sizes 10 to 50 and alphabet sizes 2 to 12 (before: up to 90, 40 and 10). A grid in which no
  step reaches a maximum, such as `100 145 20 4 7 2 3 6 2`, visits the same points as before.
  The window-versus-series check counts the maximum too: with `--subsample 0.25` on 2,299
  points, `-b "500 600 100 4 6 1 3 5 1"` ran on window 500 in 3.0.7 and now stops with `the
  grid visits window sizes up to 600, which exceeds the 575 points --subsample 0.25 keeps of
  2299`. The GUI parameter guesser was already inclusive. The loop counters are `long`, so a
  maximum near `Integer.MAX_VALUE` cannot overflow them.
- **A grid in which every PAA size exceeds every window size is rejected before the data is
  read (ruling 6).** The grid skips a PAA size larger than the window, so such a grid samples
  no point. RRASAMPLED and EXPERIMENT ended in `IndexOutOfBoundsException` (exit 1) in 1.0.0,
  and in 3.0.7 read the data, logged "no valid parameter samples" and exited 0. They now print
  `the PAA minimum 30 exceeds the largest window size 20, so the grid samples no point: "10 20
  10 30 40 10 2 5 1"` and exit 1, the code of the other grid errors, without reading the input
  file. The largest window size is the last one the grid visits. The check comes after the
  other grid checks, in the order and with the message of GI's `GridBoundariesValidator`.
- **An empty series gets its own message in RRASAMPLED and EXPERIMENT.** With an empty data
  file the grid check printed `--subsample NaN keeps 0 of the 0 points` on master, naming a
  fraction that was not set; 3.0.7 ended in a `SAXException` stack trace. Both algorithms now
  print `the series is empty` and exit 1, with or without `--subsample`. The series checks run
  in GI's order: the empty series, then `--subsample` keeping 0 points, then the largest grid
  window.
- **NaN values are imputed by linear interpolation (ruling 1).** The GUI loader and the three
  CLIs (`GrammarVizAnomaly`, `TS2SequiturGrammar`, `SamplerAnomaly`) replace each NaN before
  any other work: a run of NaN between the valid values at `i0` and `i1` gets `x0 + (x1 - x0)
  * (k - i0) / (i1 - i0)` at each `k`; NaN before the first valid value take that value, and
  NaN after the last take that one. jmotif-sax (jMotif/SAX#52), jmotif-R and saxpy use the
  same expression, so the four agree bit for bit. GrammarViz has its own copy,
  `net.seninp.util.NaNImputation`, until it pins a jmotif-sax release with
  `TSProcessor.interpolateNaN`. `RRAImplementation.series2RRAAnomalies` and
  `findBestDiscordForIntervals` impute the series they are given too. Infinite values are kept,
  and a NaN between an infinite value and another valid value stays NaN, because the
  expression computes `inf - inf`; jMotif/SAX#52 does the same.
  The CLIs log `replaced 8 NaN values by linear interpolation`; the GUI's log pane shows the
  count with the file name, `model: replaced 8 NaN values of <file> by linear interpolation`.
  A series of NaN only is an error: the CLIs print `unable to impute NaN: all
  5 values of the series are NaN` and exit 1 (`SamplerAnomaly` 255), and the GUI shows the
  message and keeps no series. Before, the CLIs passed NaN on to jmotif-sax and RRA compared
  spans that held NaN: on the first 800 points of ecg0606 with 8 NaN (at 0, 1, 250, 400 to 403
  and 799), `GrammarVizAnomaly -alg RRA -w 100 -n 2` reported discords at 540 and 251 in 3.0.7,
  and at 0 and 137 with a distance of `Double.MAX_VALUE` in 1.0.0; it now reports 419 and 132,
  the discords of the imputed series. The GUI loader skipped NaN rows (GV-1 above; in 3.0.7 a
  NaN row ended the load, and the series held only the rows before it); it now keeps them, and
  they count toward the row limit. A row of `Infinity` is still skipped. **Results change** for
  every series that holds a NaN; series without NaN give the same results as before.
- **RRA reports no discord whose nearest-neighbour distance is below 1e-9 (ruling 2).** Such a
  distance is the round-off of a repeating pattern. RRA now stops when the best remaining
  candidate's distance is below `RRAImplementation.DISCORD_TOLERANCE` (1e-9, strictly), returns
  the discords found so far, and logs one INFO line (`stopping the discord search: the best
  remaining candidate, at 450, has the NN distance 5.201939223160395E-16, below the tolerance 1.0E-9; 0
  discords found`). Every release stopped only at a distance of exactly 0: ten periods of
  `sin(2 pi i / 50)` with one rule per period gave three discords in 1.0.0 and 3.0.7, at 450,
  300 and 350 with distances of about 5e-16, and now give none. `RRAValidation.isValidDiscord`
  rejects a distance below the tolerance. BRUTEFORCE and HOTSAX come from jmotif-sax 2.0.3 and
  are unchanged; they get the same tolerance when GrammarViz pins the jmotif-sax release with
  jMotif/SAX#52. **Results change** only where a reported RRA discord had a distance below
  1e-9.
- **The GUI's SAX fields take the ranges of ruling 5.** Process data now refuses a window below
  2, a PAA size below 1, an alphabet size outside 2..20, and, with a sliding window, a PAA size
  larger than the window, with a message such as `window size must be an integer >= 2, got
  "1"` or `PAA size must not exceed the window size 10, got "11"`; the session keeps its
  settings. **Values refused now that Process data accepted before:** a window of 1, a PAA size
  of 0, and, with a sliding window, a PAA size larger than the window, for which 3.0.7 logged
  `SAXException: PAA size can't be greater than the timeseries size.` With the sliding window
  off, the PAA field is the number of segments and may exceed the window.
- **CLI arguments that start with @ are taken literally (ruling 11).** JCommander reads an
  argument that starts with `@` as a file of further arguments, and the three CLIs left that on
  in every release: in 1.0.0 and 3.0.7, `-i @ecg.csv` looked for a file `ecg.csv` and ended in
  `ParameterException: Could not read file ecg.csv` with a stack trace (exit 1;
  `SamplerAnomaly` 255). They now build their parser with `expandAtSign(false)`, so `-i
  @ecg.csv` reads the file `@ecg.csv`. A command line that kept its arguments in an @ file must
  give them directly.
- **The normalization threshold must be finite (rulings 10 and 19).** `GrammarVizAnomaly`,
  `TS2SequiturGrammar`, `SamplerAnomaly` and the Options dialog accepted `+Infinity`, which
  makes every window flat, so every SAX word is the same: in 3.0.7 `GrammarVizAnomaly -alg RRA
  -w 100 --threshold Infinity` on ecg0606 reported 0 discords and exited 0. They now reject it
  with the message and exit code of a threshold of 0. Every rejected value (0, negative, NaN,
  an infinity) gets `normalization threshold must be finite and > 0, got Infinity` (the value
  given), as in jmotif-R, jmotif-sax and GI; in the Options dialog, text that is not a number
  gets `normalization threshold must be a finite number > 0, got "0,05"`.
- **Library users no longer inherit Logback (GV-10).** `logback-classic` reached every project
  that depends on `net.seninp:grammarviz2`, from GrammarViz's own runtime dependency (since
  3.0.1; compile scope before) and from jmotif-gi 2.1.1's. A consumer with its own SLF4J
  provider got two, and SLF4J picked one. Logback is now an optional dependency, and jmotif-gi
  2.2.0 declares its own optional too, so no exclusion is needed. The CLIs, the GUI and the self-contained jar still log INFO
  through Logback. A project that relied on the transitive Logback must add it itself.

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
