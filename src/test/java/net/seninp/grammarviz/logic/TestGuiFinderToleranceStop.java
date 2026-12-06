package net.seninp.grammarviz.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import net.seninp.gi.sequitur.SequiturFactory;
import net.seninp.grammarviz.anomaly.RRADiscordRecords;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * Ruling 82 end to end: GrammarVizAnomalyFinder.run() on an exactly repeating series. RRA's
 * result is an RRADiscordRecords, which implements ToleranceStopReport, so the log pane gets the
 * sentence RRA logs when the 1e-9 tolerance stops the search.
 */
public class TestGuiFinderToleranceStop {

  @Test
  public void theStopSentenceOfARepeatingSeriesReachesTheLogPane() throws Exception {
    // twelve copies of the same 50 doubles: every repeat is at distance 0
    double[] series = new double[600];
    for (int i = 0; i < series.length; i++) {
      series[i] = Math.sin(2 * Math.PI * (i % 50) / 50);
    }
    GrammarVizChartData data = new GrammarVizChartData("repeating", series, true,
        NumerosityReductionStrategy.EXACT, 50, 4, 4, 0.01);
    data.setGrammarRules(SequiturFactory.series2SequiturRules(series, 50, 4, 4,
        NumerosityReductionStrategy.EXACT, 0.01));

    GrammarVizAnomalyFinder finder = new GrammarVizAnomalyFinder(data);
    List<String> pane = new ArrayList<String>();
    finder.addListener(msg -> {
      if (GrammarVizMessage.STATUS_MESSAGE.equals(msg.getType())) {
        pane.add(String.valueOf(msg.getPayload()));
      }
    });
    finder.run();

    assertTrue(data.discords.toString(), data.discords instanceof RRADiscordRecords);
    String stop = ((RRADiscordRecords) data.discords).getToleranceStopMessage();
    assertTrue(data.discords.toString(), null != stop);
    assertTrue(stop, stop.startsWith("stopping the discord search: the best remaining candidate"));
    List<String> stops = new ArrayList<String>();
    for (String line : pane) {
      if (line.startsWith("Grammarviz3: stopping the discord search")) {
        stops.add(line);
      }
    }
    assertEquals(String.join("\n", pane), 1, stops.size());
    assertEquals("Grammarviz3: " + stop, stops.get(0));
  }
}
