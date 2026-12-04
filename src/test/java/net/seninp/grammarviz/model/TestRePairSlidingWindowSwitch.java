package net.seninp.grammarviz.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.logic.GrammarVizChartData;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * The GUI's 'sliding window' switch with RePair, through the model's Process data path, without a
 * window (audit GV-4). RePair used to run a sliding window whatever the switch said, with the
 * hidden window field and the 'Segments number' field as the PAA size.
 */
public class TestRePairSlidingWindowSwitch {

  private static final String DATA = "src/resources/test-data/ecg0606_1.csv";
  private static final int SEGMENTS = 100;

  private GrammarVizChartData chart;
  private final List<String> status = new ArrayList<String>();

  private GrammarVizChartData process(boolean slidingWindow, int windowSize) throws Exception {
    chart = null;
    GrammarVizModel model = new GrammarVizModel();
    model.addListener(msg -> {
      if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
        chart = (GrammarVizChartData) msg.getPayload();
      }
      else if (GrammarVizMessage.STATUS_MESSAGE.equals(msg.getType())) {
        status.add((String) msg.getPayload());
      }
    });
    model.setDataSource(DATA);
    model.loadData("0");
    model.processData(GIAlgorithm.REPAIR, slidingWindow, NumerosityReductionStrategy.NONE,
        windowSize, SEGMENTS, 4, 0.01, null);
    assertNotNull(chart);
    for (String s : status) {
      assertFalse(s, s.contains("error while processing"));
    }
    return chart;
  }

  private static List<String> intervals(GrammarVizChartData data) {
    List<String> res = new ArrayList<String>();
    for (GrammarRuleRecord r : data.getGrammarRules()) {
      res.add(r.getRuleName() + " " + r.getRuleIntervals());
    }
    return res;
  }

  @Test
  public void slidingWindowOffChunksTheSeries() throws Exception {
    GrammarVizChartData data = process(false, 170);
    assertFalse(data.isSlidingWindowOn());
    assertTrue(data.getGrammarRules().size() > 1);

    // every rule occurrence starts at a chunk boundary floor(i * n / segments)
    int n = data.getOriginalTimeseries().length;
    Set<Integer> chunkStarts = new HashSet<Integer>();
    for (int i = 0; i < SEGMENTS; i++) {
      chunkStarts.add((int) Math.floor((double) i * n / SEGMENTS));
    }
    for (GrammarRuleRecord r : data.getGrammarRules()) {
      for (RuleInterval ri : r.getRuleIntervals()) {
        assertTrue(r.getRuleName() + " " + ri, chunkStarts.contains(ri.getStart()));
      }
    }
  }

  @Test
  public void slidingWindowOffIgnoresTheWindowField() throws Exception {
    // the window field is hidden when the switch is off, so its value must not matter
    assertEquals(intervals(process(false, 170)), intervals(process(false, 120)));
  }
}
