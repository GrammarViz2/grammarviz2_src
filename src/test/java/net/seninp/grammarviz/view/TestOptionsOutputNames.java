package net.seninp.grammarviz.view;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import net.seninp.grammarviz.session.UserSession;

/**
 * The options pane shows the session's four output names, and saving writes back what it shows.
 * Before, it loaded only the rule-density name. The fields are static, so the other three kept the
 * text last typed into them, even after Cancel (empty text on the first open), and Save wrote that
 * text into the session.
 */
public class TestOptionsOutputNames {

  private static UserSession named(String suffix) {
    UserSession s = new UserSession();
    s.ruleDensityOutputFileName = "density" + suffix;
    s.grammarOutputFileName = "grammar" + suffix;
    s.anomaliesOutputFileName = "anomalies" + suffix;
    s.chartsSaveFolder = "charts" + suffix;
    return s;
  }

  @Test
  public void showsTheSessionNames() {
    GrammarvizOptionsPane pane = new GrammarvizOptionsPane(named("-a"));
    assertEquals("density-a", pane.getRuleCoverageFileName());
    assertEquals("grammar-a", pane.getGrammarOutputFileName());
    assertEquals("anomalies-a", pane.getAnomalyOutputFileName());
    assertEquals("charts-a", pane.getChartsFolderName());
  }

  @Test
  public void saveKeepsTheNamesOfTheSessionShown() {
    // the fields are static: a pane opened for one session must not carry another's names
    new GrammarvizOptionsPane(named("-old"));
    UserSession shown = named("-b");
    GrammarvizOptionsPane pane = new GrammarvizOptionsPane(shown);
    UserSession saved = new UserSession();
    pane.saveValues(saved);
    assertEquals("density-b", saved.ruleDensityOutputFileName);
    assertEquals("grammar-b", saved.grammarOutputFileName);
    assertEquals("anomalies-b", saved.anomaliesOutputFileName);
    assertEquals("charts-b", saved.chartsSaveFolder);
  }

}
