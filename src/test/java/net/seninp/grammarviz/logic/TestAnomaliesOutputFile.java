package net.seninp.grammarviz.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizModel;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * Ruling 13 (2026-12-05): Find anomalies writes the anomalies to the Options dialog's anomalies
 * output file when one is set. Before, the name was kept in the session and never used. The view
 * passes the session's name to {@link GrammarVizChartData#findAnomalies(String)}; this runs the
 * chart data without a window.
 */
public class TestAnomaliesOutputFile {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private static GrammarVizChartData chartData() throws Exception {
    GrammarVizModel model = new GrammarVizModel();
    List<GrammarVizChartData> charts = new ArrayList<>();
    model.addListener(msg -> {
      if (GrammarVizMessage.CHART_MESSAGE.equals(msg.getType())) {
        charts.add((GrammarVizChartData) msg.getPayload());
      }
    });
    model.setDataSource("src/resources/test-data/ecg0606_1.csv");
    model.loadData("");
    model.processData(GIAlgorithm.REPAIR, true, NumerosityReductionStrategy.EXACT, 100, 4, 4,
        0.01, null);
    assertEquals(1, charts.size());
    return charts.get(0);
  }

  @Test
  public void findAnomaliesWritesTheFile() throws Exception {
    GrammarVizChartData data = chartData();
    File out = new File(tmp.getRoot(), "anomalies.csv");
    data.findAnomalies(out.getPath());
    DiscordRecords discords = data.getAnomalies();
    assertNotNull(discords);
    assertTrue(discords.getSize() > 0);
    List<String> lines = Files.readAllLines(out.toPath(), StandardCharsets.UTF_8);
    assertEquals("rank,position,length,nn_distance,rule", lines.get(0));
    assertEquals(discords.getSize() + 1, lines.size());
    for (int i = 0; i < discords.getSize(); i++) {
      DiscordRecord d = discords.get(i);
      assertEquals(i + "," + d.getPosition() + "," + d.getLength() + "," + d.getNNDistance() + ","
          + d.getRuleId(), lines.get(i + 1));
    }
  }

  @Test
  public void noFileIsWrittenWithoutAName() throws Exception {
    GrammarVizChartData data = chartData();
    data.findAnomalies(" ");
    data.findAnomalies();
    assertEquals(0, tmp.getRoot().list().length);
    assertTrue(data.getAnomalies().getSize() > 0);
  }

  @Test
  public void anEmptyResultWritesTheHeader() throws Exception {
    File out = new File(tmp.getRoot(), "none.csv");
    GrammarVizChartData.writeAnomalies(new DiscordRecords(), out.getPath());
    assertEquals(List.of("rank,position,length,nn_distance,rule"),
        Files.readAllLines(out.toPath(), StandardCharsets.UTF_8));
  }
}
