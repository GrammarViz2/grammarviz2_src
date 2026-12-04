package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;

/**
 * Pins the uncovered-gap filter on the path the CLI and GUI use,
 * {@link RRAIntervalBuilder#buildFromGrammarRules(GrammarRules, int, int)}: a gap becomes an RRA
 * candidate when it has at least {@code max(2, paaSize)} points. The conformance cases all use
 * PAA 4 with gaps of 16 points or more, so they do not exercise this length.
 */
public class TestRRAGapFilterLength {

  @Test
  public void paa4DropsThreePointGapKeepsFourPointGap() throws Exception {
    // uncovered: [5, 8) has 3 points, [13, 17) has 4
    RRAIntervalBuilder.BuildResult built = build(20, 4, new int[][] { { 0, 5 }, { 8, 13 },
        { 17, 20 } });
    assertGaps(built, new int[][] { { 13, 17 } });
  }

  @Test
  public void paa1KeepsTwoPointGapDropsOnePointGap() throws Exception {
    // uncovered: [3, 4) has 1 point, [6, 8) has 2
    RRAIntervalBuilder.BuildResult built = build(10, 1, new int[][] { { 0, 3 }, { 4, 6 },
        { 8, 10 } });
    assertGaps(built, new int[][] { { 6, 8 } });
  }

  @Test
  public void paa2KeepsTwoPointGapDropsOnePointGap() throws Exception {
    RRAIntervalBuilder.BuildResult built = build(10, 2, new int[][] { { 0, 3 }, { 4, 6 },
        { 8, 10 } });
    assertGaps(built, new int[][] { { 6, 8 } });
  }

  @Test
  public void paa4KeepsFourPointTrailingGap() throws Exception {
    RRAIntervalBuilder.BuildResult built = build(12, 4, new int[][] { { 0, 8 } });
    assertGaps(built, new int[][] { { 8, 12 } });
  }

  @Test
  public void paa4DropsThreePointTrailingGap() throws Exception {
    RRAIntervalBuilder.BuildResult built = build(12, 4, new int[][] { { 0, 9 } });
    assertGaps(built, new int[0][]);
  }

  @Test
  public void paa4KeepsFourPointLeadingGap() throws Exception {
    RRAIntervalBuilder.BuildResult built = build(12, 4, new int[][] { { 4, 12 } });
    assertGaps(built, new int[][] { { 0, 4 } });
  }

  @Test
  public void paa4DropsThreePointLeadingGap() throws Exception {
    RRAIntervalBuilder.BuildResult built = build(12, 4, new int[][] { { 3, 12 } });
    assertGaps(built, new int[0][]);
  }

  /** One rule (R1) whose occurrences are {@code covered}; everything else is uncovered. */
  private static RRAIntervalBuilder.BuildResult build(int seriesLength, int paaSize,
      int[][] covered) throws Exception {
    ArrayList<RuleInterval> occurrences = new ArrayList<RuleInterval>();
    int[] starts = new int[covered.length];
    for (int i = 0; i < covered.length; i++) {
      occurrences.add(new RuleInterval(covered[i][0], covered[i][1]));
      starts[i] = covered[i][0];
    }
    GrammarRuleRecord r1 = new GrammarRuleRecord();
    r1.setRuleNumber(1);
    r1.setRuleIntervals(occurrences);
    r1.setOccurrences(starts);
    GrammarRules rules = new GrammarRules();
    rules.addRule(r1);
    return RRAIntervalBuilder.buildFromGrammarRules(rules, seriesLength, paaSize);
  }

  /** The kept gaps, in order, and the candidate list holds them after the rule occurrences. */
  private static void assertGaps(RRAIntervalBuilder.BuildResult built, int[][] expected) {
    List<RuleInterval> zeros = built.getZeroIntervals();
    assertEquals("kept gaps " + zeros, expected.length, zeros.size());
    for (int i = 0; i < expected.length; i++) {
      assertTrue("gap id must be negative: " + zeros.get(i), zeros.get(i).getId() < 0);
      assertEquals("gap start " + zeros.get(i), expected[i][0], zeros.get(i).getStart());
      assertEquals("gap end " + zeros.get(i), expected[i][1], zeros.get(i).getEnd());
    }
    ArrayList<RuleInterval> intervals = built.getIntervals();
    List<RuleInterval> tail = intervals.subList(intervals.size() - zeros.size(), intervals.size());
    assertEquals(zeros, tail);
  }
}
