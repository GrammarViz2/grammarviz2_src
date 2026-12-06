package net.seninp.grammarviz.view;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.rulepruner.ReductionSorter;
import net.seninp.gi.rulepruner.RulePruner;
import net.seninp.gi.rulepruner.SampledPoint;
import net.seninp.grammarviz.GrammarSizeSorter;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

public class GrammarvizParamsSampler implements Callable<String> {

  private final GrammarvizChartPanel parent;

  private final GrammarvizChartPanel.GuessSamplingContext context;

  private final long sessionId;

  // static block - we instantiate the logger
  //
  private static final Logger LOGGER = LoggerFactory.getLogger(GrammarvizParamsSampler.class);

  public GrammarvizParamsSampler(GrammarvizChartPanel parent,
      GrammarvizChartPanel.GuessSamplingContext context, long sessionId) {
    this.parent = parent;
    this.context = context;
    this.sessionId = sessionId;
  }

  /** Receives grid progress from the sampling loop (called on the sampler thread). */
  @FunctionalInterface
  interface ProgressListener {
    void onProgress(int done, int total);
  }

  public void cancel() {
    // selection cancel is handled by the chart panel; sampling stop uses cancelActiveSampling()
  }

  @Override
  public String call() throws Exception {

    ArrayList<SampledPoint> res = new ArrayList<SampledPoint>();

    this.parent.dispatchGuessEvent(GrammarvizChartPanel.SELECTION_FINISHED, sessionId);

    RulePruner rp = new RulePruner(context.tsSlice);
    int[] boundaries = context.boundaries;

    //
    //
    LOGGER.info("starting sampling loop on interval [" + context.samplingStart + ", "
        + context.samplingEnd + "] of length "
        + Integer.valueOf(context.samplingEnd - context.samplingStart));
    LOGGER
        .info("window range: " + boundaries[0] + " - " + boundaries[1] + ", step " + boundaries[2]);
    LOGGER.info("PAA range: " + boundaries[3] + " - " + boundaries[4] + ", step " + boundaries[5]);
    LOGGER.info(
        "Alphabet range: " + boundaries[6] + " - " + boundaries[7] + ", step " + boundaries[8]);
    //
    //

    int winLimit = Math.min(context.samplingEnd - context.samplingStart, boundaries[1]);
    final int total = countGridPoints(boundaries, winLimit);
    this.parent.reportSamplingProgress(sessionId, 0, total);

    // run the grid; success XOR failure always fires an event so the UI never hangs
    //
    try {
      sampleGrid(rp, boundaries, winLimit, context.giAlgorithm, context.nrStrategy,
          context.normalizationThreshold, res,
          (done, all) -> this.parent.reportSamplingProgress(sessionId, done, all));
      return finishSampling(res, false);
    }
    catch (InterruptedException e) {
      LOGGER.info("sampler interrupted -- selecting best of " + res.size() + " sampled points");
      return finishSampling(res, true);
    }
    catch (Exception e) {
      LOGGER.error("sampler failed", e);
      this.parent.dispatchGuessEvent(GrammarvizChartPanel.SAMPLING_FAILED, sessionId);
      return "";
    }
  }

  /**
   * Pure (Swing-free, testable) grid scan: samples every valid (window, PAA, alphabet) triple
   * over the inclusive ranges in {@code boundaries}, appending each successful
   * {@link SampledPoint} to {@code res}. A single point that fails to sample (e.g. an
   * out-of-range alphabet throws) is logged and skipped so it does not abort the whole grid;
   * a user interrupt aborts the scan via {@link InterruptedException}.
   *
   * @param rp the rule pruner bound to the (sub)series.
   * @param boundaries the 9-element grid: window {min,max,step}, PAA {min,max,step},
   *        alphabet {min,max,step}.
   * @param winLimit the effective window upper bound (min of the series length and the window
   *        max), so the window never exceeds the data.
   * @param giAlgorithm the grammar-induction algorithm to score with.
   * @param nrStrategy the numerosity-reduction strategy.
   * @param normThreshold the normalization threshold.
   * @param res the (typically empty) list the sampled points are appended to.
   * @throws InterruptedException if the current thread is interrupted during the scan.
   */
  static void sampleGrid(RulePruner rp, int[] boundaries, int winLimit, GIAlgorithm giAlgorithm,
      NumerosityReductionStrategy nrStrategy, double normThreshold, ArrayList<SampledPoint> res)
      throws InterruptedException {
    sampleGrid(rp, boundaries, winLimit, giAlgorithm, nrStrategy, normThreshold, res, null);
  }

  /**
   * Same as {@link #sampleGrid(RulePruner, int[], int, GIAlgorithm, NumerosityReductionStrategy,
   * double, ArrayList)}, reporting progress after every grid point (sampled or skipped).
   *
   * @param progress receives {@code (done, total)} after each point; may be {@code null}.
   */
  static void sampleGrid(RulePruner rp, int[] boundaries, int winLimit, GIAlgorithm giAlgorithm,
      NumerosityReductionStrategy nrStrategy, double normThreshold, ArrayList<SampledPoint> res,
      ProgressListener progress) throws InterruptedException {

    final int total = (null == progress) ? 0 : countGridPoints(boundaries, winLimit);
    int done = 0;

    // inclusive MAX bounds (<=) so the user's typed MAX is actually evaluated. The counters are
    // long: the fields accept values up to Integer.MAX_VALUE, and an int counter wraps round
    // past it and never ends. A PAA above the window is not a grid point, so the PAA loop stops
    // at the window.
    for (long w = boundaries[0]; w <= winLimit; w += boundaries[2]) {
      int windowSize = (int) w;

      long paaMax = Math.min(boundaries[4], windowSize);
      for (long paa = boundaries[3]; paa <= paaMax; paa += boundaries[5]) {
        int paaSize = (int) paa;

        for (long a = boundaries[6]; a <= boundaries[7]; a += boundaries[8]) {
          int alphabetSize = (int) a;

          if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("sampler interrupted by the user");
          }

          SampledPoint p = null;
          try {
            p = rp.sample(windowSize, paaSize, alphabetSize, giAlgorithm, nrStrategy,
                normThreshold);
          }
          catch (InterruptedException e) {
            throw e;
          }
          catch (Exception e) {
            // one bad parameter point (e.g. an out-of-range alphabet) must not abort the
            // whole grid -- skip it and keep sampling the rest
            LOGGER.warn("skipping point [w=" + windowSize + ", p=" + paaSize + ", a=" + alphabetSize
                + "]: " + e.getMessage());
            p = null;
          }

          if (null != p) {
            res.add(p);
          }
          done++;
          if (null != progress) {
            progress.onProgress(done, total);
          }
        }
      }
    }
  }

  /**
   * Counts the (window, PAA, alphabet) triples {@link #sampleGrid} visits: the same inclusive
   * bounds and PAA&gt;window skip, so progress reaches exactly 100%. The PAA and alphabet counts
   * are computed, not looped over, so a bound near Integer.MAX_VALUE costs nothing.
   *
   * @param boundaries the 9-element grid (see {@link #sampleGrid}).
   * @param winLimit the effective window upper bound.
   * @return the number of grid points, capped at Integer.MAX_VALUE.
   */
  static int countGridPoints(int[] boundaries, int winLimit) {
    long alphabets = valuesInRange(boundaries[6], boundaries[7], boundaries[8]);
    long count = 0;
    for (long w = boundaries[0]; w <= winLimit; w += boundaries[2]) {
      count += alphabets * valuesInRange(boundaries[3], Math.min(boundaries[4], w), boundaries[5]);
    }
    return (int) Math.min(count, Integer.MAX_VALUE);
  }

  /**
   * Counts min, min + step, ... up to max inclusive.
   *
   * @param min the first value.
   * @param max the inclusive upper bound.
   * @param step the step, greater than 0.
   * @return the number of values, 0 if max &lt; min.
   */
  private static long valuesInRange(long min, long max, long step) {
    return (max < min) ? 0 : (max - min) / step + 1;
  }

  /**
   * Picks the best sampled point on the worker thread and posts the result to the EDT.
   *
   * @param res the sampled points (may be empty).
   * @param interrupted whether the run was interrupted (user pressed Stop).
   * @return the chosen "window paa alphabet" string, or "" if none.
   */
  private String finishSampling(ArrayList<SampledPoint> res, boolean interrupted) {

    SampledPoint best = selectBest(res, context.minimalCoverThreshold);

    if (null == best) {
      LOGGER.warn("sampler produced no valid points for the selected interval and ranges");
      this.parent.dispatchGuessEvent(GrammarvizChartPanel.SAMPLING_FAILED, sessionId);
      return "";
    }

    LOGGER.info((interrupted ? "interrupted; " : "") + "best parameters are " + best.toString());

    this.parent.applySamplingResult(sessionId, best, interrupted);

    return best.getWindow() + " " + best.getPAA() + " " + best.getAlphabet();
  }

  /**
   * Pure (Swing-free, testable) core of the selection: among points whose pruned grammar
   * covers at least {@code minCover}, returns the one with the smallest reduction (surviving-
   * rule fraction), breaking ties by grammar size. Falls back to ranking all points if none
   * meet the threshold.
   *
   * @param res the sampled points (not mutated except for sorting; may be empty).
   * @param minCover the minimal rule-cover threshold.
   * @return the chosen point, or {@code null} if {@code res} is empty.
   */
  static SampledPoint selectBest(ArrayList<SampledPoint> res, double minCover) {

    if (res.isEmpty()) {
      return null;
    }

    ArrayList<SampledPoint> covered = new ArrayList<SampledPoint>();
    for (SampledPoint p : res) {
      if (p.getCoverage() >= minCover) {
        covered.add(p);
      }
    }

    ArrayList<SampledPoint> pool = covered.isEmpty() ? res : covered;
    if (covered.isEmpty()) {
      LOGGER.warn("no parameter set reached cover threshold " + minCover + " over " + res.size()
          + " samples; falling back to best-reduction over all points");
    }

    // primary key: smallest reduction (GUI's existing ranking); secondary: smallest grammar
    // size, to make the choice among reduction-ties deterministic
    pool.sort(new ReductionSorter().thenComparing(new GrammarSizeSorter()));

    return pool.get(0);
  }

}
