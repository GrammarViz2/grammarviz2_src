package net.seninp.grammarviz.logic;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * 'Prune rules' then 'Cluster rules', the model operations behind the two buttons, run without a
 * window (audit GV-27). Pruning keeps the original rule numbers, so they have gaps, and clustering
 * looked rules up by 0..size-1 and threw NullPointerException at the first gap.
 */
public class TestClusterAfterPrune {

  private GrammarVizChartData chart;

  private GrammarVizChartData process() throws Exception {
    GrammarVizModel model = new GrammarVizModel();
    model.addListener(msg -> {
      if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
        chart = (GrammarVizChartData) msg.getPayload();
      }
    });
    model.setDataSource("src/resources/test-data/ecg0606_1.csv");
    model.loadData("0");
    // the GUI defaults: Sequitur, window 170, PAA 4, alphabet 4, EXACT, threshold 0.01
    model.processData(GIAlgorithm.SEQUITUR, true, NumerosityReductionStrategy.EXACT, 170, 4, 4,
        0.01, null);
    assertNotNull(chart);
    return chart;
  }

  @Test
  public void clusterRulesAfterPruneRules() throws Exception {
    GrammarVizChartData data = process();
    data.performRulePruning();

    GrammarRules rules = data.getGrammarRules();
    boolean gap = false;
    for (int i = 0; i < rules.size(); i++) {
      gap |= null == rules.getRuleRecord(i);
    }
    assertTrue("the pruned grammar must have gaps in its rule numbers", gap);

    // the 'Cluster rules' dialog defaults
    data.performRemoveOverlapping(0.1, 0.5);
    assertFalse(data.getArrPackedRuleRecords().isEmpty());
  }

  @Test
  public void clusterRulesWithoutPruning() throws Exception {
    GrammarVizChartData data = process();
    assertNull(data.getGrammarRules().getRuleRecord(data.getGrammarRules().size()));
    data.performRemoveOverlapping(0.1, 0.5);
    assertFalse(data.getArrPackedRuleRecords().isEmpty());
  }
}
