package net.seninp.grammarviz.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import org.junit.Test;

import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * GI3-01: R0, the grammar's start rule, is not a motif. With jmotif-gi 2.2.0 both algorithms
 * give R0 one interval [0, n) (ruling 71). The rule density and the motif list behind 'Cluster
 * rules' took it in, so the packed rules had a class of the whole series' length; Sequitur did
 * so before 2.2.0 too. The chart panel and RRA already skip R0.
 */
public class TestR0NotAMotif {

  private GrammarVizChartData chart;

  private GrammarVizChartData process(GIAlgorithm gi) throws Exception {
    GrammarVizModel model = new GrammarVizModel();
    model.addListener(msg -> {
      if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
        chart = (GrammarVizChartData) msg.getPayload();
      }
    });
    model.setDataSource("src/resources/test-data/ecg0606_1.csv");
    model.loadData("0");
    model.processData(gi, true, NumerosityReductionStrategy.EXACT, 100, 4, 4, 0.01, null);
    assertNotNull(chart);
    return chart;
  }

  private static void assertNoR0(GrammarVizChartData data) {
    ArrayList<SAXMotif> motifs = data.getAllMotifs();
    assertTrue("no motifs", !motifs.isEmpty());
    for (SAXMotif m : motifs) {
      assertTrue("R0 in the motif list: " + m.getPos(), 0 != m.getRuleIndex());
    }
    int n = data.getOriginalTimeseries().length;
    // the 'Cluster rules' dialog defaults
    data.performRemoveOverlapping(0.1, 0.5);
    for (PackedRuleRecord r : data.getArrPackedRuleRecords()) {
      assertTrue("a class of the whole series' length " + r.getMaxLength() + " (n = " + n + ")",
          r.getMaxLength() < n);
    }
  }

  @Test
  public void rePairPackedRulesLeaveOutR0() throws Exception {
    GrammarVizChartData data = process(GIAlgorithm.REPAIR);
    assertNoR0(data);
    // 6 classes, as under jmotif-gi 2.1.1, whose RePair R0 had no interval; the largest is 186
    // (2.1.1: 175). At 6f4f323 there were 7, the largest R0's 2300
    assertEquals(6, data.getArrPackedRuleRecords().size());
  }

  @Test
  public void sequiturPackedRulesLeaveOutR0() throws Exception {
    assertNoR0(process(GIAlgorithm.SEQUITUR));
  }
}
