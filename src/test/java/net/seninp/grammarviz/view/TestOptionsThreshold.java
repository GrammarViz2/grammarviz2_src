package net.seninp.grammarviz.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import org.junit.Test;
import net.seninp.grammarviz.session.UserSession;

/**
 * The options dialog's normalization threshold must be a number greater than 0. The pane is
 * built headless; the dialog itself (a JDialog) needs a display and is not tested here.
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
    assertEquals("normalization threshold must be > 0, got " + got, e.getMessage());
  }

  @Test
  public void rejectsZeroNegativeAndNaN() {
    assertRejected(0.0, "0.0");
    assertRejected(-0.01, "-0.01");
    assertRejected(Double.NaN, "NaN");
  }

  @Test
  public void acceptsPositiveAndInfinity() {
    assertEquals(0.05, paneShowing(0.05).getNormalizationThreshold(), 0.0);
    assertEquals(Double.POSITIVE_INFINITY,
        paneShowing(Double.POSITIVE_INFINITY).getNormalizationThreshold(), 0.0);
  }

  @Test
  public void rejectsText() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarvizOptionsPane.parseNormalizationThreshold("abc"));
    assertEquals("normalization threshold must be a number > 0, got \"abc\"", e.getMessage());
    assertEquals(0.01, GrammarvizOptionsPane.parseNormalizationThreshold(" 0.01 "), 0.0);
  }

}
