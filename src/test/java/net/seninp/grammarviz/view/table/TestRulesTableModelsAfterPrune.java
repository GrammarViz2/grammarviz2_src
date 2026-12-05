package net.seninp.grammarviz.view.table;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.grammarviz.logic.GrammarVizChartData;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * The rules and periodicity tables after 'Prune rules', run on the table models without a window
 * (audit GV-5). Pruning keeps the original rule numbers, so they have gaps, and the periodicity
 * table looked rules up by 0..size-1: it showed 1 row of 3 at window 170.
 */
public class TestRulesTableModelsAfterPrune {

  private GrammarVizChartData chart;

  private GrammarRules rules(int window, boolean prune) throws Exception {
    GrammarVizModel model = new GrammarVizModel();
    model.addListener(msg -> {
      if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
        chart = (GrammarVizChartData) msg.getPayload();
      }
    });
    model.setDataSource("src/resources/test-data/ecg0606_1.csv");
    model.loadData("0");
    model.processData(GIAlgorithm.SEQUITUR, true, NumerosityReductionStrategy.EXACT, window, 4, 4,
        0.01, null);
    assertNotNull(chart);
    if (prune) {
      chart.performRulePruning();
    }
    return chart.getGrammarRules();
  }

  private static List<Integer> ids(GrammarRules rules) {
    List<Integer> res = new ArrayList<Integer>();
    for (GrammarRuleRecord r : rules) {
      res.add(r.ruleNumber());
    }
    return res;
  }

  /** The rule numbers in the table's first column, top to bottom. */
  private static List<Integer> tableIds(GrammarvizRulesTableDataModel table) {
    List<Integer> res = new ArrayList<Integer>();
    for (int row = 0; row < table.getRowCount(); row++) {
      res.add((Integer) table.getValueAt(row, 0));
    }
    return res;
  }

  private void checkBothTables(GrammarRules rules) {
    PeriodicityTableModel periodicity = new PeriodicityTableModel();
    periodicity.update(rules);
    assertEquals("periodicity table", ids(rules), tableIds(periodicity));

    GrammarvizRulesTableModel rulesTable = new GrammarvizRulesTableModel();
    rulesTable.update(rules);
    assertEquals("rules table", ids(rules), tableIds(rulesTable));
  }

  @Test
  public void tablesListEveryRuleAfterPruning() throws Exception {
    for (int window : new int[] { 170, 100 }) {
      GrammarRules rules = rules(window, true);
      boolean gap = false;
      for (int i = 0; i < rules.size(); i++) {
        gap |= null == rules.get(i);
      }
      assertTrue("window " + window + ": the pruned grammar must have gaps in its rule numbers",
          gap);
      checkBothTables(rules);
    }
  }

  @Test
  public void tablesListEveryRuleWithoutPruning() throws Exception {
    GrammarRules rules = rules(170, false);
    assertTrue(rules.size() > 3);
    checkBothTables(rules);
  }

  @Test
  public void tablesAreEmptyForNoRules() {
    PeriodicityTableModel periodicity = new PeriodicityTableModel();
    periodicity.update(null);
    assertEquals(0, periodicity.getRowCount());
    GrammarvizRulesTableModel rulesTable = new GrammarvizRulesTableModel();
    rulesTable.update(null);
    assertEquals(0, rulesTable.getRowCount());
  }
}
