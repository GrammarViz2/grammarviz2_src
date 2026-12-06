package net.seninp.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertThrows;
import org.junit.Test;

/**
 * Ruling 1 (2026-12-05): NaN values are replaced by linear interpolation, with the expression
 * jmotif-sax, jmotif-R and saxpy use, so the four agree bit for bit. The expected values are
 * compared with a delta of 0.
 */
public class TestNaNImputation {

  private static final double NAN = Double.NaN;

  @Test
  public void interiorRunsMatchTheSharedBits() {
    assertArrayEquals(new double[] { 1.36, 0.3480000000000001, -0.6639999999999999,
        -1.6760000000000004, -2.6879999999999997, -3.7 },
        NaNImputation.interpolateNaN(new double[] { 1.36, NAN, NAN, NAN, NAN, -3.7 }), 0.0);
    assertArrayEquals(new double[] { 16.64, 10.746666666666666, 4.8533333333333335, -1.04 },
        NaNImputation.interpolateNaN(new double[] { 16.64, NAN, NAN, -1.04 }), 0.0);
  }

  @Test
  public void leadingAndTrailingRunsTakeTheNearestValue() {
    assertArrayEquals(new double[] { 2.5, 2.5, 2.5, 3.0, 4.0, 4.0 },
        NaNImputation.interpolateNaN(new double[] { NAN, NAN, 2.5, 3.0, 4.0, NAN }), 0.0);
    assertArrayEquals(new double[] { 7.0, 7.0, 7.0 },
        NaNImputation.interpolateNaN(new double[] { NAN, 7.0, NAN }), 0.0);
    assertArrayEquals(new double[] { -1.0 }, NaNImputation.interpolateNaN(new double[] { -1.0 }),
        0.0);
  }

  @Test
  public void severalRunsAreFilledBetweenTheirOwnNeighbours() {
    assertArrayEquals(new double[] { 0.0, 1.0, 2.0, 2.5, 3.0, 3.5, 4.0 },
        NaNImputation.interpolateNaN(new double[] { 0.0, NAN, 2.0, NAN, NAN, NAN, 4.0 }), 0.0);
  }

  @Test
  public void theInputIsNotModified() {
    double[] in = { 1.0, NAN, 3.0 };
    double[] out = NaNImputation.interpolateNaN(in);
    assertArrayEquals(new double[] { 1.0, 2.0, 3.0 }, out, 0.0);
    assertEquals(NAN, in[1], 0.0);
    double[] clean = { 1.0, 2.0 };
    assertNotSame(clean, NaNImputation.interpolateNaN(clean));
  }

  @Test
  public void infinitiesAreRejected() {
    // ruling 32; before, they were kept and a NaN next to one copied it
    double inf = Double.POSITIVE_INFINITY;
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> NaNImputation.interpolateNaN(new double[] { 2.0, 1.0, NAN, 3.0, -inf }));
    assertEquals("series must be finite, got -Inf at index 4", e.getMessage());
    e = assertThrows(IllegalArgumentException.class,
        () -> NaNImputation.interpolateNaN(new double[] { NAN, inf, 1.0 }));
    assertEquals("series must be finite, got Inf at index 1", e.getMessage());
  }

  @Test
  public void aFilledValueThatOverflowsIsRejected() {
    // ruling 49: 1.7e308 - -1.7e308 overflows; before, the gap was filled with -Infinity
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> NaNImputation.interpolateNaN(new double[] { 1.7e308, NAN, -1.7e308 }));
    assertEquals("series must be finite, got -Inf at index 1", e.getMessage());
    e = assertThrows(IllegalArgumentException.class,
        () -> NaNImputation.interpolateNaN(new double[] { 5.0, -1.7e308, NAN, NAN, 1.7e308 }));
    assertEquals("series must be finite, got Inf at index 2", e.getMessage());
    // large finite neighbours that do not overflow keep their bits
    assertArrayEquals(new double[] { 1.7e308, 1.7e308, 1.7e308 },
        NaNImputation.interpolateNaN(new double[] { 1.7e308, NAN, 1.7e308 }), 0.0);
  }

  @Test
  public void aSeriesOfNaNOnlyIsAnError() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> NaNImputation.interpolateNaN(new double[] { NAN, NAN, NAN }));
    assertEquals("unable to impute NaN: all 3 values of the series are NaN", e.getMessage());
    assertEquals(0, NaNImputation.interpolateNaN(new double[0]).length);
  }

  @Test
  public void countsNaN() {
    assertEquals(2, NaNImputation.countNaN(new double[] { NAN, 1.0, NAN, Double.NEGATIVE_INFINITY }));
    assertEquals(0, NaNImputation.countNaN(new double[0]));
  }
}
