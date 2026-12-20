package net.seninp.grammarviz.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.sequitur.SequiturFactory;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * Pins the GUI's Find anomalies action on uncovered gaps at the series ends. With a sliding
 * window, a gap that starts at point 0 or reaches the last point is a candidate only if it is at
 * least as long as the window; in chunking mode the window field is hidden and the ends keep the
 * interior minimum, as in 3.1.0.
 */
public class TestGuiFinderEndGaps {

  private static final String ECG = "src/resources/test-data/ecg0606_1.csv";

  private GrammarVizChartData chart;

  @Test
  public void slidingWindowTopDiscordIs362NotAnEndGap() throws Exception {
    // Sequitur w100 p5 a5 EXACT leaves [0, 18) and [2290, 2299) uncovered; 3.1.0 reported
    // [2290, 2299) first (0.3233294843558684)
    DiscordRecords d = slidingWindow(100, 5, 5, new ArrayList<String>()).discords;
    assertTrue(String.valueOf(d), d.getSize() > 0);
    assertDiscord(d, 0, 362, 119, 26, 0.056949360054474735);
    for (int i = 0; i < d.getSize(); i++) {
      assertTrue("discord #" + i + ": " + d.get(i), d.get(i).getRuleId() > 0);
    }
  }

  @Test
  public void slidingWindowW100P5A5LogsThatNoUncoveredGapIsLongEnough() throws Exception {
    List<String> pane = new ArrayList<String>();
    slidingWindow(100, 5, 5, pane);
    assertTrue(String.join("\n", pane), pane.contains(
        "Grammarviz3: no uncovered gap is long enough to be an RRA candidate ..."));
  }

  @Test
  public void slidingWindowW100P4A4LogsThatEveryPointIsCovered() throws Exception {
    List<String> pane = new ArrayList<String>();
    slidingWindow(100, 4, 4, pane);
    assertTrue(String.join("\n", pane), pane.contains(
        "Grammarviz3: the whole timeseries is covered by rule intervals ..."));
  }

  @Test
  public void chunkingKeepsEndGapsShorterThanTheWindowField() throws Exception {
    // 20 segments of 114 or 115 points; the first and last, [0, 114) and [2184, 2299), are
    // uncovered: shorter than the window field's 170, longer than the interior minimum, 20.
    // The five rows are 3.1.0's.
    DiscordRecords d = chunking(new ArrayList<String>()).getAnomalies();
    assertEquals(String.valueOf(d), 5, d.getSize());
    assertDiscord(d, 0, 0, 114, -1, 0.11840191512525156);
    assertDiscord(d, 1, 2184, 115, -2, 0.10175274216230525);
    assertDiscord(d, 2, 804, 230, 2, 0.09131731392357825);
    assertDiscord(d, 3, 1264, 230, 1, 0.09012837139697268);
    assertDiscord(d, 4, 344, 230, 1, 0.08943658575139253);
  }

  @Test
  public void chunkingLogsTwoUncoveredGapCandidates() throws Exception {
    List<String> pane = new ArrayList<String>();
    chunking(pane);
    assertTrue(String.join("\n", pane), pane.contains(
        "Grammarviz3: included 2 uncovered gap interval(s) long enough for RRA search"));
  }

  /** Sequitur, EXACT, sliding window: runs the finder and adds its log pane lines to pane. */
  private static GrammarVizChartData slidingWindow(int window, int paa, int alphabet,
      List<String> pane) throws Exception {
    double[] series = TSProcessor.readFileColumn(ECG, 0, 0);
    GrammarVizChartData data = new GrammarVizChartData("ecg0606", series, true,
        NumerosityReductionStrategy.EXACT, window, paa, alphabet, 0.01);
    data.setGrammarRules(SequiturFactory.series2SequiturRules(series, window, paa, alphabet,
        NumerosityReductionStrategy.EXACT, 0.01));
    GrammarVizAnomalyFinder finder = new GrammarVizAnomalyFinder(data);
    finder.addListener(msg -> {
      if (GrammarVizMessage.STATUS_MESSAGE.equals(msg.getType())) {
        pane.add(String.valueOf(msg.getPayload()));
      }
    });
    finder.run();
    return data;
  }

  /**
   * Process data and Find anomalies as the GUI runs them, Sequitur, EXACT, sliding window off,
   * window field 170, 20 segments, alphabet 6; adds the log pane lines to pane.
   */
  private GrammarVizChartData chunking(List<String> pane) throws Exception {
    GrammarVizModel model = new GrammarVizModel();
    model.addListener(msg -> {
      if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
        chart = (GrammarVizChartData) msg.getPayload();
      }
    });
    model.setDataSource(ECG);
    model.loadData("0");
    model.processData(GIAlgorithm.SEQUITUR, false, NumerosityReductionStrategy.EXACT, 170, 20, 6,
        0.01, null);
    assertNotNull(chart);
    chart.addListener(msg -> {
      if (GrammarVizMessage.STATUS_MESSAGE.equals(msg.getType())) {
        pane.add(String.valueOf(msg.getPayload()));
      }
    });
    chart.findAnomalies();
    return chart;
  }

  private static void assertDiscord(DiscordRecords d, int i, int position, int length, int rule,
      double distance) {
    DiscordRecord r = d.get(i);
    String at = "discord #" + i + ": " + r;
    assertEquals(at, position, r.getPosition());
    assertEquals(at, length, r.getLength());
    assertEquals(at, rule, r.getRuleId());
    assertEquals(at, distance, r.getNNDistance(), 0.0);
  }
}
