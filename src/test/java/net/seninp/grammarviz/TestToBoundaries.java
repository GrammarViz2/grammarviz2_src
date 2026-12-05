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
    // the window starts at 4: a window minimum below 2, or below the PAA minimum, is rejected
    assertArrayEquals(new int[] {4, 5, 3, 4, 5, 6, 7, 8, 9},
        GrammarVizAnomaly.toBoundaries("  4   5 3\t4 5 6 7 8 9 "));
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

  @Test
  public void rejectsAlphabetTwentyOne() {
    // ruling 18: the maximum is inclusive, so 2 21 1 visits 21 (before, it visited 2..20)
    assertRejected("the grid visits alphabet sizes 2..21, outside 2..20, the range"
        + " NormalAlphabet supports", "10 100 10 10 50 10 2 21 1");
    assertRejected("the grid visits alphabet sizes 2..23, outside 2..20, the range"
        + " NormalAlphabet supports", "10 100 10 10 50 10 2 23 3");
  }

  @Test
  public void acceptsAlphabetsUpToTwenty() {
    // 2 20 1 visits 2..20, and 2 22 3 visits 2, 5, ..., 20
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 20 1");
    GrammarVizAnomaly.toBoundaries("10 100 10 10 50 10 2 22 3");
  }

  private static void assertRejected(String message, String grid) {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.toBoundaries(grid));
    assertEquals(message + ": \"" + grid + "\"", e.getMessage());
  }

  // ruling 18: the maxima are inclusive, so a range with min = max is one value; before, it
  // was rejected as an empty grid (GV-2)

  @Test
  public void acceptsOneValueRanges() {
    assertArrayEquals(new int[] { 100, 100, 10, 4, 6, 1, 3, 5, 1 },
        GrammarVizAnomaly.toBoundaries("100 100 10 4 6 1 3 5 1"));
    GrammarVizAnomaly.toBoundaries("100 120 10 4 4 1 3 5 1");
    GrammarVizAnomaly.toBoundaries("100 120 10 4 6 1 3 3 1");
    GrammarVizAnomaly.toBoundaries("100 100 10 4 4 1 4 4 1");
  }

  @Test
  public void lastVisitedCountsTheMaximum() {
    assertEquals(20, GrammarVizAnomaly.lastVisited(10, 20, 10));
    assertEquals(90, GrammarVizAnomaly.lastVisited(10, 95, 20));
    assertEquals(100, GrammarVizAnomaly.lastVisited(100, 100, 10));
    assertEquals(2147483640, GrammarVizAnomaly.lastVisited(10, Integer.MAX_VALUE, 10));
    // with a negative minimum, max - min exceeds Integer.MAX_VALUE; at step 1 int arithmetic
    // wraps back to the right answer, so only step 3 checks the long arithmetic (int gives
    // 2147483647). toBoundaries rejects such a minimum before it calls lastVisited.
    assertEquals(Integer.MAX_VALUE, GrammarVizAnomaly.lastVisited(-3, Integer.MAX_VALUE, 1));
    assertEquals(2147483646, GrammarVizAnomaly.lastVisited(-3, Integer.MAX_VALUE, 3));
  }

  // ruling 6: a grid in which every PAA size exceeds every window size samples no point; before,
  // RRASAMPLED and EXPERIMENT read the data and logged "no valid parameter samples" (exit 0)

  @Test
  public void rejectsAPaaMinimumAboveEveryWindow() {
    assertRejected("the PAA minimum 30 exceeds the largest window size 20, so the grid samples"
        + " no point", "10 20 10 30 40 10 2 5 1");
    assertRejected("the PAA minimum 21 exceeds the largest window size 20, so the grid samples"
        + " no point", "10 25 10 21 40 1 2 5 1");
    assertRejected("the PAA minimum 2400 exceeds the largest window size 2310, so the grid"
        + " samples no point", "2300 2310 10 2400 2410 10 3 5 1");
    // a PAA minimum equal to the largest window samples that one window
    GrammarVizAnomaly.toBoundaries("10 20 10 20 40 10 2 5 1");
  }

  @Test
  public void checksThePaaAgainstTheWindowsLast() {
    // the alphabet range is checked first, as in jMotif/GI's GridBoundariesValidator
    assertRejected("the grid visits alphabet sizes 2..21, outside 2..20, the range"
        + " NormalAlphabet supports", "10 20 10 30 40 10 2 21 1");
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
    // the last window visited counts, not the maximum
    GrammarVizAnomaly.checkGridFitsSeries(GrammarVizAnomaly.toBoundaries(
        "2280 2310 20 4 6 1 3 5 1"), 2300, Double.NaN);
    // ruling 18: the maximum is visited when a step reaches it (before: up to 1100)
    e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(
            GrammarVizAnomaly.toBoundaries("1100 1200 100 4 6 1 3 5 1"), 2299, 0.25));
    assertEquals("the grid visits window sizes up to 1200, which exceeds the 575 points"
        + " --subsample 0.25 keeps of 2299", e.getMessage());
    // ruling 7, with ruling 18: window 600 no longer fits the 575 points (before, accepted)
    e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(
            GrammarVizAnomaly.toBoundaries("500 600 100 4 6 1 3 5 1"), 2299, 0.25));
    assertEquals("the grid visits window sizes up to 600, which exceeds the 575 points"
        + " --subsample 0.25 keeps of 2299", e.getMessage());
    GrammarVizAnomaly.checkGridFitsSeries(
        GrammarVizAnomaly.toBoundaries("475 575 100 4 6 1 3 5 1"), 2299, 0.25);
    e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(
            GrammarVizAnomaly.toBoundaries("100 120 10 4 6 1 3 5 1"), 2299, 4e-4));
    assertEquals("the grid visits window sizes up to 120, which exceeds the 1 point"
        + " --subsample 4.0E-4 keeps of 2299", e.getMessage());
  }

  @Test
  public void comparesTheLargestGridWindowWithTheSeries() {
    // the smallest window, 2200, fits; 2300 and 2400 do not, and on its own each aborted the run
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkGridFitsSeries(
            GrammarVizAnomaly.toBoundaries("2200 2400 100 4 6 1 3 5 1"), 2299, Double.NaN));
    assertEquals("the grid visits window sizes up to 2400, which exceeds the series length 2299",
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
  public void rejectsAnEmptySeries() {
    // before, "--subsample NaN keeps 0 of the 0 points" without --subsample
    int[] grid = GrammarVizAnomaly.toBoundaries("100 120 10 4 6 1 3 5 1");
    for (double fraction : new double[] { Double.NaN, 0.5, 1e-9 }) {
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> GrammarVizAnomaly.checkGridFitsSeries(grid, 0, fraction));
      assertEquals("the series is empty", e.getMessage());
    }
  }

  @Test
  public void rejectsAWindowLongerThanTheSeries() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> GrammarVizAnomaly.checkWindowFitsSeries(2300, 2299));
    assertEquals("the window size 2300 exceeds the series length 2299", e.getMessage());
    GrammarVizAnomaly.checkWindowFitsSeries(2299, 2299);
  }
}
