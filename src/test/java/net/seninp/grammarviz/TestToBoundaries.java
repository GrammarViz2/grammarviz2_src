package net.seninp.grammarviz;

import static org.junit.Assert.assertArrayEquals;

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
    assertArrayEquals(new int[] {1, 2, 3, 4, 5, 6, 7, 8, 9},
        GrammarVizAnomaly.toBoundaries("  1   2 3\t4 5 6 7 8 9 "));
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
}
