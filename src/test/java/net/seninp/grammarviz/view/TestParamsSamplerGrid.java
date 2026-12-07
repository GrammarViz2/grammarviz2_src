package net.seninp.grammarviz.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.BeforeClass;
import org.junit.Test;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.rulepruner.RulePruner;
import net.seninp.gi.rulepruner.SampledPoint;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.TSProcessor;

/**
 * Tests for the pure grid-scan core of the parameter selector
 * ({@link GrammarvizParamsSampler#sampleGrid}). This is the loop that was previously buried in
 * the Swing-coupled {@code call()}; extracting it lets us regression-lock the inclusive-bounds,
 * PAA&gt;window skip, empty-grid, and bad-point-skip behavior introduced in 3.0.0.
 */
public class TestParamsSamplerGrid {

  private static final String TEST_DATA_FNAME = "src/resources/test-data/ecg0606_1.csv";
  private static double[] ts;

  @BeforeClass
  public static void load() throws Exception {
    ts = TSProcessor.readFileColumn(TEST_DATA_FNAME, 0, 0);
  }

  private static ArrayList<SampledPoint> run(int[] boundaries, int winLimit) throws Exception {
    ArrayList<SampledPoint> res = new ArrayList<SampledPoint>();
    GrammarvizParamsSampler.sampleGrid(new RulePruner(ts), boundaries, winLimit,
        GIAlgorithm.SEQUITUR, NumerosityReductionStrategy.EXACT, 0.01, res);
    return res;
  }

  @Test
  public void inclusiveMaxBoundIsSampled() throws Exception {
    // a single-point grid: window=100..100, paa=5..5, alphabet=4..4 -- must produce exactly
    // one point (the typed MAX is evaluated thanks to the <= bounds fix)
    int[] boundaries = new int[] { 100, 100, 10, 5, 5, 1, 4, 4, 1 };
    ArrayList<SampledPoint> res = run(boundaries, 100);
    assertEquals(1, res.size());
    assertEquals(100, res.get(0).getWindow());
    assertEquals(5, res.get(0).getPAA());
    assertEquals(4, res.get(0).getAlphabet());
  }

  @Test
  public void multiStepGridVisitsEveryInclusiveCombination() throws Exception {
    // window {100,120 step 20} = {100,120} (2), paa {4,5 step 1} = {4,5} (2),
    // alphabet {3,4 step 1} = {3,4} (2) -> 2*2*2 = 8 points (all paa <= window)
    int[] boundaries = new int[] { 100, 120, 20, 4, 5, 1, 3, 4, 1 };
    ArrayList<SampledPoint> res = run(boundaries, 120);
    assertEquals(8, res.size());
  }

  @Test
  public void paaGreaterThanWindowIsSkipped() throws Exception {
    // window fixed at 6, paa ranges 4..8: paa in {7,8} exceed the window and must be skipped,
    // leaving paa in {4,5,6} -> 3 points
    int[] boundaries = new int[] { 6, 6, 1, 4, 8, 1, 3, 3, 1 };
    ArrayList<SampledPoint> res = run(boundaries, 6);
    assertEquals(3, res.size());
    for (SampledPoint p : res) {
      assertTrue("paa must not exceed window", p.getPAA() <= p.getWindow());
    }
  }

  @Test
  public void degenerateRangeYieldsEmptyList() throws Exception {
    // winLimit below the window min -> outer loop never runs -> empty (feeds the SAMPLING_FAILED guard)
    int[] boundaries = new int[] { 50, 200, 10, 4, 5, 1, 3, 4, 1 };
    ArrayList<SampledPoint> res = run(boundaries, 10);
    assertTrue("degenerate range must produce no points", res.isEmpty());
  }

  @Test
  public void badAlphabetPointIsSkippedNotFatal() throws Exception {
    // alphabet 4..25: NormalAlphabet supports only [2,20], so 21..25 throw inside sample();
    // they must be skipped (logged) rather than aborting the scan -- valid points still land
    int[] boundaries = new int[] { 100, 100, 10, 5, 5, 1, 4, 25, 1 };
    ArrayList<SampledPoint> res = run(boundaries, 100);
    assertFalse("valid alphabet points should still be sampled", res.isEmpty());
    for (SampledPoint p : res) {
      assertTrue("only in-range alphabets survive", p.getAlphabet() >= 2 && p.getAlphabet() <= 20);
    }
  }

  @Test
  public void progressCountsEveryGridPointIncludingSkipped() throws Exception {
    // window {6}, paa 4..8 (7,8 > window are not grid points), alphabet 19..22 (21,22 throw
    // and are skipped): 3 paa x 4 alphabets = 12 points; progress must report 1..12 of 12
    int[] boundaries = new int[] { 6, 6, 1, 4, 8, 1, 19, 22, 1 };
    assertEquals(12, GrammarvizParamsSampler.countGridPoints(boundaries, 6));
    final ArrayList<int[]> calls = new ArrayList<int[]>();
    ArrayList<SampledPoint> res = new ArrayList<SampledPoint>();
    GrammarvizParamsSampler.sampleGrid(new RulePruner(ts), boundaries, 6, GIAlgorithm.SEQUITUR,
        NumerosityReductionStrategy.EXACT, 0.01, res, (done, total) -> calls.add(new int[] { done, total }));
    assertEquals(12, calls.size());
    for (int k = 0; k < calls.size(); k++) {
      assertEquals(k + 1, calls.get(k)[0]);
      assertEquals(12, calls.get(k)[1]);
    }
    assertEquals(6, res.size());
  }

  @Test
  public void aRangeWhoseMinEqualsItsMaxCountsOneValue() throws Exception {
    // V11: window 30..30 and alphabet 4..4 are one value each, PAA 2, 5, ..., 29 is ten;
    // valuesInRange's "max < min" written as "max <= min" counted 0 points and a total of 0
    int[] boundaries = new int[] { 30, 30, 1, 2, 40, 3, 4, 4, 1 };
    assertEquals(10, GrammarvizParamsSampler.countGridPoints(boundaries, 30));
    final ArrayList<int[]> calls = new ArrayList<int[]>();
    ArrayList<SampledPoint> res = new ArrayList<SampledPoint>();
    GrammarvizParamsSampler.sampleGrid(new RulePruner(ts), boundaries, 30, GIAlgorithm.SEQUITUR,
        NumerosityReductionStrategy.EXACT, 0.01, res,
        (done, total) -> calls.add(new int[] { done, total }));
    assertEquals(10, calls.size());
    assertEquals(10, calls.get(9)[0]);
    assertEquals(10, calls.get(9)[1]);
  }

  /**
   * Runs {@code task} on a daemon thread and returns its result, or fails if it does not finish
   * in 10 s (an int loop counter that wraps round past Integer.MAX_VALUE never finishes).
   */
  private static <T> T within10s(Callable<T> task) throws Exception {
    ExecutorService ex = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "grid-test");
      t.setDaemon(true);
      return t;
    });
    try {
      return ex.submit(task).get(10, TimeUnit.SECONDS);
    }
    catch (TimeoutException e) {
      fail("did not finish in 10 s");
      return null;
    }
    finally {
      ex.shutdownNow();
    }
  }

  @Test
  public void gridCountEndsWhenBoundsAreNearIntMax() throws Exception {
    // GV2-P1-08: the guesser fields accept up to Integer.MAX_VALUE; the int counters wrapped
    // round and the count never returned. PAA values above the window are not grid points:
    // 20 windows 10..200, PAA 2..w (w - 1 values, 2080 in all), 9 alphabets
    assertEquals(Integer.valueOf(18720), within10s(() -> GrammarvizParamsSampler
        .countGridPoints(new int[] { 10, 200, 10, 2, Integer.MAX_VALUE, 1, 2, 10, 1 }, 200)));
    // PAA 2 only (the next one, 1002, exceeds every window): 20 x 9
    assertEquals(Integer.valueOf(180), within10s(() -> GrammarvizParamsSampler
        .countGridPoints(new int[] { 10, 200, 10, 2, 2147483000, 1000, 2, 10, 1 }, 200)));
    // a window step and an alphabet step of Integer.MAX_VALUE: one window, one alphabet
    assertEquals(Integer.valueOf(9), within10s(() -> GrammarvizParamsSampler.countGridPoints(
        new int[] { 10, 200, Integer.MAX_VALUE, 2, 10, 1, 2, 10, Integer.MAX_VALUE }, 200)));
  }

  @Test
  public void gridScanEndsWhenEveryPaaExceedsTheWindow() throws Exception {
    // PAA 50..Integer.MAX_VALUE on a window of 10: no grid point, and the scan must end
    int[] boundaries = new int[] { 10, 10, 1, 50, Integer.MAX_VALUE, 1, 2, 10, 1 };
    assertEquals(Integer.valueOf(0), within10s(() -> run(boundaries, 10).size()));
  }

  @Test
  public void gridScanEndsWithStepsOfIntMax() throws Exception {
    // a window step and an alphabet step of Integer.MAX_VALUE: the one point (10, 2, 4)
    int[] boundaries = new int[] { 10, 200, Integer.MAX_VALUE, 2, 2, 1, 4, 10, Integer.MAX_VALUE };
    assertEquals(Integer.valueOf(1), within10s(() -> run(boundaries, 200).size()));
  }

  @Test
  public void stopEndsTheScanWhenThePaaMaximumIsIntMax() throws Exception {
    // Stop interrupts the sampler thread; the scan must then end with InterruptedException,
    // the grid count it runs first included
    int[] boundaries = new int[] { 10, 200, 10, 2, Integer.MAX_VALUE, 1, 2, 10, 1 };
    String outcome = within10s(() -> {
      Thread.currentThread().interrupt();
      try {
        GrammarvizParamsSampler.sampleGrid(new RulePruner(ts), boundaries, 200,
            GIAlgorithm.SEQUITUR, NumerosityReductionStrategy.EXACT, 0.01,
            new ArrayList<SampledPoint>(), (done, total) -> { });
        return "finished";
      }
      catch (InterruptedException e) {
        return "interrupted";
      }
    });
    assertEquals("interrupted", outcome);
  }

  @Test
  public void gridCountMatchesSampledPointsOnMultiStepGrid() throws Exception {
    int[] boundaries = new int[] { 100, 120, 20, 4, 5, 1, 3, 4, 1 };
    assertEquals(8, GrammarvizParamsSampler.countGridPoints(boundaries, 120));
    assertEquals(0, GrammarvizParamsSampler.countGridPoints(boundaries, 10));
  }
}
