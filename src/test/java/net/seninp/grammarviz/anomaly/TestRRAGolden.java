package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;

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
      "discord #0 \"pos,calls,len,rule 430 14310 101 68\", at 430 distance to closest neighbor:"
          + " 0.06262134977715346",
      "discord #1 \"pos,calls,len,rule 316 11074 101 54\", at 316 distance to closest neighbor:"
          + " 0.03448338808656916",
      "discord #2 \"pos,calls,len,rule 24 12552 101 5\", at 24 distance to closest neighbor:"
          + " 0.03219813103166307",
      "discord #3 \"pos,calls,len,rule 2082 17998 101 144\", at 2082 distance to closest neighbor:"
          + " 0.030021038948174848",
      "discord #4 \"pos,calls,len,rule 1498 24041 101 184\", at 1498 distance to closest neighbor:"
          + " 0.021162714061274852");

  /** RRAPRUNED with the README's parameters, Sequitur, 5 discords. */
  private static final List<String> PRUNED = Arrays.asList(
      "discord #0 \"pos,calls,len,rule 0 173 105 255\", at 0 distance to closest neighbor:"
          + " 0.04544246531753233",
      "discord #1 \"pos,calls,len,rule 379 464 102 63\", at 379 distance to closest neighbor:"
          + " 0.040467202902236696",
      "discord #2 \"pos,calls,len,rule 2049 505 101 229\", at 2049 distance to closest neighbor:"
          + " 0.017677187276701534",
      "discord #3 \"pos,calls,len,rule 1167 373 101 229\", at 1167 distance to closest neighbor:"
          + " 0.013225347270312436",
      "discord #4 \"pos,calls,len,rule 2192 332 101 229\", at 2192 distance to closest neighbor:"
          + " 0.012148379933732547");

  @Test(timeout = 120000)
  public void theReadmeExample() throws Exception {
    assertEquals(README, cli("RRA"));
  }

  @Test(timeout = 120000)
  public void rraPrunedWithTheReadmeParameters() throws Exception {
    assertEquals(PRUNED, cli("RRAPRUNED"));
  }

  /** The discord lines of GrammarVizAnomaly -alg ALG -w 100 -p 5 -a 5 --strategy NONE. */
  private static List<String> cli(String algorithm) throws Exception {
    String java = System.getProperty("java.home") + File.separator + "bin" + File.separator
        + "java";
    List<String> cmd = Arrays.asList(java, "-cp", System.getProperty("java.class.path"),
        GrammarVizAnomaly.class.getName(), "-alg", algorithm, "-i", ECG, "-w", "100", "-p", "5",
        "-a", "5", "--strategy", "NONE");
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
      List<String> got = new ArrayList<>();
      for (String line : Files.readAllLines(out.toPath(), StandardCharsets.UTF_8)) {
        if (line.startsWith("discord #")) {
          // the rest of the line holds the elapsed time
          got.add(line.substring(0, line.indexOf(", info string")));
        }
      }
      return got;
    }
    finally {
      Files.deleteIfExists(out.toPath());
    }
  }

  @Test
  public void repairWithTiesOnEcg0606() throws Exception {
    // position, length, rule, distance; #4 and #5 tie
    assertDiscords(repair(NumerosityReductionStrategy.NONE), new Object[][] {
        { 431, 101, 103, 0.052737154374302236 }, { 318, 101, 31, 0.03580604109500246 },
        { 18, 101, 21, 0.025530495786629904 }, { 1197, 101, 9, 0.023365582097876616 },
        { 160, 113, 167, 0.020519238599730056 }, { 1781, 113, 167, 0.020519238599730056 },
        { 2077, 101, 22, 0.018310242917070247 }, { 905, 103, 59, 0.017619618033361897 },
        { 1052, 101, 31, 0.016745973956589617 }, { 617, 101, 22, 0.015828644634250093 } });
  }

  /** RePair w100 p4 a4 on ecg0606, 10 discords. */
  private static DiscordRecords repair(NumerosityReductionStrategy nr) throws Exception {
    double[] series = RRATestSupport.loadSeries(ECG, 0);
    return RRATestSupport.runRRA(series,
        RRATestSupport.inferGrammar(GIAlgorithm.REPAIR, series, 100, 4, 4, nr, 0.01), 4, 10,
        0.01);
  }

  @Test
  public void repairOnEcg0606() throws Exception {
    DiscordRecords d = repair(NumerosityReductionStrategy.EXACT);
    // position, length, rule, distance
    Object[][] expected = { { 381, 113, 59, 0.09290473408690869 },
        { 656, 103, 3, 0.040323237239782844 }, { 14, 104, 63, 0.03568341568598034 },
        { 2190, 108, 57, 0.03541224557254605 }, { 1207, 116, 4, 0.03304647451462705 },
        { 1758, 133, 47, 0.03081117477463239 }, { 2047, 124, 46, 0.01957465664735825 },
        { 1922, 113, 42, 0.01957408472806408 }, { 1040, 101, 63, 0.017434938249122737 },
        { 137, 118, 23, 0.014455028983064387 } };
    assertDiscords(d, expected);
  }

  /**
   * Ruling 86: RePair w60 p4 a4 EXACT on stdb_308_0, 10 discords. A flat span compares as zeros,
   * so the top discord is 421, as in saxpy master on the same intervals; all ten rows match
   * saxpy's bit for bit. Compared raw, the gap [0,7) was 421's nearest neighbour and 3613 led.
   */
  @Test(timeout = 120000)
  public void repairOnStdb308MatchesSaxpy() throws Exception {
    double[] series = RRATestSupport.loadSeries("data/stdb_308_0.txt", 0);
    DiscordRecords d = RRATestSupport.runRRA(series, RRATestSupport.inferGrammar(
        GIAlgorithm.REPAIR, series, 60, 4, 4, NumerosityReductionStrategy.EXACT, 0.01), 4, 10,
        0.01);
    // position, length, rule, distance
    Object[][] expected = { { 421, 61, 45, 0.1359743676666654 },
        { 3613, 63, 53, 0.13539318015067647 }, { 4774, 62, 113, 0.1326584460963433 },
        { 4349, 62, 20, 0.1324030789015764 }, { 4847, 63, 155, 0.13167102963103128 },
        { 846, 61, 8, 0.13163883029641757 }, { 1300, 61, 20, 0.13160616252385546 },
        { 512, 61, 36, 0.13079944448642902 }, { 75, 74, 166, 0.13074718518417158 },
        { 2745, 61, 26, 0.1306823609366043 } };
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
