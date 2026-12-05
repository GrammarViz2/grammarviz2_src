package net.seninp.grammarviz.view;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import org.junit.Test;

/**
 * GV-17: the main window's SAX fields and the cluster dialog's thresholds are checked before
 * use. Before, the view ran Integer.valueOf and Double.parseDouble on the text: a bad value
 * ended the action with a NumberFormatException on the event thread, after the fields read
 * before it had already been written into the session. Ruling 5 (2026-12-05) sets the SAX ranges:
 * a window of at least 2, a PAA size of at least 1, an alphabet size in 2..20, and with a sliding
 * window a PAA size no larger than the window. Before, window 1, PAA 0 and a PAA larger than the
 * window were accepted. The view, which needs a display, shows the message and keeps the
 * session's settings; this tests the parsing it calls.
 */
public class TestParameterFields {

  private static void assertSaxRejected(String message, String w, String p, String a,
      boolean sliding) {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> ParameterFields.parseSaxParameters(w, p, a, sliding));
    assertEquals(message, e.getMessage());
  }

  private static void assertSaxRejected(String message, String w, String p, String a) {
    assertSaxRejected(message, w, p, a, true);
    assertSaxRejected(message, w, p, a, false);
  }

  private static void assertClusterRejected(String message, String length, String overlap) {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> ParameterFields.parseClusterThresholds(length, overlap));
    assertEquals(message, e.getMessage());
  }

  @Test
  public void parsesValidSaxFields() {
    assertArrayEquals(new int[] { 170, 4, 4 },
        ParameterFields.parseSaxParameters("170", "4", "4", true));
    assertArrayEquals(new int[] { 2, 1, 20 },
        ParameterFields.parseSaxParameters(" 2", "1 ", "20", true));
    assertArrayEquals(new int[] { 2, 2, 2 }, ParameterFields.parseSaxParameters("2", "2", "2",
        true));
  }

  @Test
  public void rejectsBadSaxFields() {
    assertSaxRejected("window size must be an integer >= 2, got \"abc\"", "abc", "4", "4");
    assertSaxRejected("window size must be an integer >= 2, got \"\"", "", "4", "4");
    assertSaxRejected("window size must be an integer >= 2, got \"0\"", "0", "4", "4");
    assertSaxRejected("window size must be an integer >= 2, got \"-1\"", "-1", "4", "4");
    assertSaxRejected("PAA size must be an integer >= 1, got \"-1\"", "100", "-1", "4");
    assertSaxRejected("PAA size must be an integer >= 1, got \"4.5\"", "100", "4.5", "4");
    assertSaxRejected("alphabet size must be an integer in 2..20, got \"1\"", "100", "4", "1");
    assertSaxRejected("alphabet size must be an integer in 2..20, got \"21\"", "100", "4", "21");
  }

  @Test
  public void rejectsTheValuesRuling5Refuses() {
    // accepted before ruling 5
    assertSaxRejected("window size must be an integer >= 2, got \"1\"", "1", "1", "4");
    assertSaxRejected("PAA size must be an integer >= 1, got \"0\"", "100", "0", "4");
    assertSaxRejected("PAA size must not exceed the window size 10, got \"11\"", "10", "11", "4",
        true);
  }

  @Test
  public void chunkingTakesAPaaLargerThanTheWindow() {
    // without a sliding window the PAA field is the number of segments of the whole series
    assertArrayEquals(new int[] { 10, 11, 4 },
        ParameterFields.parseSaxParameters("10", "11", "4", false));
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
