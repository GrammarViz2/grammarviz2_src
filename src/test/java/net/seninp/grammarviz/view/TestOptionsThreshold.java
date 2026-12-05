package net.seninp.grammarviz.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import java.text.ParseException;
import javax.swing.JFormattedTextField;
import javax.swing.JTextField;
import org.junit.Test;
import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.logic.CoverageCountStrategy;
import net.seninp.grammarviz.session.UserSession;

/**
 * The options dialog's normalization threshold must be a finite number greater than 0, read as
 * typed.
 * The pane is built headless. The dialog itself (a JDialog) needs a display: that it shows the
 * warning and stays open is not tested here; {@link GrammarvizOptionsPane#saveValues}, which
 * it calls and which decides what is saved, is.
 */
public class TestOptionsThreshold {

  /** The pane shows the session's threshold; the getter reads the field's text back. */
  private static GrammarvizOptionsPane paneShowing(double threshold) {
    UserSession session = new UserSession();
    session.normalizationThreshold = threshold;
    return new GrammarvizOptionsPane(session);
  }

  private static void assertRejected(double threshold, String got) {
    GrammarvizOptionsPane pane = paneShowing(threshold);
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        pane::getNormalizationThreshold);
    assertEquals("normalization threshold must be finite and > 0, got " + got, e.getMessage());
  }

  @Test
  public void rejectsZeroNegativeAndNaN() {
    assertRejected(0.0, "0.0");
    assertRejected(-0.01, "-0.01");
    assertRejected(Double.NaN, "NaN");
  }

  @Test
  public void acceptsPositive() {
    assertEquals(0.05, paneShowing(0.05).getNormalizationThreshold(), 0.0);
    assertEquals(1.0E308, paneShowing(1.0E308).getNormalizationThreshold(), 0.0);
  }

  @Test
  public void rejectsInfinity() {
    // rulings 10 and 19 (2026-12-05): before, +Infinity was saved
    assertRejected(Double.POSITIVE_INFINITY, "Infinity");
    assertRejected(Double.NEGATIVE_INFINITY, "-Infinity");
  }

  @Test
  public void rejectsText() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarvizOptionsPane.parseNormalizationThreshold("abc"));
    assertEquals("normalization threshold must be a finite number > 0, got \"abc\"",
        e.getMessage());
    assertEquals(0.01, GrammarvizOptionsPane.parseNormalizationThreshold(" 0.01 "), 0.0);
  }

  @Test
  public void parsesWithoutRoundingGroupingOrLocale() {
    assertEquals(0.0005, GrammarvizOptionsPane.parseNormalizationThreshold("0.0005"), 0.0);
    assertEquals(0.001, GrammarvizOptionsPane.parseNormalizationThreshold("1e-3"), 0.0);
    assertEquals(1000.0, GrammarvizOptionsPane.parseNormalizationThreshold("1000"), 0.0);
    assertEquals(0.05, GrammarvizOptionsPane.parseNormalizationThreshold("0.05"), 0.0);
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarvizOptionsPane.parseNormalizationThreshold("0,05"));
    assertEquals("normalization threshold must be a finite number > 0, got \"0,05\"",
        e.getMessage());
  }

  @Test
  public void displayedValueParsesBackToTheSameValue() {
    for (double t : new double[] { 0.0005, 0.0006, 1e-7, 0.05, 0.123456789, 1000.0,
        12345.678 }) {
      String text = GrammarvizOptionsPane.formatNormalizationThreshold(t);
      assertEquals(text, t, GrammarvizOptionsPane.parseNormalizationThreshold(text), 0.0);
      assertEquals(text, t, paneShowing(t).getNormalizationThreshold(), 0.0);
    }
  }

  /** Types into the field and moves the focus away, as a user does before pressing Save. */
  private static void type(String text) throws ParseException {
    JTextField field = GrammarvizOptionsPane.normalizationThresholdField();
    field.setText(text);
    if (field instanceof JFormattedTextField) {
      // what COMMIT_OR_REVERT does on focus loss
      JFormattedTextField f = (JFormattedTextField) field;
      f.commitEdit();
      f.setValue(f.getValue());
    }
  }

  @Test
  public void typedTextIsReadAsTyped() throws ParseException {
    GrammarvizOptionsPane pane = paneShowing(0.05);
    type("0.0005");
    assertEquals(0.0005, pane.getNormalizationThreshold(), 0.0);
    type("0.0006");
    assertEquals(0.0006, pane.getNormalizationThreshold(), 0.0);
    type("1000");
    assertEquals(1000.0, pane.getNormalizationThreshold(), 0.0);
    type("1e-3");
    assertEquals(0.001, pane.getNormalizationThreshold(), 0.0);
  }

  /** A pane whose seven saved values all differ from a new session's defaults. */
  private static GrammarvizOptionsPane paneWithNonDefaults() {
    UserSession shown = new UserSession();
    shown.countStrategy = CoverageCountStrategy.LEVEL;
    shown.giAlgorithm = GIAlgorithm.SEQUITUR;
    shown.ruleDensityOutputFileName = "density.txt";
    shown.grammarOutputFileName = "grammar.txt";
    shown.anomaliesOutputFileName = "anomalies.txt";
    shown.chartsSaveFolder = "charts";
    return new GrammarvizOptionsPane(shown);
  }

  @Test
  public void saveRejectsABadThresholdAndWritesNothing() throws ParseException {
    GrammarvizOptionsPane pane = paneWithNonDefaults();
    UserSession defaults = new UserSession();
    for (String bad : new String[] { "0", "-0.01", "NaN", "Infinity", "0,05", "abc" }) {
      UserSession session = new UserSession();
      type(bad);
      assertThrows(bad, IllegalArgumentException.class, () -> pane.saveValues(session));
      assertEquals(bad, defaults.normalizationThreshold, session.normalizationThreshold, 0.0);
      assertEquals(bad, defaults.countStrategy, session.countStrategy);
      assertEquals(bad, defaults.giAlgorithm, session.giAlgorithm);
      assertEquals(bad, defaults.ruleDensityOutputFileName, session.ruleDensityOutputFileName);
      assertEquals(bad, defaults.grammarOutputFileName, session.grammarOutputFileName);
      assertEquals(bad, defaults.anomaliesOutputFileName, session.anomaliesOutputFileName);
      assertEquals(bad, defaults.chartsSaveFolder, session.chartsSaveFolder);
    }
  }

  @Test
  public void saveWritesAGoodThresholdAndEveryField() throws ParseException {
    GrammarvizOptionsPane pane = paneWithNonDefaults();
    UserSession session = new UserSession();
    type("0.0005");
    pane.saveValues(session);
    assertEquals(0.0005, session.normalizationThreshold, 0.0);
    assertEquals(CoverageCountStrategy.LEVEL, session.countStrategy);
    assertEquals(GIAlgorithm.SEQUITUR, session.giAlgorithm);
    assertEquals("density.txt", session.ruleDensityOutputFileName);
    assertEquals("grammar.txt", session.grammarOutputFileName);
    assertEquals("anomalies.txt", session.anomaliesOutputFileName);
    assertEquals("charts", session.chartsSaveFolder);
  }

}
