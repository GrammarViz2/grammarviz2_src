package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import org.junit.Test;

/**
 * A smoke test for RRA on a longer series, and a check of the interval builder against the rules.
 */
public class TestRRAMemoryLean {

  @Test
  public void rraCompletesOnMediumSeries() throws Exception {
    double[] series = RRATestSupport.loadSeries("src/resources/test-data/ecg0606_1.csv", 0);
    GrammarRules rules = RRATestSupport.inferGrammar(GIAlgorithm.SEQUITUR, series, 100, 5, 5,
        NumerosityReductionStrategy.EXACT, 0.01);
    RRAIntervalBuilder.BuildResult built = RRAIntervalBuilder.buildFromGrammarRules(rules,
        series.length, 100, 5);

    DiscordRecords discords = RRAImplementation.series2RRAAnomalies(series, 5,
        built.getIntervals(), 0.01);

    assertTrue(discords.getSize() > 0);
    RRATestSupport.assertDiscordsAreValid("memory lean smoke", series, discords);
  }

  @Test
  public void buildResultMatchesTheRules() throws Exception {
    // rule intervals and no gap
    double[] series = RRATestSupport.loadSeries("data/dutch_power_demand.txt", 8000);
    GrammarRules rules = RRATestSupport.inferGrammar(GIAlgorithm.SEQUITUR, series, 750, 6, 3,
        NumerosityReductionStrategy.EXACT, 0.01);
    RRAIntervalBuilder.BuildResult built = checkBuild(series, rules, 750, 6);
    assertTrue(built.getIntervals().size() > built.getZeroIntervals().size());

    // rule intervals and a gap between them, [969, 1002)
    series = RRATestSupport.loadSeries("data/TEK16.txt", 2000);
    rules = RRATestSupport.inferGrammar(GIAlgorithm.SEQUITUR, series, 500, 6, 3,
        NumerosityReductionStrategy.EXACT, 0.01);
    built = checkBuild(series, rules, 500, 6);
    assertEquals(1, built.getZeroIntervals().size());
    assertEquals(969, built.getZeroIntervals().get(0).getStart());
    assertTrue(built.getIntervals().size() > 1);
  }

  /**
   * Builds the intervals and checks them against values built here from the rules: the coverage,
   * the cloned rule intervals with their rule and occurrence count, then the gaps, from the same
   * GrammarVizAnomaly filter the builder calls (tested on its own in TestGetZeroIntervals and
   * TestAnomalyCandidateFilter). The grammar's own intervals must keep their state.
   */
  private static RRAIntervalBuilder.BuildResult checkBuild(double[] series, GrammarRules rules,
      int window, int paa) throws Exception {
    List<String> grammarBefore = describe(rules);
    RRAIntervalBuilder.BuildResult built = RRAIntervalBuilder.buildFromGrammarRules(rules,
        series.length, window, paa);

    int[] expectedCoverage = new int[series.length];
    List<RuleInterval> expectedRuleIntervals = new ArrayList<RuleInterval>();
    for (GrammarRuleRecord rule : rules) {
      if (0 == rule.ruleNumber()) {
        continue;
      }
      for (RuleInterval ri : rule.getRuleIntervals()) {
        for (int j = ri.getStart(); j < ri.getEnd(); j++) {
          expectedCoverage[j]++;
        }
        expectedRuleIntervals.add(new RuleInterval(rule.ruleNumber(), ri.getStart(), ri.getEnd(),
            rule.getRuleIntervals().size()));
      }
    }
    assertArrayEquals(expectedCoverage, built.getCoverageArray());

    List<RuleInterval> expectedZeros = GrammarVizAnomaly.filterZeroIntervalsForAnomalySearch(
        GrammarVizAnomaly.getZeroIntervals(expectedCoverage), series.length, window, paa);
    ArrayList<RuleInterval> intervals = built.getIntervals();
    assertEquals(expectedZeros.size(), built.getZeroIntervals().size());
    assertEquals(expectedRuleIntervals.size() + expectedZeros.size(), intervals.size());
    for (int i = 0; i < expectedRuleIntervals.size(); i++) {
      RuleInterval e = expectedRuleIntervals.get(i);
      RuleInterval a = intervals.get(i);
      String at = "interval " + i;
      assertEquals(at, e.getId(), a.getId());
      assertEquals(at, e.getStart(), a.getStart());
      assertEquals(at, e.getEnd(), a.getEnd());
      assertEquals(at, e.getCoverage(), a.getCoverage(), 0.0);
    }
    for (int i = 0; i < expectedZeros.size(); i++) {
      RuleInterval z = intervals.get(expectedRuleIntervals.size() + i);
      assertEquals("gap " + i, expectedZeros.get(i).getStart(), z.getStart());
      assertEquals("gap " + i, expectedZeros.get(i).getEnd(), z.getEnd());
      assertEquals("gap " + i, expectedZeros.get(i).getId(), z.getId());
      assertEquals("gap " + i, 0.0, z.getCoverage(), 0.0);
    }
    assertEquals(grammarBefore, describe(rules));
    return built;
  }

  private static List<String> describe(GrammarRules rules) {
    List<String> res = new ArrayList<String>();
    for (GrammarRuleRecord rule : rules) {
      for (RuleInterval ri : rule.getRuleIntervals()) {
        res.add(ri.getId() + " " + ri.getStart() + " " + ri.getEnd() + " " + ri.getCoverage());
      }
    }
    return res;
  }
}
