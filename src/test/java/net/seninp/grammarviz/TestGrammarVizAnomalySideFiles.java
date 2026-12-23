package net.seninp.grammarviz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.anomaly.AnomalyAlgorithm;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * Issue #113: GrammarVizAnomaly -o side files wrote Double.MAX_VALUE when no position lay more
 * than a window away, overwrote distances[ruleStart] with later intervals sharing the same start,
 * and in EXPERIMENT mode overwrote the same pair of files four times.
 */
public class TestGrammarVizAnomalySideFiles {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private String savedIn;
  private String savedOut;
  private AnomalyAlgorithm savedAlg;
  private int savedDiscords;
  private int savedWindow;
  private int savedPaa;
  private int savedAlphabet;
  private NumerosityReductionStrategy savedNr;
  private double savedThreshold;
  private GIAlgorithm savedGi;
  private String savedGrid;
  private double savedSubsample;
  private double savedCache;

  @Before
  public void saveParameters() {
    savedIn = GrammarVizAnomalyParameters.IN_FILE;
    savedOut = GrammarVizAnomalyParameters.OUT_FILE;
    savedAlg = GrammarVizAnomalyParameters.ALGORITHM;
    savedDiscords = GrammarVizAnomalyParameters.DISCORDS_NUM;
    savedWindow = GrammarVizAnomalyParameters.SAX_WINDOW_SIZE;
    savedPaa = GrammarVizAnomalyParameters.SAX_PAA_SIZE;
    savedAlphabet = GrammarVizAnomalyParameters.SAX_ALPHABET_SIZE;
    savedNr = GrammarVizAnomalyParameters.SAX_NR_STRATEGY;
    savedThreshold = GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD;
    savedGi = GrammarVizAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION;
    savedGrid = GrammarVizAnomalyParameters.GRID_BOUNDARIES;
    savedSubsample = GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION;
    savedCache = GrammarVizAnomalyParameters.SPAN_CACHE_MB;
  }

  @After
  public void restoreParameters() {
    GrammarVizAnomalyParameters.IN_FILE = savedIn;
    GrammarVizAnomalyParameters.OUT_FILE = savedOut;
    GrammarVizAnomalyParameters.ALGORITHM = savedAlg;
    GrammarVizAnomalyParameters.DISCORDS_NUM = savedDiscords;
    GrammarVizAnomalyParameters.SAX_WINDOW_SIZE = savedWindow;
    GrammarVizAnomalyParameters.SAX_PAA_SIZE = savedPaa;
    GrammarVizAnomalyParameters.SAX_ALPHABET_SIZE = savedAlphabet;
    GrammarVizAnomalyParameters.SAX_NR_STRATEGY = savedNr;
    GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD = savedThreshold;
    GrammarVizAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION = savedGi;
    GrammarVizAnomalyParameters.GRID_BOUNDARIES = savedGrid;
    GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION = savedSubsample;
    GrammarVizAnomalyParameters.SPAN_CACHE_MB = savedCache;
  }

  @Test
  public void rraDistancesSideFileOmitsDoubleMaxValue() throws Exception {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 120; i++) {
      sb.append(Math.sin(i * 2 * Math.PI / 20) + (i % 7 == 0 ? 0.01 : 0.0)).append('\n');
    }
    Path input = tmp.newFile("short.csv").toPath();
    Files.writeString(input, sb.toString(), StandardCharsets.UTF_8);
    Path prefix = tmp.getRoot().toPath().resolve("out");

    GrammarVizAnomaly.main(new String[] { "-alg", "RRA", "-i", input.toString(), "-w", "65",
        "-p", "4", "-a", "4", "--strategy", "NONE", "-n", "1", "-o", prefix.toString() });

    Path distFile = tmp.getRoot().toPath().resolve("out_distances.txt");
    Path covFile = tmp.getRoot().toPath().resolve("out_coverage.txt");
    assertTrue(Files.exists(covFile));
    assertTrue(Files.exists(distFile));
    List<String> lines = Files.readAllLines(distFile, StandardCharsets.UTF_8);
    assertEquals(120, lines.size());
    for (String line : lines) {
      String[] parts = line.split(",");
      double dist = Double.parseDouble(parts[1]);
      assertFalse("unexpected Double.MAX_VALUE in " + line, dist == Double.MAX_VALUE);
    }
  }

  @Test
  public void experimentWritesDistinctSideFilesPerRun() throws Exception {
    Path prefix = tmp.getRoot().toPath().resolve("exp");

    GrammarVizAnomaly.main(new String[] { "-alg", "EXPERIMENT", "-i", "data/ecg0606_1.csv",
        "-b", "100 120 20 4 5 1 3 4 1", "-n", "1", "-o", prefix.toString() });

    String[] suffixes = { "min_grammar", "min_pruned_grammar", "covered_min_grammar",
        "covered_min_pruned_grammar" };
    for (String s : suffixes) {
      Path cov = tmp.getRoot().toPath().resolve("exp_" + s + "_coverage.txt");
      Path dist = tmp.getRoot().toPath().resolve("exp_" + s + "_distances.txt");
      assertTrue("missing " + cov, Files.exists(cov));
      assertTrue("missing " + dist, Files.exists(dist));
      assertTrue("empty " + cov, Files.size(cov) > 0);
      assertTrue("empty " + dist, Files.size(dist) > 0);
    }
  }

  /**
   * Two intervals start at 0: [0, 10) has an exact copy at 20 (distance 0), [0, 20) has none. The
   * line for 0 keeps the larger distance with its interval's length; the line for 30, whose only
   * interval has a copy, keeps distance 0 with the length 10. Before, the last interval of a start
   * overwrote the earlier ones.
   */
  @Test
  public void sharedStartKeepsTheLargestDistanceAndItsLength() throws Exception {
    double[] ts = new double[60];
    for (int i = 0; i < ts.length; i++) {
      ts[i] = (i % 10) + (i >= 10 && i < 20 ? 5.0 : 0.0);
    }
    List<RuleInterval> intervals = new ArrayList<RuleInterval>();
    intervals.add(new RuleInterval(2, 0, 20, 1));
    intervals.add(new RuleInterval(1, 0, 10, 2));
    intervals.add(new RuleInterval(1, 30, 40, 2));
    String prefix = tmp.getRoot().toPath().resolve("shared").toString();

    GrammarVizAnomaly.writeSideFiles(prefix, ts, new int[ts.length], intervals);

    List<String> lines = Files.readAllLines(Path.of(prefix + "_distances.txt"),
        StandardCharsets.UTF_8);
    assertEquals(ts.length, lines.size());
    double far = nearestNeighbourDistance(ts, 0, 20);
    assertTrue(far > 0);
    String[] first = lines.get(0).split(",");
    assertEquals("0", first[0]);
    assertEquals(far, Double.parseDouble(first[1]), 1e-9);
    assertEquals("20.0", first[2]);
    assertEquals("30,0.0,10.0", lines.get(30));
    assertEquals("1,0.0,0.0", lines.get(1));
  }

  /** The distance from [start, start + len) to its nearest neighbour more than len away. */
  private static double nearestNeighbourDistance(double[] ts, int start, int len) {
    double best = Double.MAX_VALUE;
    for (int j = 0; j <= ts.length - len; j++) {
      if (Math.abs(start - j) > len) {
        double sum = 0;
        for (int k = 0; k < len; k++) {
          double d = ts[start + k] - ts[j + k];
          sum += d * d;
        }
        best = Math.min(best, Math.sqrt(sum));
      }
    }
    return best;
  }

  /** [0, 10) of 20 points has no neighbour more than 10 away: every line is 0,0.0,0.0. */
  @Test
  public void anIntervalWithoutANeighbourWritesZeros() throws Exception {
    double[] ts = new double[20];
    for (int i = 0; i < ts.length; i++) {
      ts[i] = i % 10;
    }
    List<RuleInterval> intervals = new ArrayList<RuleInterval>();
    intervals.add(new RuleInterval(1, 0, 10, 1));
    String prefix = tmp.getRoot().toPath().resolve("lonely").toString();

    GrammarVizAnomaly.writeSideFiles(prefix, ts, new int[ts.length], intervals);

    List<String> lines = Files.readAllLines(Path.of(prefix + "_distances.txt"),
        StandardCharsets.UTF_8);
    assertEquals(ts.length, lines.size());
    for (int i = 0; i < ts.length; i++) {
      assertEquals(i + ",0.0,0.0", lines.get(i));
    }
  }

  /**
   * [40, 50) and [40, 45) both have an exact copy (distance 0): the first in the list is
   * written. The coverage file is the array, one count per line.
   */
  @Test
  public void aTieKeepsTheFirstIntervalAndCoverageIsWrittenAsGiven() throws Exception {
    double[] ts = new double[60];
    for (int i = 0; i < ts.length; i++) {
      ts[i] = (i % 10) + (i >= 10 && i < 20 ? 5.0 : 0.0);
    }
    List<RuleInterval> intervals = new ArrayList<RuleInterval>();
    intervals.add(new RuleInterval(1, 40, 50, 1));
    intervals.add(new RuleInterval(2, 40, 45, 1));
    int[] coverage = new int[ts.length];
    for (int i = 0; i < coverage.length; i++) {
      coverage[i] = i % 3;
    }
    String prefix = tmp.getRoot().toPath().resolve("tie").toString();

    GrammarVizAnomaly.writeSideFiles(prefix, ts, coverage, intervals);

    List<String> lines = Files.readAllLines(Path.of(prefix + "_distances.txt"),
        StandardCharsets.UTF_8);
    assertEquals("40,0.0,10.0", lines.get(40));
    List<String> cov = Files.readAllLines(Path.of(prefix + "_coverage.txt"),
        StandardCharsets.UTF_8);
    assertEquals(ts.length, cov.size());
    for (int i = 0; i < cov.size(); i++) {
      assertEquals(String.valueOf(i % 3), cov.get(i));
    }
  }
}
