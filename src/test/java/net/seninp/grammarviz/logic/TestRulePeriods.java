package net.seninp.grammarviz.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Test;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * The Rules periodicity tab's Period and Period error (GV2-P1-09, ruling 81): the mean gap
 * between consecutive occurrence starts, and the population standard deviation of those gaps.
 * GrammarViz never set either, so the tab showed 0 for every rule.
 */
public class TestRulePeriods {

  private static final double EPS = 1e-12;

  @Test
  public void periodIsTheMeanGapAndErrorThePopulationSd() {
    // gaps 10 and 20: mean 15; population SD 5 (the sample SD would be 7.07)
    double[] p = GrammarVizChartData.periodAndError(new int[] { 0, 10, 30 });
    assertEquals(15.0, p[0], EPS);
    assertEquals(5.0, p[1], EPS);
    // the starts are taken in ascending order
    double[] q = GrammarVizChartData.periodAndError(new int[] { 30, 0, 10 });
    assertEquals(15.0, q[0], EPS);
    assertEquals(5.0, q[1], EPS);
    // one gap: the period is that gap, with no spread
    double[] r = GrammarVizChartData.periodAndError(new int[] { 7, 107 });
    assertEquals(100.0, r[0], EPS);
    assertEquals(0.0, r[1], EPS);
  }

  @Test
  public void oneOccurrenceHasNoPeriod() {
    double[] p = GrammarVizChartData.periodAndError(new int[] { 5 });
    assertTrue(Double.isNaN(p[0]));
    assertTrue(Double.isNaN(p[1]));
    double[] q = GrammarVizChartData.periodAndError(new int[0]);
    assertTrue(Double.isNaN(q[0]));
    assertTrue(Double.isNaN(q[1]));
  }

  private GrammarVizChartData chart;

  @Test
  public void everyRuleCarriesItsPeriodAfterProcessingAndPruning() throws Exception {
    for (GIAlgorithm gi : new GIAlgorithm[] { GIAlgorithm.SEQUITUR, GIAlgorithm.REPAIR }) {
      GrammarVizModel model = new GrammarVizModel();
      model.addListener(msg -> {
        if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
          chart = (GrammarVizChartData) msg.getPayload();
        }
      });
      model.setDataSource("src/resources/test-data/ecg0606_1.csv");
      model.loadData("0");
      model.processData(gi, true, NumerosityReductionStrategy.EXACT, 100, 4, 4, 0.05, null);
      assertNotNull(chart);
      int nonZero = checkPeriods(chart.getGrammarRules());
      assertTrue(gi + ": some rule has a non-zero period", nonZero > 0);
      chart.performRulePruning();
      checkPeriods(chart.getGrammarRules());
    }
  }

  /** Checks each rule against its own starts; returns how many rules have a period above 0. */
  private static int checkPeriods(GrammarRules rules) {
    int nonZero = 0;
    for (GrammarRuleRecord rule : rules) {
      ArrayList<RuleInterval> intervals = rule.getRuleIntervals();
      if (intervals.size() < 2) {
        assertTrue(rule.getRuleName(), Double.isNaN(rule.getPeriod()));
        assertTrue(rule.getRuleName(), Double.isNaN(rule.getPeriodError()));
        continue;
      }
      double[] starts = new double[intervals.size()];
      for (int i = 0; i < starts.length; i++) {
        starts[i] = intervals.get(i).getStart();
      }
      Arrays.sort(starts);
      double mean = (starts[starts.length - 1] - starts[0]) / (starts.length - 1);
      double sqd = 0;
      for (int i = 1; i < starts.length; i++) {
        sqd += (starts[i] - starts[i - 1] - mean) * (starts[i] - starts[i - 1] - mean);
      }
      assertEquals(rule.getRuleName(), mean, rule.getPeriod(), 1e-9);
      assertEquals(rule.getRuleName(), Math.sqrt(sqd / (starts.length - 1)),
          rule.getPeriodError(), 1e-9);
      if (rule.getPeriod() > 0) {
        nonZero++;
      }
    }
    return nonZero;
  }
}
