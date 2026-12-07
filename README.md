# GrammarViz — grammar-based time series pattern discovery

[![build](https://github.com/GrammarViz2/grammarviz2_src/actions/workflows/maven.yml/badge.svg)](https://github.com/GrammarViz2/grammarviz2_src/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/net.seninp/grammarviz2)](https://central.sonatype.com/artifact/net.seninp/grammarviz2)
[![coverage](https://codecov.io/github/GrammarViz2/grammarviz2_src/graph/badge.svg?branch=master)](https://codecov.io/github/GrammarViz2/grammarviz2_src?branch=master)
[![License](https://img.shields.io/github/license/GrammarViz2/grammarviz2_src)](LICENSE)

GrammarViz is a Java application, with a GUI and a command line interface, for exploring
time series. It discretizes the series with SAX, infers a grammar from the resulting words
with Sequitur or RePair, and uses the grammar rules to find recurrent patterns (motifs) and
anomalies (discords) of variable length. It is released under
[GPL v2.0](https://www.gnu.org/licenses/old-licenses/gpl-2.0.en.html). The
[project site](https://grammarviz2.github.io/grammarviz2_site/) has the full description and
tutorials.

**Also in:** Java ([SAX](https://github.com/jMotif/SAX)) · R ([jmotif](https://cran.r-project.org/package=jmotif)) · Python ([saxpy](https://pypi.org/project/saxpy/)) — related: [GI](https://github.com/jMotif/GI), [SAX-VSM](https://github.com/jMotif/sax-vsm_classic), [conformance tests](https://github.com/jMotif/jmotif-conformance)

## Install

The self-contained jar, `grammarviz2-3.1.0-jar-with-dependencies.jar`, is attached to the
[3.1.0 release](https://github.com/GrammarViz2/grammarviz2_src/releases/tag/v3.1.0). To use
GrammarViz as a library, add it from Maven Central (also on
[GitHub Packages](https://github.com/GrammarViz2/grammarviz2_src/packages)):

```xml
<dependency>
  <groupId>net.seninp</groupId>
  <artifactId>grammarviz2</artifactId>
  <version>3.1.0</version>
</dependency>
```

Gradle: `implementation("net.seninp:grammarviz2:3.1.0")`

## In a nutshell

GrammarViz is a tool for *exploratory time series analysis*. Its GUI supports an
interactive workflow for finding recurrent and anomalous patterns of variable length [4]:

![GrammarViz 3.0 screen](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/src/resources/assets/screen.png)

The method combines continuous signal discretization with [SAX](https://github.com/jMotif/SAX) [1],
grammatical inference with [Sequitur](https://github.com/jMotif/GI) [2] and
[RePair](https://github.com/jMotif/GI) [3], and
[algorithmic (Kolmogorov) complexity](https://en.wikipedia.org/wiki/Kolmogorov_complexity).
GrammarViz 3.0 added grammar-rule pruning and automated selection of the discretization
parameters: it samples the parameter space and keeps the setting whose pruned grammar is the
most concise under an MDL-style score.

GrammarViz also implements the **Rule Density Curve** and **Rare Rule Anomaly (RRA)**
algorithms for time series anomaly discovery [5]. On the benchmark series below, RRA needs
far fewer calls to the distance function than HOT-SAX. The table counts those calls (fewer
is better); the last column shows the reduction RRA achieves over HOT-SAX:

| Dataset and SAX parameters         | Dataset size    | Brute Force          | HOT-SAX     | RRA        | Reduction |
|:-----------------------------------|--------:|---------------------:|------------:|-----------:|------:|
| [Daily commute](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/anomaly_pruned_hilbert_curve_4Sequitur.csv) (350,15,4)           | 17,175  | 271,442,101          | 879,067     | 112,405    | 87.2% |
| [Dutch power demand](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/dutch_power_demand.txt) (750,6,3)       | 35,040  | 1.13 * 10^9          | 6,196,356   | 327,950    | 95.7% |
| [ECG 0606](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/ecg0606_1.csv) (120,4,4)                 | 2,299   | 4,241,541            | 72,390      | 16,717     | 76.9% |
| [ECG 308](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/stdb_308_0.txt) (300,4,4)                  | 5,400   | 23,044,801           | 327,454     | 14,655     | 95.5% |
| [ECG 15](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/chfdbchf15_1.csv) (300,4,4)                   | 15,000  | 207,374,401          | 1,434,665   | 111,348    | 92.2% |
| [ECG 108](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/mitdbx_mitdbx_108_1.txt) (300,4,4)                  | 21,600  | 441,021,001          | 6,041,145   | 150,184    | 97.5% |
| [ECG 300](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/300_signal1.txt) (300,4,4)                  | 536,976 | 288 * 10^9           | 101,427,254 | 17,712,845 | 82.6% |
| [ECG 318](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/318_signal1.txt) (300,4,4)                  | 586,086 | 343 * 10^9           | 45,513,790  | 10,000,632 | 78.0% |
| [Respiration, NPRS 43](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/nprs43.txt) (128,5,4)     | 4,000   | 14,021,281           | 89,570      | 45,352     | 49.3% |
| [Respiration, NPRS 44](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/nprs44.txt) (128,5,4)     | 24,125  | 569,753,031          | 1,146,145   | 257,529    | 77.5% |
| [Video dataset](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/ann_gun_CentroidA1.csv) (150,5,3)      | 11,251  | 119,935,353          | 758,456     | 69,910     | 90.8% |
| [Shuttle telemetry, TEK14](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/TEK14.txt) (128,4,4) | 5,000   | 22,510,281           | 691,194     | 48,226     | 93.0% |
| [Shuttle telemetry, TEK16](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/TEK16.txt) (128,4,4) | 5,000   | 22,491,306           | 61,682      | 15,573     | 74.8% |
| [Shuttle telemetry, TEK17](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/data/TEK17.txt) (128,4,4) | 5,000   | 22,491,306           | 164,225     | 78,211     | 52.4% |

Distance-call counts measure search efficiency, not wall-clock time: on short series such as
ECG 0606, HOT-SAX often finishes first because building the grammar dominates RRA's run time.
The [anomaly CLI tutorial](https://grammarviz2.github.io/grammarviz2_site/anomaly/experience-a2/)
compares the two in more detail.

## Building

GrammarViz builds with Maven and Java 21. All dependencies, including `jmotif-sax` 2.1.0,
`jmotif-gi` 2.2.0, and `net.seninp:hierarchical-clustering` 2.0.0, resolve from Maven
Central. The `single` profile also builds the self-contained jar:

```text
$ mvn -Psingle package
...
[INFO] Results:
[INFO]
[INFO] Tests run: 261, Failures: 0, Errors: 0, Skipped: 0
...
[INFO] --- maven-assembly-plugin:3.8.0:single (make-assembly) @ grammarviz2 ---
[INFO] Building jar: target/grammarviz2-<version>-jar-with-dependencies.jar
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

## Running

The jar starts the GUI (main class `net.seninp.grammarviz.GrammarVizGUI`). This command
allows it up to 4 GB of memory:

```text
$ java -Xmx4g -jar target/grammarviz2-<version>-jar-with-dependencies.jar
```

## Command line interface

Three command line tools ship in the same jar; run any of them without arguments to print its
options. Each reads the series from the first whitespace-separated column of a text file. A
blank line, `nan`, `NaN` or `NA` is a missing value: it keeps its position and is filled by
linear interpolation. An infinite value (`inf`, `Infinity`, or a number such as `1e400` that
overflows) stops the run with an `Error:` line, as does any other error; a row whose first
column is other text, such as a header, is skipped.

`net.seninp.grammarviz.GrammarVizAnomaly` finds discords with brute force, HOT-SAX, RRA, RRA
on a pruned grammar, or RRA with sampled SAX parameters
(`-alg BRUTEFORCE | HOTSAX | RRA | RRAPRUNED | RRASAMPLED | EXPERIMENT`; EXPERIMENT logs
every point of the `-b` grid and runs RRAPRUNED with four of them).
Select the grammar inference algorithm with `-g SEQUITUR` (the default) or `-g REPAIR`. On
the bundled ECG 0606 series, RRA finds the known anomaly at position 430:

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

RRA visits candidates in a shuffled order. The CLI seeds the shuffle, so the distance-call
counts repeat from run to run; only the timing changes. The positions and distances do not
depend on the order. With `-o <prefix>`, the tool also
writes the nearest-neighbor distances to `<prefix>_distances.txt` and the rule density
curve to `<prefix>_coverage.txt`.

**Memory vs speed in RRA.** RRA compares the same grammar spans many times, so one search
caches each z-normalized span. `--span_cache_mb` caps that cache (default 256 MiB; the Java API
takes the same budget in `RRAImplementation.series2RRAAnomalies(..., Random, spanCacheMb)`).
The cap is a ceiling, not an allocation: the cache grows only to what the search needs. When
the cap is reached, new spans are computed on every call. `0` disables the cache. The results
are identical for every setting; only time and memory change. RRA search time with RePair,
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

Rule R7 captures the 14 normal heartbeats. The project site has step-by-step tutorials for
[anomaly discovery](https://grammarviz2.github.io/grammarviz2_site/anomaly/experience-a2/)
and [motif discovery](https://grammarviz2.github.io/grammarviz2_site/motif/experience-m2/)
from the command line.

`net.seninp.tinker.SamplerAnomaly` runs RRA with one set of parameters (`-d` input, `-o`
output, `-w`, `-p`, `-a`, `-n`, `--algorithm SEQUITUR | REPAIR`, RePair by default) and writes
one line per point of the series: the number of the discord that covers it, counted from 1,
or 0.

## Cross-implementation alignment

The SAX and grammar inference layers GrammarViz uses (sliding-window SAX, RePair, discord
search) are checked against the R and Python implementations in
[jmotif-conformance](https://github.com/jMotif/jmotif-conformance), and
`TestRRATierBConformance` in this repository pins its RRA region-overlap cases for ECG 0606.

## What's new

3.1.0 (2026-12-07):

- **Results change:** jmotif-gi 2.2.0 and jmotif-sax 2.1.0; RRA compares flat spans as zeros
  and stops below a 1e-9 distance; NaN values are imputed; RRASAMPLED and EXPERIMENT grids
  include their maxima. Most RRA results differ from 3.0.7; the README example keeps its five
  discords.
- **Now an error:** infinite values, out-of-range option values with any algorithm, unknown
  options and no arguments, each with one `Error:` line and no stack trace.
- **GUI:** the About dialog shows its text, the Options dialog's output files take effect, and
  the periodicity tab shows each rule's period.

3.0.7 (2026-12-04) fixed RRA with RePair, which did not exit, and the CLIs' `-o` and `-h`.

[CHANGELOG.md](CHANGELOG.md) lists every release since 3.0.0.

## References

[1] Lin, J., Keogh, E., Wei, L. and Lonardi, S., [*Experiencing SAX: a Novel Symbolic Representation of Time Series*](https://web.archive.org/web/2021/http://cs.gmu.edu/~jessica/SAX_DAMI_preprint.pdf). [DMKD Journal](https://doi.org/10.1007/s10618-007-0064-z), 2007.

[2] Nevill-Manning, C.G., Witten, I.H., *Identifying Hierarchical Structure in Sequences: A linear-time algorithm.* [arXiv:cs/9709102](https://arxiv.org/abs/cs/9709102), 1997.

[3] Larsson, N. J., Moffat, A., *Offline Dictionary-Based Compression*, Proceedings of the IEEE 88 (11): 1722–1732, doi:[10.1109/5.892708](https://doi.org/10.1109/5.892708), 2000.

## Citing this work

If you use GrammarViz, please cite [4]; for RRA, cite [5]. BibTeX entries are in [`citation.bib`](citation.bib).

[4] Pavel Senin, Jessica Lin, Xing Wang, Tim Oates, Sunil Gandhi, Arnold P. Boedihardjo, Crystal Chen, and Susan Frankenstein. 2018. GrammarViz 3.0: Interactive Discovery of Variable-Length Time Series Patterns. ACM Trans. Knowl. Discov. Data 12, 1, Article 10 (February 2018), 28 pages. DOI: https://doi.org/10.1145/3051126

[5] Senin, P., Lin, J., Wang, X., Oates, T., Gandhi, S., Boedihardjo, A.P., Chen, C., Frankenstein, S., Lerner, M.,  [**Time series anomaly discovery with grammar-based compression**](https://github.com/csdl/techreports/raw/master/techreports/2014/14-05/14-05.pdf), The International Conference on Extending Database Technology, EDBT 15.

## Made with Aloha!
![Made with Aloha!](https://raw.githubusercontent.com/GrammarViz2/grammarviz2_src/master/src/resources/assets/aloha.jpg)
