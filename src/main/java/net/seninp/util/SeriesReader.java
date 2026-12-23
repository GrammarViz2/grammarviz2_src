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
 * one. So is a first token longer than {@value #MAX_TOKEN_LENGTH} characters. The result keeps
 * the first {@value #MAX_SKIPPED_SAMPLE} skipped rows and counts them all; the caller says how it
 * reports them.</li>
 * <li>A UTF-8 byte-order mark at the start of the file is dropped.</li>
 * </ul>
 *
 * <p>
 * Only the first token of a line is kept in memory, so a long line of many columns does not
 * exhaust the heap.
 *
 * <p>
 * jmotif-sax's {@code TSProcessor.readTS}, which the CLIs used before, skipped blank lines and
 * {@code nan} and {@code NA} rows as text and kept infinite values.
 */
public final class SeriesReader {

  /** Infinity as text, in any case, with an optional sign: inf, -Inf, +Infinity, INF. */
  private static final Pattern INFINITY = Pattern.compile("[+-]?(?i:inf|infinity)");

  /** The number of skipped rows {@link Result#getSkipped()} keeps. */
  static final int MAX_SKIPPED_SAMPLE = 100;

  /** The longest first token read; a longer one is skipped, and only this much of it is kept. */
  static final int MAX_TOKEN_LENGTH = 4096;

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
    private final int skippedCount;

    Result(double[] series, List<SkippedRow> skipped, int skippedCount) {
      this.series = series;
      this.skipped = skipped;
      this.skippedCount = skippedCount;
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
     * The first {@value SeriesReader#MAX_SKIPPED_SAMPLE} skipped rows, in file order;
     * {@link #getSkippedCount()} counts them all.
     *
     * @return the skipped rows kept.
     */
    public List<SkippedRow> getSkipped() {
      return skipped;
    }

    /**
     * The number of skipped rows, including those {@link #getSkipped()} does not keep.
     *
     * @return the number of skipped rows.
     */
    public int getSkippedCount() {
      return skippedCount;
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
    int skippedCount = 0;
    try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
      // a UTF-8 byte-order mark at the start of the file is dropped
      reader.mark(1);
      if ('\uFEFF' != reader.read()) {
        reader.reset();
      }
      StringBuilder buf = new StringBuilder(64);
      String token;
      while ((token = readFirstToken(reader, buf)) != null) {
        double value = Double.NaN;
        boolean isValue = true;
        if (token.length() > MAX_TOKEN_LENGTH) {
          // too long to be read as a number: skipped, with its first characters
          token = token.substring(0, MAX_TOKEN_LENGTH);
          isValue = false;
        }
        else if (token.isEmpty() || "nan".equals(token) || "NaN".equals(token)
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
            isValue = false;
          }
        }
        if (!isValue) {
          if (skipped.size() < MAX_SKIPPED_SAMPLE) {
            skipped.add(new SkippedRow(values.size(), token));
          }
          skippedCount++;
          continue;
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
    return new Result(series, skipped, skippedCount);
  }

  /**
   * Reads one line and returns its first token, the same as {@code line.trim().split("\\s+")[0]}
   * on the line {@link BufferedReader#readLine()} returns, without keeping the rest of the line: a
   * line of many columns takes no more memory than its first token. A token longer than
   * {@link #MAX_TOKEN_LENGTH} is cut after one more character, so the caller can tell.
   *
   * @param reader the file.
   * @param buf a buffer for the token.
   * @return the token, empty for a blank line, or null at the end of the file.
   * @throws IOException if the file cannot be read.
   */
  private static String readFirstToken(BufferedReader reader, StringBuilder buf)
      throws IOException {
    int ch = reader.read();
    if (-1 == ch) {
      return null;
    }
    // leading characters up to ' ', which String.trim() drops
    while (ch <= ' ' && !isLineEnd(ch)) {
      ch = reader.read();
    }
    // the token runs to the first whitespace of the regex \s or the end of the line; length
    // counts all of it, and trimmed counts it up to its last character above ' '
    buf.setLength(0);
    int length = 0;
    int trimmed = 0;
    while (!isLineEnd(ch) && !isSplitSpace(ch)) {
      if (buf.length() <= MAX_TOKEN_LENGTH) {
        buf.append((char) ch);
      }
      length++;
      if (ch > ' ') {
        trimmed = length;
      }
      ch = reader.read();
    }
    // the rest of the line, read and dropped; String.trim() also drops the token's trailing
    // characters up to ' ' when nothing but such characters follows it
    boolean blankRest = true;
    while (!isLineEnd(ch)) {
      blankRest &= ch <= ' ';
      ch = reader.read();
    }
    if ('\r' == ch) {
      reader.mark(1);
      if ('\n' != reader.read()) {
        reader.reset();
      }
    }
    return buf.substring(0, Math.min(blankRest ? trimmed : length, buf.length()));
  }

  /** The end of a line as {@link BufferedReader#readLine()} sees it, or of the file. */
  private static boolean isLineEnd(int ch) {
    return -1 == ch || '\n' == ch || '\r' == ch;
  }

  /** The characters of the regex {@code \s} other than the line ends. */
  private static boolean isSplitSpace(int ch) {
    return ' ' == ch || '\t' == ch || '\u000B' == ch || '\f' == ch;
  }
}
