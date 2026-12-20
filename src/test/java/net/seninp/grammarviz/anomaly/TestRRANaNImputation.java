package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.logic.GrammarVizChartData;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import net.seninp.util.NaNImputation;

/**
 * Ruling 1 (2026-12-05): a series with NaN gives the RRA result of its imputed copy, called
 * directly and through the GUI's load, Process data and Find anomalies. RRA PAA-reduces and
 * z-normalizes spans with jmotif-sax's TSProcessor, which takes NaN as it is, so the series must
 * be imputed before; RRAImplementation imputes it itself when called directly.
 */
public class TestRRANaNImputation {

  private static final int[] NAN_AT = { 0, 1, 2, 333, 600, 601, 602, 603, 604, 999 };

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private static double[] withNaN() throws Exception {
    double[] x = RRATestSupport.loadSeries("src/resources/test-data/ecg0606_1.csv", 1000);
    for (int i : NAN_AT) {
      x[i] = Double.NaN;
    }
    return x;
  }

  private static List<String> summary(DiscordRecords discords) {
    List<String> res = new ArrayList<>();
    for (DiscordRecord d : discords) {
      res.add(d.getPosition() + " " + d.getLength() + " " + d.getNNDistance() + " "
          + d.getRuleId());
    }
    return res;
  }

  @Test
  public void rraTakesTheImputedSeries() throws Exception {
    double[] nan = withNaN();
    double[] imputed = NaNImputation.interpolateNaN(nan);
    for (GIAlgorithm algorithm : GIAlgorithm.values()) {
      GrammarRules rules = RRATestSupport.inferGrammar(algorithm, imputed, 100, 4, 4,
          NumerosityReductionStrategy.EXACT, 0.01);
      ArrayList<RuleInterval> intervals = RRAIntervalBuilder.fromGrammarRules(rules,
          imputed.length, 100, 4);
      DiscordRecords a = RRAImplementation.series2RRAAnomalies(nan, 3, intervals, 0.01,
          new Random(0));
      DiscordRecords b = RRAImplementation.series2RRAAnomalies(imputed, 3, intervals, 0.01,
          new Random(0));
      assertEquals(algorithm.toString(), 3, b.getSize());
      assertEquals(algorithm.toString(), summary(b), summary(a));
      DiscordRecord one = RRAImplementation.findBestDiscordForIntervals(nan, intervals,
          new HashSet<Integer>(), 0.01, new Random(0));
      assertEquals(b.get(0).getPosition(), one.getPosition());
      assertEquals(b.get(0).getNNDistance(), one.getNNDistance(), 0.0);
    }
    assertTrue("the input is not modified", Double.isNaN(nan[333]));
  }

  private GrammarVizChartData guiAnomalies(double[] series, String name) throws Exception {
    List<String> lines = new ArrayList<>();
    for (double v : series) {
      lines.add(Double.toString(v));
    }
    File f = tmp.newFile(name);
    Files.write(f.toPath(), lines, StandardCharsets.UTF_8);
    GrammarVizModel model = new GrammarVizModel();
    List<GrammarVizChartData> charts = new ArrayList<>();
    model.addListener(msg -> {
      if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
        charts.add((GrammarVizChartData) msg.getPayload());
      }
    });
    model.setDataSource(f.getPath());
    model.loadData("");
    model.processData(GIAlgorithm.SEQUITUR, true, NumerosityReductionStrategy.EXACT, 100, 4, 4,
        0.01, null);
    GrammarVizChartData data = charts.get(0);
    data.findAnomalies();
    return data;
  }

  @Test
  public void theGuiTakesTheImputedSeries() throws Exception {
    double[] nan = withNaN();
    GrammarVizChartData a = guiAnomalies(nan, "nan.txt");
    GrammarVizChartData b = guiAnomalies(NaNImputation.interpolateNaN(nan), "imputed.txt");
    assertEquals(nan.length, a.getOriginalTimeseries().length);
    assertTrue(b.getAnomalies().getSize() > 0);
    assertEquals(summary(b.getAnomalies()), summary(a.getAnomalies()));
  }
}
