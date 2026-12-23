# GrammarViz — grammar-based time series pattern discovery

[![build](https://github.com/GrammarViz2/grammarviz2_src/actions/workflows/maven.yml/badge.svg)](https://github.com/GrammarViz2/grammarviz2_src/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/net.seninp/grammarviz2)](https://central.sonatype.com/artifact/net.seninp/grammarviz2)
[![coverage](https://codecov.io/github/GrammarViz2/grammarviz2_src/graph/badge.svg?branch=master)](https://codecov.io/github/GrammarViz2/grammarviz2_src?branch=master)
[![License](https://img.shields.io/github/license/GrammarViz2/grammarviz2_src)](LICENSE)

GrammarViz is a Java application, with a GUI and command-line tools, for exploring time
series. It discretizes the series with SAX [1], infers a grammar from the resulting words
with Sequitur [2] or RePair [3], and uses the grammar rules to find recurrent patterns (motifs)
and anomalies (discords) of variable length. It is released under [GPL-2.0-only](LICENSE). The
[project site](https://grammarviz2.github.io/grammarviz2_site/) has the full description and
tutorials.

![The GrammarViz GUI](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/src/resources/assets/screen.png)

**The jMotif SAX stack:** [jmotif-sax](https://github.com/jMotif/SAX) (Java: SAX, HOT-SAX, EMMA) · [jmotif-gi](https://github.com/jMotif/GI) (Java: Sequitur, RePair) · [sax-vsm](https://github.com/jMotif/sax-vsm_classic) (Java: SAX-VSM) · **GrammarViz** (Java: GUI, RRA) · [jmotif-R](https://github.com/jMotif/jmotif-R) (R) · [saxpy](https://github.com/seninp/saxpy) (Python) · [jmotif-conformance](https://github.com/jMotif/jmotif-conformance) (shared tests)

**Contents:** [Install and run](#install-and-run) · [In a nutshell](#in-a-nutshell) ·
[Command-line tools](#command-line-tools) ·
[Conventions](#conventions-shared-across-implementations) · [Performance](#performance) ·
[Development](#development) · [Latest release](#latest-release) · [References](#references)

## Install and run

GrammarViz requires Java 21 or newer. Download `grammarviz2-3.2.0-jar-with-dependencies.jar`
from the [3.2.0 release](https://github.com/GrammarViz2/grammarviz2_src/releases/tag/v3.2.0)
and start the GUI:

```text
$ java -Xmx4g -jar grammarviz2-3.2.0-jar-with-dependencies.jar
```

`-Xmx4g` allows it up to 4 GB of memory. The main class is
`net.seninp.grammarviz.GrammarVizGUI`. The jar bundles jmotif-sax 2.1.0 and jmotif-gi 2.2.0. To
use GrammarViz as a library, add it from Maven Central (the RRA entry point is
`RRAImplementation.series2RRAAnomalies`):

```xml
<dependency>
  <groupId>net.seninp</groupId>
  <artifactId>grammarviz2</artifactId>
  <version>3.2.0</version>
</dependency>
```

Gradle: `implementation("net.seninp:grammarviz2:3.2.0")`

## In a nutshell

GrammarViz prunes the grammar rules and can select the SAX parameters automatically [4]: it
samples the parameter space and keeps the setting at which pruning leaves the smallest share of
the grammar's rules.

GrammarViz also implements the **Rule Density Curve** and **Rare Rule Anomaly (RRA)**
algorithms for time series anomaly discovery [5]. Both follow from
[algorithmic (Kolmogorov) complexity](https://en.wikipedia.org/wiki/Kolmogorov_complexity): a
subsequence that the grammar cannot compress is a candidate anomaly. RRA is exact over its
candidate set; the candidates come from the grammar, so RRA can miss a discord that brute force
finds.

## Command-line tools

Three command-line tools ship in the same jar. `--help` prints a tool's options; with no
arguments a tool prints an `Error:` line, then its options, and exits non-zero. The examples run
from a checkout of this repository, which has the `data/` files and, after a build (see
[Development](#development)), the jar under `target/`; with the downloaded jar, give its path
after `-cp`. The project site has tutorials for
[anomaly discovery](https://grammarviz2.github.io/grammarviz2_site/anomaly/experience-a2/)
and [motif discovery](https://grammarviz2.github.io/grammarviz2_site/motif/experience-m2/)
from the command line. In the table, the last three columns give each tool's default, or its
name for the option.

| Option | Meaning | `GrammarVizAnomaly` | `TS2SequiturGrammar` | `SamplerAnomaly` |
|---|---|---|---|---|
| `-i`, `-d` | input file, required | `-i` | `-d` | `-d` |
| `-w` | SAX sliding window size, at least 2 | 170 | 30 | 30 |
| `-p` | PAA size, 1 to the window size | 4 | 6 | 4 |
| `-a` | SAX alphabet size, 2 to 20 | 4 | 4 | 3 |
| `--strategy` | numerosity reduction: `NONE`, `EXACT` or `MINDIST` | `EXACT` | `NONE` | `NONE` |
| `--threshold` | z-normalization threshold, finite and above 0 | 0.01 | 0.01 | 0.01 |
| `-n` | number of discords to report, at least 1 | 5 | see below | 5 |
| `-g`, `--algorithm` | grammar inference: `SEQUITUR` or `REPAIR` | `-g`, Sequitur | Sequitur only | `--algorithm`, RePair |

`EXACT` drops a word identical to the previous one, `MINDIST` drops a word whose MINDIST to the
previous one is zero, and `NONE` keeps every word. In `TS2SequiturGrammar`, `-n` is the number
of SAX worker threads, 1 to 256 (default 1). In `GrammarVizAnomaly`, `--algorithm` is the long
form of `-alg`.

### GrammarVizAnomaly: discord search

`net.seninp.grammarviz.GrammarVizAnomaly` finds discords. `-alg` selects the search:
`BRUTEFORCE`, `HOTSAX`, `RRA` (the default), `RRAPRUNED` (RRA on a pruned grammar),
`RRASAMPLED` (`RRAPRUNED` at the point of the `-b` grid that the sampler ranks first) or
`EXPERIMENT`. `-b` gives the grid as nine integers in one quoted argument: the minimum, maximum
and step of the window, the PAA size and the alphabet size (default
`"10 100 10 10 50 10 2 12 2"`).

`EXPERIMENT` logs every point of the `-b` grid, then runs `RRAPRUNED` four times: at the point
with the smallest grammar and at the point with the smallest pruned grammar, each chosen once
among all points and once among those with a coverage of at least 0.99 (among all points, if
none reaches it).

On ECG 0606 ([`data/ecg0606_1.csv`](data/ecg0606_1.csv)), RRA's first discord is the anomaly at
position 430:

```text
$ java -cp target/grammarviz2-<version>-jar-with-dependencies.jar net.seninp.grammarviz.GrammarVizAnomaly \
    -alg RRA -i data/ecg0606_1.csv -w 100 -p 5 -a 5 --strategy NONE
...
discord #0 "pos,calls,len,rule 430 14944 101 68", at 430 distance to closest neighbor: 0.06262134977715346, ...
discord #1 "pos,calls,len,rule 316 10108 101 54", at 316 distance to closest neighbor: 0.03448338808656916, ...
discord #2 "pos,calls,len,rule 24 11800 101 5", at 24 distance to closest neighbor: 0.03219813103166307, ...
discord #3 "pos,calls,len,rule 2082 18503 101 144", at 2082 distance to closest neighbor: 0.030021038948174848, ...
discord #4 "pos,calls,len,rule 1498 23040 101 184", at 1498 distance to closest neighbor: 0.021162714061274852, ...

5 discords found in 0d0h0m0s145ms
```

Each line gives the discord's position, the distance calls spent on it, its length and the
grammar rule it came from. The tool seeds RRA's shuffled visit order, so the distance-call
counts repeat from run to run; the positions and distances do not depend on the order.

With `-o <prefix>`, every search except `BRUTEFORCE` and `HOTSAX` also writes the
nearest-neighbor distances to `<prefix>_distances.txt` and the rule density curve to
`<prefix>_coverage.txt`. `EXPERIMENT` runs RRAPRUNED four times and writes each pair under its
own prefix: `<prefix>_min_grammar`, `<prefix>_min_pruned_grammar`, `<prefix>_covered_min_grammar`
and `<prefix>_covered_min_pruned_grammar`.

### TS2SequiturGrammar: grammar to a file

`net.seninp.grammarviz.cli.TS2SequiturGrammar` writes the Sequitur grammar of a series to a
file, with the start positions and lengths of the subsequences behind every rule; `--prune`
writes the pruned grammar instead:

```text
$ java -cp target/grammarviz2-<version>-jar-with-dependencies.jar net.seninp.grammarviz.cli.TS2SequiturGrammar \
    -d data/ecg0606_1.csv -o ecg_grammar.txt -w 100 -p 8 -a 4 --strategy EXACT
$ grep -A8 '^/// R7$' ecg_grammar.txt
/// R7
R7 -> 'bbcbbdab bbcbcdab', expanded rule string: 'bbcbbdab bbcbcdab '
subsequences starts: [62, 209, 506, 652, 798, 943, 1087, 1234, 1384, 1533, 1682, 1828, 1973, 2115]
subsequences lengths: [105, 107, 107, 105, 107, 106, 106, 106, 106, 107, 106, 107, 107, 107]
rule occurrence frequency 14
rule use frequency 4
min length 105
max length 107
mean length 106
```

Rule R7 captures the 14 normal heartbeats.

### SamplerAnomaly: per-point discord labels

`net.seninp.tinker.SamplerAnomaly` runs RRA with one set of parameters on the series read from
`-d` and writes one line per point of the series to `-o`: the number of the discord that covers
the point, counted from 1, or 0 where none does.

### Input format

Each tool reads the series from the first whitespace-separated column of a text file. A blank
line, `nan`, `NaN` or `NA` is a missing value: it keeps its position and is filled by linear
interpolation. A row whose first column is other text, such as a header, is skipped. An
infinite value (`inf`, `Infinity`, or a number that overflows, such as `1e400`) stops the run
with an `Error:` line.

## Conventions shared across implementations

The conformance suite, [jmotif-conformance](https://github.com/jMotif/jmotif-conformance),
checks the libraries under GrammarViz (sliding-window SAX, RePair, discord search) against
jmotif-R and saxpy. At its pins of 2026-12-21 (master commits of GrammarViz, jmotif-R and
saxpy), the three implementations report the same result in all fifteen of its RRA cases; eight
of the cases assert the exact top span. `TestRRATierBConformance` in this repository checks RRA
with RePair on ECG 0606 against the discord regions of the suite's `rra_discord` cases.

GrammarViz 3.2.0 follows the stack's rules for RRA:

- every interval outside a candidate's exclusion zone is a neighbor;
- a grammar-rule interval is reported only if some interval of the same length starts outside
  its exclusion zone;
- under `EXACT` and `MINDIST`, a rule interval ends with the last window that its last word
  stands for;
- a stretch of points that no rule covers is a candidate with at least max(2, PAA) points, and
  with at least max(2, PAA, window) points if it touches either end of the series;
- NaN values are imputed;
- no discord is reported below a nearest-neighbor distance of 1e-9.

jmotif-R and saxpy follow the same rules, with RePair or Sequitur, on their masters and in any
release after jmotif-R 1.4.0 and saxpy 2.4.0. Those two releases differ in three ways: they have
RePair only; under `EXACT` and `MINDIST` they end a rule interval with the first window of its
last word; and they keep a short stretch at a series end as a candidate. saxpy 2.4.0 differs in
a fourth: when a stretch that no rule covers and a rule interval have the same nearest-neighbor
distance, it can report the rule interval first, where GrammarViz and jmotif-R report the
stretch. The conformance suite's RRA cases use RePair (`-g REPAIR`); `GrammarVizAnomaly`
defaults to Sequitur.

## Performance

### RRA and HOT-SAX: distance calls

On the 14 series below, RRA makes fewer calls to the distance function than HOT-SAX. The table
is Table 1 of [5], measured with the 2015 implementation; the last column is the reduction RRA
achieves over HOT-SAX.

| Dataset (window, PAA, alphabet)    | Length  | Brute force          | HOT-SAX     | RRA        | Reduction |
|:-----------------------------------|--------:|---------------------:|------------:|-----------:|------:|
| [Daily commute](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/anomaly_pruned_hilbert_curve_4Sequitur.csv) (350,15,4)           | 17,175  | 271,442,101          | 879,067     | 112,405    | 87.2% |
| [Dutch power demand](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/dutch_power_demand.txt) (750,6,3)       | 35,040  | 1.13 * 10^9          | 6,196,356   | 327,950    | 94.7% |
| [ECG 0606](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/ecg0606_1.csv) (120,4,4)                 | 2,299   | 4,241,541            | 72,390      | 16,717     | 76.9% |
| [ECG 308](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/stdb_308_0.txt) (300,4,4)                  | 5,400   | 23,044,801           | 327,454     | 14,655     | 95.5% |
| [ECG 15](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/chfdbchf15_1.csv) (300,4,4)                   | 15,000  | 207,374,401          | 1,434,665   | 111,348    | 92.2% |
| [ECG 108](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/mitdbx_mitdbx_108_1.txt) (300,4,4)                  | 21,600  | 441,021,001          | 6,041,145   | 150,184    | 97.5% |
| [ECG 300](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/300_signal1.txt) (300,4,4)                  | 536,976 | 288 * 10^9           | 101,427,254 | 17,712,845 | 82.6% |
| [ECG 318](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/318_signal1.txt) (300,4,4)                  | 586,086 | 343 * 10^9           | 45,513,790  | 10,000,632 | 78.0% |
| [Respiration, NPRS 43](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/nprs43_fragment.txt) (128,5,4)     | 4,000   | 14,021,281           | 89,570      | 45,352     | 49.3% |
| [Respiration, NPRS 44](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/nprs44.txt) (128,5,4)     | 24,125  | 569,753,031          | 1,146,145   | 257,529    | 77.5% |
| [Video dataset](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/ann_gun_CentroidA1.csv) (150,5,3)      | 11,251  | 119,935,353          | 758,456     | 69,910     | 90.8% |
| [Shuttle telemetry, TEK14](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/TEK14.txt) (128,4,4) | 5,000   | 22,510,281           | 691,194     | 48,226     | 93.0% |
| [Shuttle telemetry, TEK16](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/TEK16.txt) (128,4,4) | 5,000   | 22,491,306           | 61,682      | 15,573     | 74.8% |
| [Shuttle telemetry, TEK17](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/TEK17.txt) (128,4,4) | 5,000   | 22,491,306           | 164,225     | 78,211     | 52.4% |

Two cells correct the paper's print: the ECG 0606 length (2,299, the file's; the paper has
2,300) and the Dutch power demand reduction (94.7%, from the row's counts; the paper has
95.7%).

GrammarViz 3.1.0 gave other counts on 2026-12-18; 3.2.0 was not re-measured. In one run per
series with the row's SAX parameters, Sequitur and `EXACT`, and with the calls summed over three
discords, RRA made 68% to 97% fewer calls than HOT-SAX across the 14 series; on ECG 0606, 4,607
against 35,173. HOT-SAX counts vary from run to run, because only RRA's order is seeded.

Distance calls and wall-clock time are different measures. Since jmotif-sax 2.0.3, HOT-SAX has
the lower wall-clock time on every series of the conformance suite's benchmark of 2026-12-03,
which runs ECG 0606, ECG 15 and two longer tiled series with RePair, `NONE` and one discord. In
the single runs on the 14 series above (the tool's own elapsed time, a new JVM per run, two cores
of a shared AMD Ryzen 9 5950X, Java 21, 2026-12-18), HOT-SAX finished first on 9 or 10 and RRA on
the rest, the shuttle series within the noise of a single run.

### RRA span cache

RRA compares the same grammar spans many times, so a search caches each z-normalized span it
computes. `GrammarVizAnomaly --span_cache_mb` caps that cache (default 256 MiB). The Java API
takes the same budget as the last argument of `RRAImplementation.series2RRAAnomalies`. The cache
grows as the search needs, up to the cap; past it, new spans are computed on every call. `0`
disables the cache. The results are identical for every setting. RRA search time with RePair,
`-w 100 -p 4 -a 4`, two discords:

<!-- span-budget:start -->
| `--span_cache_mb` | stdb_308 (n = 5,400) | dutch_power (n = 35,040) |
|---|---:|---:|
| 0 (off) | 0.072 s | 0.63 s |
| 16 | 0.057 s | 0.49 s |
| 64 | 0.054 s | 0.26 s |
| 256 (default) | 0.053 s | 0.25 s |

_Generated 2026-12-07 09:41 UTC by `java -cp target/grammarviz2-<version>-jar-with-dependencies.jar scripts/SpanBudget.java --update-readme` (GrammarViz 3.1.0 (f03e354), Java 21.0.13.1, AMD Ryzen 9 5950X 16-Core Processor; best of 5)._
<!-- span-budget:end -->

## Development

GrammarViz builds with Maven 3.9 or newer and Java 21 or newer. All dependencies resolve from
Maven Central. `mvn package` runs the tests and builds the library jar; with `-Psingle` it
builds the self-contained jar too:

```text
$ mvn -Psingle package
...
[INFO] Building jar: .../target/grammarviz2-<version>-jar-with-dependencies.jar
[INFO] BUILD SUCCESS
```

## Latest release

**3.2.0** (2026-12-23)

- **Results change:** a stretch that no rule covers and that touches either end of the series
  is an RRA candidate only with at least max(2, PAA, window) points; elsewhere max(2, PAA)
  still suffices. Results change, under `NONE` too, where such a stretch was a discord or a
  discord's nearest neighbor: on ECG 0606 with Sequitur, `-w 100 -p 5 -a 5 --strategy EXACT`,
  RRA's first discord moves from 2290 to 362.
- **Interface:** `GrammarVizAnomaly.filterZeroIntervalsForAnomalySearch`,
  `RRAIntervalBuilder.fromGrammarRules` and `buildFromGrammarRules` take the window size; the
  overloads without it are removed.
- **Fixed:** the RRA log says that rule intervals cover the whole series only when they do.

[CHANGELOG.md](CHANGELOG.md) lists every release since 3.0.0.

## References

[1] Lin, J., Keogh, E., Wei, L., Lonardi, S., *Experiencing SAX: a novel symbolic representation of time series*, Data Mining and Knowledge Discovery, 15(2), 107–144, 2007. https://doi.org/10.1007/s10618-007-0064-z ([preprint](https://web.archive.org/web/2021/http://cs.gmu.edu/~jessica/SAX_DAMI_preprint.pdf))

[2] Nevill-Manning, C.G., Witten, I.H., *Identifying Hierarchical Structure in Sequences: A linear-time algorithm*, arXiv:cs/9709102, 1997. https://arxiv.org/abs/cs/9709102

[3] Larsson, N.J., Moffat, A., *Off-line dictionary-based compression*, Proceedings of the IEEE, 88(11), 1722–1732, 2000. https://doi.org/10.1109/5.892708

[4] Senin, P., Lin, J., Wang, X., Oates, T., Gandhi, S., Boedihardjo, A.P., Chen, C., Frankenstein, S., *GrammarViz 3.0: Interactive Discovery of Variable-Length Time Series Patterns*, ACM Transactions on Knowledge Discovery from Data, 12(1), 1–28, 2018. https://doi.org/10.1145/3051126

[5] Senin, P., Lin, J., Wang, X., Oates, T., Gandhi, S., Boedihardjo, A.P., Chen, C., Frankenstein, S., *Time series anomaly discovery with grammar-based compression*, Proceedings of the 18th International Conference on Extending Database Technology (EDBT), 481–492, 2015. https://doi.org/10.5441/002/edbt.2015.42

## Citing this work

If you use GrammarViz, please cite [4]; for RRA, cite [5]. BibTeX entries are in
[`citation.bib`](citation.bib).

## Made with Aloha!
![Made with Aloha!](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/src/resources/assets/aloha.jpg)
