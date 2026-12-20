package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * GV2-P1-10: RRA's output, pinned exactly. The README's RRA example and an RRAPRUNED run go
 * through the CLI, whose shuffle is seeded (GV2-P1-12), so the distance-call counts are pinned
 * too. RePair w100 p4 a4 NONE has two discords with bit-equal distances (160 and 1781), so it
 * pins the tie rule: the first in the visit order wins. A change that moves these values
 * on purpose, such as a jmotif-sax or jmotif-gi pin bump, updates them and says why in the
 * CHANGELOG.
 */
public class TestRRAGolden {

  private static final String ECG = "src/resources/test-data/ecg0606_1.csv";

  /** The README example: -alg RRA -w 100 -p 5 -a 5 --strategy NONE, Sequitur, 5 discords. */
  private static final List<String> README = Arrays.asList(
      "discord #0 \"pos,calls,len,rule 430 14944 101 68\", at 430 distance to closest neighbor:"
          + " 0.06262134977715346",
      "discord #1 \"pos,calls,len,rule 316 10108 101 54\", at 316 distance to closest neighbor:"
          + " 0.03448338808656916",
      "discord #2 \"pos,calls,len,rule 24 11800 101 5\", at 24 distance to closest neighbor:"
          + " 0.03219813103166307",
      "discord #3 \"pos,calls,len,rule 2082 18503 101 144\", at 2082 distance to closest neighbor:"
          + " 0.030021038948174848",
      "discord #4 \"pos,calls,len,rule 1498 23040 101 184\", at 1498 distance to closest neighbor:"
          + " 0.021162714061274852");

  /** RRAPRUNED with the README's parameters, Sequitur, 5 discords. */
  private static final List<String> PRUNED = Arrays.asList(
      "discord #0 \"pos,calls,len,rule 441 530 101 229\", at 441 distance to closest neighbor:"
          + " 0.03359643561206825",
      "discord #1 \"pos,calls,len,rule 293 482 101 48\", at 293 distance to closest neighbor:"
          + " 0.02543227732761008",
      "discord #2 \"pos,calls,len,rule 2049 598 101 229\", at 2049 distance to closest neighbor:"
          + " 0.017677187276701534",
      "discord #3 \"pos,calls,len,rule 2192 694 101 229\", at 2192 distance to closest neighbor:"
          + " 0.014292334249311936",
      "discord #4 \"pos,calls,len,rule 1167 657 101 229\", at 1167 distance to closest neighbor:"
          + " 0.013225347270312436");

  @Test(timeout = 120000)
  public void theReadmeExample() throws Exception {
    assertEquals(README, cli("RRA", "NONE"));
  }

  @Test(timeout = 120000)
  public void rraPrunedWithTheReadmeParameters() throws Exception {
    assertEquals(PRUNED, cli("RRAPRUNED", "NONE"));
  }

  /*
   * Sequitur w100 p5 a5 EXACT on ecg0606 leaves two uncovered gaps, [0, 18) and [2290, 2299),
   * both at a series end and shorter than the window. Before they were dropped, [2290, 2299)
   * was the top discord of RRA (0.3233294843558684) and of RRAPRUNED (0.423382339722481), and
   * [0, 18) the second.
   */
  @Test(timeout = 120000)
  public void cliRraExactTopDiscordIs362NotAnEndGap() throws Exception {
    List<String> lines = cli("RRA", "EXACT", "-g", "SEQUITUR", "-n", "3");
    assertEquals(lines.toString(), 3, lines.size());
    assertTrue(lines.get(0),
        lines.get(0).endsWith(", at 362 distance to closest neighbor: 0.056949360054474735"));
  }

  @Test(timeout = 120000)
  public void cliRraPrunedExactTopDiscordIs285NotAnEndGap() throws Exception {
    List<String> lines = cli("RRAPRUNED", "EXACT", "-g", "SEQUITUR", "-n", "3");
    assertEquals(lines.toString(), 3, lines.size());
    assertTrue(lines.get(0),
        lines.get(0).endsWith(", at 285 distance to closest neighbor: 0.034852583775615883"));
  }

  @Test(timeout = 120000)
  public void cliRraExactLogsThatNoUncoveredGapIsLongEnough() throws Exception {
    assertLogsNoGapLongEnough(cliStdout("RRA", "EXACT", "-g", "SEQUITUR", "-n", "3"));
  }

  @Test(timeout = 120000)
  public void cliRraPrunedExactLogsThatNoUncoveredGapIsLongEnough() throws Exception {
    assertLogsNoGapLongEnough(cliStdout("RRAPRUNED", "EXACT", "-g", "SEQUITUR", "-n", "3"));
  }

  private static void assertLogsNoGapLongEnough(List<String> stdout) {
    for (String line : stdout) {
      if (line.endsWith("no uncovered gap is long enough to be an RRA candidate ...")) {
        return;
      }
    }
    fail(String.join("\n", stdout));
  }

  @Test
  public void sequiturExactOnEcg0606TopThreeAreRuleIntervals() throws Exception {
    double[] series = RRATestSupport.loadSeries(ECG, 0);
    DiscordRecords d = RRATestSupport.runRRA(series, RRATestSupport.inferGrammar(
        GIAlgorithm.SEQUITUR, series, 100, 5, 5, NumerosityReductionStrategy.EXACT, 0.01), 100,
        5, 3, 0.01);
    // position, length, rule, distance
    assertDiscords(d, new Object[][] { { 362, 119, 26, 0.056949360054474735 },
        { 1442, 101, 76, 0.030514050405022156 }, { 28, 101, 56, 0.027542985485206516 } });
  }

  /** The discord lines of GrammarVizAnomaly -alg ALG -w 100 -p 5 -a 5 --strategy NR, then EXTRA. */
  private static List<String> cli(String algorithm, String strategy, String... extra)
      throws Exception {
    List<String> got = new ArrayList<>();
    for (String line : cliStdout(algorithm, strategy, extra)) {
      if (line.startsWith("discord #")) {
        // the rest of the line holds the elapsed time
        got.add(line.substring(0, line.indexOf(", info string")));
      }
    }
    return got;
  }

  /**
   * Every stdout line of the run {@link #cli} describes. The log is among them because the test
   * class path has no Logback configuration, and Logback's default, like the fat jar's
   * {@code logback.xml}, writes INFO to stdout.
   */
  private static List<String> cliStdout(String algorithm, String strategy, String... extra)
      throws Exception {
    String java = System.getProperty("java.home") + File.separator + "bin" + File.separator
        + "java";
    List<String> cmd = new ArrayList<>(Arrays.asList(java, "-cp",
        System.getProperty("java.class.path"), GrammarVizAnomaly.class.getName(), "-alg",
        algorithm, "-i", ECG, "-w", "100", "-p", "5", "-a", "5", "--strategy", strategy));
    cmd.addAll(Arrays.asList(extra));
    File out = File.createTempFile("rra-golden", ".out");
    try {
      ProcessBuilder pb = new ProcessBuilder(cmd).redirectOutput(out)
          .redirectError(ProcessBuilder.Redirect.DISCARD);
      Process p = pb.start();
      boolean exited;
      try {
        exited = p.waitFor(60, TimeUnit.SECONDS);
      }
      catch (InterruptedException e) {
        // the test's own timeout interrupts the wait: kill the child here too (GVD2-1)
        p.destroyForcibly();
        throw e;
      }
      if (!exited) {
        // kill the child, which would otherwise outlive the test and the build
        p.destroyForcibly().waitFor();
        throw new AssertionError("GrammarVizAnomaly did not exit within 60 s");
      }
      assertEquals(0, p.exitValue());
      return Files.readAllLines(out.toPath(), StandardCharsets.UTF_8);
    }
    finally {
      Files.deleteIfExists(out.toPath());
    }
  }

  @Test
  public void repairWithTiesOnEcg0606() throws Exception {
    // position, length, rule, distance. jmotif-gi 2.2.0: all ten rows equal saxpy 2.2.0's
    // find_discords_rra(w 100, p 4, a 4, "none", 10 discords) bit for bit. Under jmotif-gi 2.1.1
    // 160 and 1781 tied at 0.020519238599730056 (rule 167); 2.2.0's RePair has no such tie here,
    // so this run no longer pins the tie rule.
    assertDiscords(repair(NumerosityReductionStrategy.NONE), new Object[][] {
        { 431, 101, 96, 0.052737154374302236 }, { 318, 101, 31, 0.03580604109500246 },
        { 18, 101, 21, 0.025530495786629904 }, { 1197, 101, 9, 0.023365582097876616 },
        { 2094, 114, 194, 0.02040900565306717 }, { 905, 103, 57, 0.017619618033361897 },
        { 1052, 101, 31, 0.016745973956589617 }, { 617, 101, 22, 0.015828644634250093 },
        { 1937, 101, 22, 0.015643171287851594 }, { 1331, 101, 30, 0.015220857889727827 } });
  }

  /** RePair w100 p4 a4 on ecg0606, 10 discords. */
  private static DiscordRecords repair(NumerosityReductionStrategy nr) throws Exception {
    double[] series = RRATestSupport.loadSeries(ECG, 0);
    return RRATestSupport.runRRA(series,
        RRATestSupport.inferGrammar(GIAlgorithm.REPAIR, series, 100, 4, 4, nr, 0.01), 100, 4, 10,
        0.01);
  }

  @Test
  public void repairOnEcg0606() throws Exception {
    DiscordRecords d = repair(NumerosityReductionStrategy.EXACT);
    // position, length, rule, distance
    Object[][] expected = { { 383, 111, 11, 0.09143446232181333 },
        { 670, 114, 55, 0.055227834266570415 }, { 26, 102, 35, 0.027014690173843815 },
        { 1635, 102, 23, 0.022499398386851617 }, { 2192, 107, 3, 0.021601499020180593 },
        { 160, 113, 26, 0.020519238599730056 }, { 1940, 110, 27, 0.01967505021058352 },
        { 1045, 106, 20, 0.019352744812591815 }, { 2082, 111, 27, 0.018577118725848694 },
        { 1190, 105, 50, 0.017368418031178404 } };
    assertDiscords(d, expected);
  }

  /**
   * Ruling 86: RePair w60 p4 a4 EXACT on stdb_308_0, 10 discords; flat spans compare as zeros.
   * Under jmotif-gi 2.1.1 the top discord was 421 and all ten rows matched saxpy's on the same
   * intervals. jmotif-gi 2.2.0 (GI-2) ends an EXACT occurrence after every window its words stand
   * for; saxpy 2.2.0 still ends it after the first window of its last word. The 983 intervals
   * have the same starts and rules, 720 end 1 to 17 points later (627 by 1 to 5, 93 by 6 to 17),
   * and the top discord is 2753;
   * saxpy 2.2.0 reports 421 first (0.1359743676666654). The one uncovered gap, [0, 7), is shorter
   * than the window and no longer a candidate; it was not among the ten discords before, so the
   * rows did not change.
   */
  @Test(timeout = 120000)
  public void repairOnStdb308() throws Exception {
    double[] series = RRATestSupport.loadSeries("data/stdb_308_0.txt", 0);
    DiscordRecords d = RRATestSupport.runRRA(series, RRATestSupport.inferGrammar(
        GIAlgorithm.REPAIR, series, 60, 4, 4, NumerosityReductionStrategy.EXACT, 0.01), 60, 4, 10,
        0.01);
    // position, length, rule, distance
    Object[][] expected = { { 2753, 66, 49, 0.1348347577742852 },
        { 418, 62, 39, 0.13358983071130556 }, { 819, 61, 139, 0.13334307388578012 },
        { 75, 75, 118, 0.13221976659509133 }, { 1300, 62, 18, 0.13114949789169528 },
        { 5171, 77, 4, 0.1308442432783334 }, { 503, 64, 4, 0.1306928668968389 },
        { 4358, 62, 22, 0.12997746146359632 }, { 4802, 62, 1, 0.12852059985690034 },
        { 1979, 72, 165, 0.1273171056361754 } };
    assertDiscords(d, expected);
  }

  private static void assertDiscords(DiscordRecords d, Object[][] expected) {
    assertEquals(d.toString(), expected.length, d.getSize());
    for (int i = 0; i < expected.length; i++) {
      DiscordRecord r = d.get(i);
      String at = "discord #" + i + ": " + r;
      assertEquals(at, expected[i][0], r.getPosition());
      assertEquals(at, expected[i][1], r.getLength());
      assertEquals(at, expected[i][2], r.getRuleId());
      assertEquals(at, (double) expected[i][3], r.getNNDistance(), 0.0);
    }
  }
}
