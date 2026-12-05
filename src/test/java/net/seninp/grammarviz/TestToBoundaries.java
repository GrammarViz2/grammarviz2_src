package net.seninp.grammarviz;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

/**
 * Regression tests for {@link GrammarVizAnomaly#toBoundaries(String)} grid parsing:
 * it must parse exactly nine whitespace-separated integers and fail with a clear
 * message on malformed input rather than an opaque {@code NumberFormatException} /
 * {@code ArrayIndexOutOfBoundsException}.
 */
public class TestToBoundaries {

  @Test
  public void parsesNineIntegers() {
    assertArrayEquals(new int[] {10, 100, 10, 10, 50, 10, 2, 12, 2},
        GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 12 2"));
  }

  @Test
  public void collapsesExtraWhitespace() {
    // the window starts at 2: a window minimum below 2 is rejected
    assertArrayEquals(new int[] {2, 3, 3, 4, 5, 6, 7, 8, 9},
        GrammarVizAnomaly.toBoundaries("  2   3 3\t4 5 6 7 8 9 "));
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsTooFew() {
    GrammarVizAnomaly.toBoundaries("1 2 3");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsTooMany() {
    GrammarVizAnomaly.toBoundaries("1 2 3 4 5 6 7 8 9 10");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNonInteger() {
    GrammarVizAnomaly.toBoundaries("1 2 3 4 5 6 7 8 x");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNull() {
    GrammarVizAnomaly.toBoundaries(null);
  }

  // GV-2: a step of 0 or less made the RRASAMPLED and EXPERIMENT grid loops endless

  @Test(expected = IllegalArgumentException.class)
  public void rejectsZeroWindowStep() {
    GrammarVizAnomaly.toBoundaries("10 100 0 10 50 10 2 12 2");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsZeroPaaStep() {
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 0 2 12 2");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeAlphabetStep() {
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 12 -2");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsMinimumAboveMaximum() {
    GrammarVizAnomaly.toBoundaries("100 10 10 10 50 10 2 12 2");
  }

  // GV-2: an alphabet size outside 2..20 made rp.sample throw and abort the whole run

  @Test(expected = IllegalArgumentException.class)
  public void rejectsAlphabetBelowTwo() {
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 1 12 2");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsAlphabetAboveTwenty() {
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 30 2");
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsAlphabetTwentyOne() {
    // the maximum is exclusive, so 2 22 1 visits 21
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 22 1");
  }

  @Test
  public void acceptsAlphabetsUpToTwenty() {
    // the maximum is exclusive, so 2 21 1 visits 2..20 and 2 23 3 visits 2..20 too
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 21 1");
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 23 3");
  }

  private static void assertRejected(String message, String grid) {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.toBoundaries(grid));
    assertEquals(message + ": \"" + grid + "\"", e.getMessage());
  }

  // GV-2: a range with min = max visits no point (the maxima are exclusive); RRASAMPLED and
  // EXPERIMENT logged "no valid parameter samples" and exited 0

  @Test
  public void rejectsEmptyRanges() {
    String empty = " equals its maximum, which is exclusive, so the grid is empty";
    assertRejected("the window minimum 100" + empty, "100 100 10 4 6 1 3 5 1");
    assertRejected("the PAA minimum 4" + empty, "100 120 10 4 4 1 3 5 1");
    assertRejected("the alphabet minimum 3" + empty, "100 120 10 4 6 1 3 3 1");
  }

  // GV-2: a PAA minimum of 0 ended in ArrayIndexOutOfBoundsException; window and PAA minima
  // below 2 and 1, negative ones included, were accepted

  @Test
  public void rejectsWindowMinimumBelowTwo() {
    assertRejected("the window minimum must be at least 2, got 1", "1 20 10 2 4 1 3 5 1");
    assertRejected("the window minimum must be at least 2, got 0", "0 20 10 2 4 1 3 5 1");
    assertRejected("the window minimum must be at least 2, got -10", "-10 20 10 2 4 1 3 5 1");
  }

  @Test
  public void rejectsPaaMinimumBelowOne() {
    assertRejected("the PAA minimum must be at least 1, got 0", "100 120 10 0 2 1 3 5 1");
    assertRejected("the PAA minimum must be at least 1, got -2", "100 120 10 -2 2 1 3 5 1");
  }

  @Test
  public void checksInGisOrderWhenAGridHasTwoFaults() {
    // jMotif/GI's GridBoundariesValidator checks each field's lowest minimum before its order
    assertRejected("the window minimum must be at least 2, got 0", "0 0 10 4 6 1 3 5 1");
    assertRejected("the window minimum must be at least 2, got -5", "-5 -20 10 4 6 1 3 5 1");
    assertRejected("the window minimum must be at least 2, got 1", "1 130 10 5 3 1 3 5 1");
    assertRejected("the window minimum must be at least 2, got 1", "1 1 10 4 6 1 3 5 1");
    assertRejected("the PAA minimum must be at least 1, got 0", "100 120 10 0 0 1 3 5 1");
    assertRejected("the PAA minimum must be at least 1, got -1", "100 120 10 -1 -1 1 3 5 1");
  }

  @Test
  public void rejectsNegativeAlphabetMinimum() {
    assertRejected("the grid visits alphabet sizes -3..3, outside 2..20, the range"
        + " NormalAlphabet supports", "100 120 10 4 6 1 -3 5 3");
  }

  @Test
  public void acceptsTheSmallestMinima() {
    assertArrayEquals(new int[] { 2, 3, 1, 1, 2, 1, 2, 3, 1 },
        GrammarVizAnomaly.toBoundaries("2 3 1 1 2 1 2 3 1"));
  }

  // GV-2: windows longer than the series, or than the --subsample part, ended in SAXException;
  // --subsample keeping 0 points too

  @Test
  public void rejectsGridWindowsLongerThanTheSeries() {
    int[] grid = GrammarVizAnomaly.toBoundaries("3000 3011 10 4 6 1 3 5 1");
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(grid, 2299, Double.NaN));
    assertEquals("the grid visits window sizes up to 3010, which exceeds the series length 2299",
        e.getMessage());
    // the last window visited counts, not the exclusive maximum
    GrammarVizAnomaly.checkGridFitsSeries(GrammarVizAnomaly.toBoundaries(
        "2280 2310 20 4 6 1 3 5 1"), 2300, Double.NaN);
    e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(
            GrammarVizAnomaly.toBoundaries("1100 1200 100 4 6 1 3 5 1"), 2299, 0.25));
    assertEquals("the grid visits window sizes up to 1100, which exceeds the 575 points"
        + " --subsample 0.25 keeps of 2299", e.getMessage());
    GrammarVizAnomaly.checkGridFitsSeries(
        GrammarVizAnomaly.toBoundaries("500 600 100 4 6 1 3 5 1"), 2299, 0.25);
    e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(
            GrammarVizAnomaly.toBoundaries("100 120 10 4 6 1 3 5 1"), 2299, 4e-4));
    assertEquals("the grid visits window sizes up to 110, which exceeds the 1 point"
        + " --subsample 4.0E-4 keeps of 2299", e.getMessage());
  }

  @Test
  public void comparesTheLargestGridWindowWithTheSeries() {
    // the smallest window, 2200, fits; 2300 does not, and on its own it aborted the whole run
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(
            GrammarVizAnomaly.toBoundaries("2200 2400 100 4 6 1 3 5 1"), 2299, Double.NaN));
    assertEquals("the grid visits window sizes up to 2300, which exceeds the series length 2299",
        e.getMessage());
  }

  @Test
  public void rejectsSubsampleKeepingNoPoints() {
    int[] grid = GrammarVizAnomaly.toBoundaries("100 120 10 4 6 1 3 5 1");
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(grid, 2299, 1e-9));
    assertEquals("--subsample 1.0E-9 keeps 0 of the 2299 points", e.getMessage());
  }

  @Test
  public void rejectsAWindowLongerThanTheSeries() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkWindowFitsSeries(2300, 2299));
    assertEquals("the window size 2300 exceeds the series length 2299", e.getMessage());
    GrammarVizAnomaly.checkWindowFitsSeries(2299, 2299);
  }
}
