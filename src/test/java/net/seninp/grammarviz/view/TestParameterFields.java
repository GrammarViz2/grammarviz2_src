package net.seninp.grammarviz.view;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import org.junit.Test;

/**
 * GV-17: the main window's SAX fields and the cluster dialog's thresholds are checked before
 * use. Before, the view ran Integer.valueOf and Double.parseDouble on the text: a bad value
 * ended the action with a NumberFormatException on the event thread, after the fields read
 * before it had already been written into the session, and out-of-range values such as PAA 0
 * or alphabet 25 reached the model. The view, which needs a display, shows the message and
 * keeps the session's settings; this tests the parsing it calls.
 */
public class TestParameterFields {

  private static void assertSaxRejected(String message, String w, String p, String a) {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> ParameterFields.parseSaxParameters(w, p, a));
    assertEquals(message, e.getMessage());
  }

  private static void assertClusterRejected(String message, String length, String overlap) {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> ParameterFields.parseClusterThresholds(length, overlap));
    assertEquals(message, e.getMessage());
  }

  @Test
  public void parsesValidSaxFields() {
    assertArrayEquals(new int[] { 170, 4, 4 },
        ParameterFields.parseSaxParameters("170", "4", "4"));
    assertArrayEquals(new int[] { 2, 1, 20 },
        ParameterFields.parseSaxParameters(" 2", "1 ", "20"));
  }

  @Test
  public void rejectsBadSaxFields() {
    assertSaxRejected("window size must be an integer >= 2, got \"abc\"", "abc", "4", "4");
    assertSaxRejected("window size must be an integer >= 2, got \"\"", "", "4", "4");
    assertSaxRejected("window size must be an integer >= 2, got \"1\"", "1", "4", "4");
    assertSaxRejected("PAA size must be an integer >= 1, got \"0\"", "100", "0", "4");
    assertSaxRejected("PAA size must be an integer >= 1, got \"4.5\"", "100", "4.5", "4");
    assertSaxRejected("alphabet size must be an integer in 2..20, got \"1\"", "100", "4", "1");
    assertSaxRejected("alphabet size must be an integer in 2..20, got \"25\"", "100", "4", "25");
  }

  @Test
  public void parsesValidClusterThresholds() {
    assertArrayEquals(new double[] { 0.1, 0.5 },
        ParameterFields.parseClusterThresholds("0.1", "0.5"), 0.0);
    assertArrayEquals(new double[] { 0.0, 1.0 },
        ParameterFields.parseClusterThresholds("0", "1"), 0.0);
    assertArrayEquals(new double[] { 2.5, 0.0 },
        ParameterFields.parseClusterThresholds("2.5", "0"), 0.0);
  }

  @Test
  public void rejectsBadClusterThresholds() {
    assertClusterRejected("length threshold must be a number >= 0, got \"x\"", "x", "0.5");
    assertClusterRejected("length threshold must be a number >= 0, got \"-0.1\"", "-0.1", "0.5");
    assertClusterRejected("length threshold must be a number >= 0, got \"NaN\"", "NaN", "0.5");
    assertClusterRejected("overlap threshold must be a number in [0, 1], got \"1.5\"", "0.1",
        "1.5");
    assertClusterRejected("overlap threshold must be a number in [0, 1], got \"\"", "0.1", "");
  }
}
