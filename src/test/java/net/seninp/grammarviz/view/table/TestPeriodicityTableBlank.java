package net.seninp.grammarviz.view.table;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.table.TableRowSorter;
import org.junit.Test;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;

/**
 * A rule with a single occurrence has no period (GV2-P1-09, ruling 81). The periodicity table
 * shows a blank cell for it, not "NaN"; the Double renderer and the row sorter accept the blank.
 */
public class TestPeriodicityTableBlank {

  private static GrammarRuleRecord rule(int number, double period, double error) {
    GrammarRuleRecord r = new GrammarRuleRecord();
    r.setRuleNumber(number);
    r.setOccurrences(new int[] { 0 });
    r.setRuleIntervals(new ArrayList<RuleInterval>());
    r.setMeanLength(10);
    r.setPeriod(period);
    r.setPeriodError(error);
    return r;
  }

  @Test
  public void noPeriodShowsBlankAndSorts() {
    GrammarRules rules = new GrammarRules();
    rules.addRule(rule(0, 25.0, 2.5));
    rules.addRule(rule(1, Double.NaN, Double.NaN));
    rules.addRule(rule(2, 12.0, 0.0));
    PeriodicityTableModel model = new PeriodicityTableModel();
    model.update(rules);

    int period = PeriodicityTableColumns.PERIOD.ordinal();
    int error = PeriodicityTableColumns.PERIOD_ERROR.ordinal();
    assertEquals(25.0, (Double) model.getValueAt(0, period), 0);
    assertNull(model.getValueAt(1, period));
    assertNull(model.getValueAt(1, error));
    assertEquals(0.0, (Double) model.getValueAt(2, error), 0);

    CellDoubleRenderer renderer = new CellDoubleRenderer();
    renderer.setValue(model.getValueAt(1, period));
    assertEquals("", renderer.getText());
    renderer.setValue(model.getValueAt(0, period));
    assertTrue(renderer.getText().startsWith("25"));

    TableRowSorter<PeriodicityTableModel> sorter = new TableRowSorter<PeriodicityTableModel>(model);
    sorter.setSortKeys(Arrays.asList(new RowSorter.SortKey(period, SortOrder.ASCENDING)));
    // the blank row sorts first, then 12 (rule 2), then 25 (rule 0)
    assertEquals(1, sorter.convertRowIndexToModel(0));
    assertEquals(2, sorter.convertRowIndexToModel(1));
    assertEquals(0, sorter.convertRowIndexToModel(2));
  }
}
