package net.seninp.grammarviz.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import net.seninp.gi.GIAlgorithm;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * Ruling 13 (2026-12-05): Process data writes the grammar to the Options dialog's grammar output
 * file when one is set. Before, GrammarVizModel.processData took the file name and ignored it.
 * Runs on the model, without a window.
 */
public class TestGrammarOutputFile {

  private static final String DATA = "src/resources/test-data/ecg0606_1.csv";

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private static GrammarVizModel loaded() {
    GrammarVizModel model = new GrammarVizModel();
    model.setDataSource(DATA);
    model.loadData("");
    return model;
  }

  @Test
  public void processDataWritesTheGrammarFile() throws Exception {
    for (GIAlgorithm algorithm : GIAlgorithm.values()) {
      File out = new File(tmp.getRoot(), algorithm + "-grammar.txt");
      loaded().processData(algorithm, true, NumerosityReductionStrategy.EXACT, 100, 4, 4, 0.01,
          out.getPath());
      assertTrue(algorithm + ": no grammar file", out.isFile());
      List<String> lines = Files.readAllLines(out.toPath(), StandardCharsets.UTF_8);
      assertEquals("# filename: " + DATA, lines.get(0));
      assertEquals("# sliding window: true", lines.get(1));
      assertEquals("# window size: 100", lines.get(2));
      assertEquals("# paa size: 4", lines.get(3));
      assertEquals("# alphabet size: 4", lines.get(4));
      assertEquals("/// R0", lines.get(5));
      assertTrue(lines.get(6), lines.get(6).startsWith("R0 -> '"));
      assertTrue(algorithm + ": no rule R1", lines.contains("/// R1"));
    }
  }

  @Test
  public void chunkingWritesNoWindowSize() throws Exception {
    File out = new File(tmp.getRoot(), "chunked.txt");
    loaded().processData(GIAlgorithm.SEQUITUR, false, NumerosityReductionStrategy.EXACT, 100, 40,
        4, 0.01, out.getPath());
    List<String> lines = Files.readAllLines(out.toPath(), StandardCharsets.UTF_8);
    assertEquals("# sliding window: false", lines.get(1));
    assertEquals("# paa size: 40", lines.get(2));
  }

  @Test
  public void noFileIsWrittenWithoutAName() throws Exception {
    loaded().processData(GIAlgorithm.SEQUITUR, true, NumerosityReductionStrategy.EXACT, 100, 4, 4,
        0.01, null);
    loaded().processData(GIAlgorithm.SEQUITUR, true, NumerosityReductionStrategy.EXACT, 100, 4, 4,
        0.01, "  ");
    assertFalse(new File("  ").exists());
    assertFalse(new File("null").exists());
  }
}
