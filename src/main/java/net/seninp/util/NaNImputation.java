package net.seninp.util;

/**
 * Replaces NaN values in a time series by linear interpolation, the rule GrammarViz, jmotif-sax,
 * jmotif-R and saxpy share.
 *
 * <p>
 * A local copy of {@code net.seninp.jmotif.sax.TSProcessor.interpolateNaN} (jMotif/SAX#52), which
 * jmotif-sax 2.1.0, the version GrammarViz pins, has: the two give the same values and the same
 * messages. Calling the library instead needs a test that the messages stay the same.
 */
public final class NaNImputation {

  private NaNImputation() {
  }

  /**
   * Returns a copy of the series with every NaN replaced. A run of NaN between the valid values at
   * {@code i0} and {@code i1} gets {@code x0 + (x1 - x0) * (double) (k - i0) / (double) (i1 - i0)}
   * at each {@code k} in the run, evaluated in that order in double precision. NaN before the
   * first valid value take that value, and NaN after the last valid value take that one.
   * Infinite values are rejected first (ruling 32), and a filled value that overflows to an
   * infinity is rejected with the same message, naming the filled position (ruling 49): for
   * {@code {1.7e308, NaN, -1.7e308}}, {@code series must be finite, got -Inf at index 1}. This is
   * jmotif-sax 2.1.0's behaviour.
   *
   * @param series the series; it is not modified.
   * @return a new array with every NaN replaced; a copy of the series if it has none, an empty
   *     array for an empty series.
   * @throws IllegalArgumentException if every value of a non-empty series is NaN, or a value is
   *     infinite or a filled value overflows.
   */
  public static double[] interpolateNaN(double[] series) {
    for (int i = 0; i < series.length; i++) {
      if (Double.isInfinite(series[i])) {
        throw new IllegalArgumentException(SeriesReader.infiniteValueMessage(series[i], i));
      }
    }
    double[] res = series.clone();
    int n = res.length;
    int first = 0;
    while (first < n && Double.isNaN(res[first])) {
      first++;
    }
    if (first == n) {
      if (n > 0) {
        throw new IllegalArgumentException(
            "unable to impute NaN: all " + n + " values of the series are NaN");
      }
      return res;
    }
    for (int k = 0; k < first; k++) {
      res[k] = res[first];
    }
    int i0 = first; // the last valid value seen
    for (int i1 = first + 1; i1 < n; i1++) {
      if (!Double.isNaN(res[i1])) {
        double x0 = res[i0];
        double x1 = res[i1];
        for (int k = i0 + 1; k < i1; k++) {
          res[k] = x0 + (x1 - x0) * (double) (k - i0) / (double) (i1 - i0);
          // finite neighbours can still overflow: x1 - x0 for 1.7e308 and -1.7e308
          if (Double.isInfinite(res[k])) {
            throw new IllegalArgumentException(SeriesReader.infiniteValueMessage(res[k], k));
          }
        }
        i0 = i1;
      }
    }
    for (int k = i0 + 1; k < n; k++) {
      res[k] = res[i0];
    }
    return res;
  }

  /**
   * Counts the NaN values of a series.
   *
   * @param series the series.
   * @return the number of NaN values.
   */
  public static int countNaN(double[] series) {
    int count = 0;
    for (double v : series) {
      if (Double.isNaN(v)) {
        count++;
      }
    }
    return count;
  }
}
