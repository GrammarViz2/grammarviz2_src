package net.seninp.grammarviz.view;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import org.junit.Test;

/**
 * GV-17: the main window's SAX fields and the cluster dialog's thresholds are checked before
 * use. Before, the view ran Integer.valueOf and Double.parseDouble on the text: a bad value
 * ended the action with a NumberFormatException on the event thread, after the fields read
 * before it had already been written into the session. The check refuses only text that is not a
 * number and SAX values with which Process data failed before (GrammarVizModel.processData on
 * ecg0606: window 0 and -1 with a sliding window, PAA -1, alphabet 1 and 21). Values that ran
 * before, such as window 1, PAA 0 and any threshold, are still accepted. The view, which needs a
 * display, shows the message and keeps the session's settings; this tests the parsing it calls.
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
    assertArrayEquals(new int[] { 1, 0, 20 },
        ParameterFields.parseSaxParameters(" 1", "0 ", "20"));
    assertArrayEquals(new int[] { 2, 1, 2 }, ParameterFields.parseSaxParameters("2", "1", "2"));
  }

  @Test
  public void rejectsBadSaxFields() {
    assertSaxRejected("window size must be an integer >= 1, got \"abc\"", "abc", "4", "4");
    assertSaxRejected("window size must be an integer >= 1, got \"\"", "", "4", "4");
    assertSaxRejected("window size must be an integer >= 1, got \"0\"", "0", "4", "4");
    assertSaxRejected("window size must be an integer >= 1, got \"-1\"", "-1", "4", "4");
    assertSaxRejected("PAA size must be an integer >= 0, got \"-1\"", "100", "-1", "4");
    assertSaxRejected("PAA size must be an integer >= 0, got \"4.5\"", "100", "4.5", "4");
    assertSaxRejected("alphabet size must be an integer in 2..20, got \"1\"", "100", "4", "1");
    assertSaxRejected("alphabet size must be an integer in 2..20, got \"21\"", "100", "4", "21");
  }

  @Test
  public void parsesAnyNumberAsAClusterThreshold() {
    assertArrayEquals(new double[] { 0.1, 0.5 },
        ParameterFields.parseClusterThresholds("0.1", "0.5"), 0.0);
    assertArrayEquals(new double[] { -0.1, 1.5 },
        ParameterFields.parseClusterThresholds("-0.1", "1.5"), 0.0);
    assertArrayEquals(new double[] { Double.NaN, -2.0 },
        ParameterFields.parseClusterThresholds("NaN", "-2"), 0.0);
  }

  @Test
  public void rejectsClusterThresholdsThatAreNotNumbers() {
    assertClusterRejected("length threshold must be a number, got \"x\"", "x", "0.5");
    assertClusterRejected("overlap threshold must be a number, got \"\"", "0.1", "");
    assertClusterRejected("overlap threshold must be a number, got \"0,5\"", "0.1", "0,5");
  }
}
