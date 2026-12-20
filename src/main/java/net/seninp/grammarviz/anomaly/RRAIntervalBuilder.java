package net.seninp.grammarviz.anomaly;

import java.util.ArrayList;
import java.util.List;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.GrammarVizAnomaly;

/**
 * Builds the candidate interval list used by RRA from an inferred grammar.
 */
public final class RRAIntervalBuilder {

  private RRAIntervalBuilder() {
    // utility
  }

  /**
   * Intervals plus coverage metadata from a single grammar walk (avoids recomputing coverage).
   */
  public static final class BuildResult {
    private final ArrayList<RuleInterval> intervals;
    private final int[] coverageArray;
    private final List<RuleInterval> zeroIntervals;

    BuildResult(ArrayList<RuleInterval> intervals, int[] coverageArray,
        List<RuleInterval> zeroIntervals) {
      this.intervals = intervals;
      this.coverageArray = coverageArray;
      this.zeroIntervals = zeroIntervals;
    }

    public ArrayList<RuleInterval> getIntervals() {
      return intervals;
    }

    public int[] getCoverageArray() {
      return coverageArray;
    }

    public List<RuleInterval> getZeroIntervals() {
      return zeroIntervals;
    }
  }

  /**
   * Counts how many grammar rule intervals cover each time-series index.
   *
   * @param rules the grammar rules.
   * @param seriesLength length of the original time series.
   * @return per-point coverage counts (used for zero-gap detection and CLI export).
   */
  public static int[] computePointCoverage(GrammarRules rules, int seriesLength) {
    int[] coverageArray = new int[seriesLength];
    for (GrammarRuleRecord rule : rules) {
      if (0 == rule.ruleNumber()) {
        continue;
      }
      for (RuleInterval ri : rule.getRuleIntervals()) {
        for (int j = ri.getStart(); j < ri.getEnd(); j++) {
          coverageArray[j] = coverageArray[j] + 1;
        }
      }
    }
    return coverageArray;
  }

  /**
   * Collects rule intervals (cloned so grammar state is not mutated), computes coverage, and
   * appends the uncovered gaps long enough to be candidates.
   *
   * @param rules the grammar rules.
   * @param seriesLength length of the original time series.
   * @param windowSize SAX sliding window size: a gap that starts at point 0 or reaches the last
   *     point is dropped when shorter than {@code max(2, paaSize, windowSize)}; pass 0 when the
   *     series was discretized by chunking.
   * @param paaSize PAA size: any gap shorter than {@code max(2, paaSize)} is dropped.
   * @return intervals ready for {@link RRAImplementation#series2RRAAnomalies}.
   * @throws CloneNotSupportedException if a rule interval cannot be cloned.
   */
  public static ArrayList<RuleInterval> fromGrammarRules(GrammarRules rules, int seriesLength,
      int windowSize, int paaSize) throws CloneNotSupportedException {
    return buildFromGrammarRules(rules, seriesLength, windowSize, paaSize).getIntervals();
  }

  /**
   * Builds intervals and coverage in one pass.
   *
   * @param rules the grammar rules.
   * @param seriesLength length of the original time series.
   * @param windowSize SAX sliding window size, as in
   *     {@link #fromGrammarRules(GrammarRules, int, int, int)}.
   * @param paaSize PAA size, as in {@link #fromGrammarRules(GrammarRules, int, int, int)}.
   * @return intervals and coverage metadata.
   * @throws CloneNotSupportedException if a rule interval cannot be cloned.
   */
  public static BuildResult buildFromGrammarRules(GrammarRules rules, int seriesLength,
      int windowSize, int paaSize) throws CloneNotSupportedException {
    ArrayList<RuleInterval> intervals = new ArrayList<RuleInterval>(rules.size() * 6);
    int[] coverageArray = computePointCoverage(rules, seriesLength);

    for (GrammarRuleRecord rule : rules) {
      if (0 == rule.ruleNumber()) {
        continue;
      }
      for (RuleInterval ri : rule.getRuleIntervals()) {
        RuleInterval clone = (RuleInterval) ri.clone();
        clone.setCoverage(rule.getRuleIntervals().size());
        clone.setId(rule.ruleNumber());
        intervals.add(clone);
      }
    }

    List<RuleInterval> zeros = GrammarVizAnomaly.filterZeroIntervalsForAnomalySearch(
        GrammarVizAnomaly.getZeroIntervals(coverageArray), seriesLength, windowSize, paaSize);
    intervals.addAll(zeros);
    return new BuildResult(intervals, coverageArray, zeros);
  }
}
