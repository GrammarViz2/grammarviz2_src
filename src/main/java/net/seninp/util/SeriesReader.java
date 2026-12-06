package net.seninp.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reads a time series from the first whitespace-separated column of a text file, one value per
 * line. The CLIs and the GUI loader all read through this class.
 *
 * <ul>
 * <li>A blank line and the tokens {@code nan}, {@code NaN} and {@code NA} are missing values:
 * they become NaN and keep their position, so the caller can impute them (rulings 1 and 37).
 * {@code +NaN} and {@code -NaN}, which Java's number parser reads, are NaN too.</li>
 * <li>An infinite value is rejected: the tokens {@code inf}, {@code Inf}, {@code Infinity} and
 * their signed and other-case forms, and a number too large for a double, such as {@code 1e400}
 * (ruling 24).</li>
 * <li>Any other first token that {@link Double#parseDouble(String)} does not read, such as a
 * header or a comma-separated row, is skipped: it takes no position, so later values move up by
 * one. The caller says how it reports the skipped rows.</li>
 * </ul>
 *
 * <p>
 * jmotif-sax's {@code TSProcessor.readTS}, which the CLIs used before, skipped blank lines and
 * {@code nan} and {@code NA} rows as text and kept infinite values.
 */
public final class SeriesReader {

  /** Infinity as text, in any case, with an optional sign: inf, -Inf, +Infinity, INF. */
  private static final Pattern INFINITY = Pattern.compile("[+-]?(?i:inf|infinity)");

  private SeriesReader() {
  }

  /** A row whose first token is not a value and that was skipped. */
  public static final class SkippedRow {
    private final int position;
    private final String token;

    SkippedRow(int position, String token) {
      this.position = position;
      this.token = token;
    }

    /**
     * The number of values read before this row, which is the position the row would have had.
     *
     * @return the position.
     */
    public int getPosition() {
      return position;
    }

    /**
     * The row's first whitespace-separated token.
     *
     * @return the token.
     */
    public String getToken() {
      return token;
    }
  }

  /** The values read and the rows skipped. */
  public static final class Result {
    private final double[] series;
    private final List<SkippedRow> skipped;

    Result(double[] series, List<SkippedRow> skipped) {
      this.series = series;
      this.skipped = skipped;
    }

    /**
     * The values, NaN for each missing value.
     *
     * @return the series; empty if the file has no value.
     */
    public double[] getSeries() {
      return series;
    }

    /**
     * The skipped rows, in file order.
     *
     * @return the skipped rows.
     */
    public List<SkippedRow> getSkipped() {
      return skipped;
    }
  }

  /**
   * The message for an infinite value, the same as jmotif-sax 2.1.0's.
   *
   * @param value the infinite value.
   * @param index its 0-based position in the series.
   * @return the message.
   */
  public static String infiniteValueMessage(double value, int index) {
    return "series must be finite, got " + (value > 0 ? "Inf" : "-Inf") + " at index " + index;
  }

  /**
   * Reads the series.
   *
   * @param path the file, read as UTF-8.
   * @param limit the number of values to read, 0 or less for all; skipped rows do not count, and
   *     missing values do.
   * @return the values and the skipped rows.
   * @throws IOException if the file cannot be read or is not UTF-8 text.
   * @throws IllegalArgumentException if a value read is infinite; the message names its position.
   */
  public static Result read(Path path, long limit) throws IOException {
    List<Double> values = new ArrayList<Double>();
    List<SkippedRow> skipped = new ArrayList<SkippedRow>();
    try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
      String line;
      while ((line = reader.readLine()) != null) {
        String token = line.trim().split("\\s+")[0];
        double value;
        if (token.isEmpty() || "nan".equals(token) || "NaN".equals(token)
            || "NA".equals(token)) {
          value = Double.NaN;
        }
        else if (INFINITY.matcher(token).matches()) {
          value = token.startsWith("-") ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
        }
        else {
          try {
            value = Double.parseDouble(token);
          }
          catch (NumberFormatException e) {
            skipped.add(new SkippedRow(values.size(), token));
            continue;
          }
        }
        if (Double.isInfinite(value)) {
          throw new IllegalArgumentException(infiniteValueMessage(value, values.size()));
        }
        values.add(value);
        if (limit > 0 && values.size() >= limit) {
          break;
        }
      }
    }
    catch (CharacterCodingException e) {
      // its own message is "Input length = 1"
      throw new IOException("cannot read input file " + path + ": it is not UTF-8 text", e);
    }
    double[] series = new double[values.size()];
    for (int i = 0; i < series.length; i++) {
      series[i] = values.get(i);
    }
    return new Result(series, skipped);
  }
}
