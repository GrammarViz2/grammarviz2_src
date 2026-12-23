package net.seninp.grammarviz.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.slf4j.Logger;
import net.seninp.util.SeriesReader;

/**
 * Checks that the CLIs make after parsing their options, and their reading of the input series.
 * A missing input or an output that cannot be written stops the run with one {@code Error:} line
 * before the data are read. The file checks and their messages are those of jMotif/GI's
 * CliChecks (rulings 39 and 75).
 */
public final class CliChecks {

  /** The number of skipped rows logged one by one. */
  static final int MAX_LOGGED_SKIPPED_ROWS = 10;

  /** The number of characters of a skipped token that are logged. */
  static final int MAX_LOGGED_TOKEN_LENGTH = 80;

  private CliChecks() {
  }

  /**
   * Checks that the input file exists, is not a directory and can be read.
   *
   * @param name the file name, as given on the command line.
   * @throws IOException if the file cannot be read; the message names it and says why.
   */
  public static void checkInput(String name) throws IOException {
    if (name.isEmpty()) {
      throw new IOException("cannot read input file: the name is empty");
    }
    Path path = Paths.get(name);
    String prefix = "cannot read input file " + name + ": ";
    if (!Files.exists(path)) {
      throw new IOException(prefix + "no such file");
    }
    if (Files.isDirectory(path)) {
      throw new IOException(prefix + "it is a directory");
    }
    if (!Files.isReadable(path)) {
      throw new IOException(prefix + "permission denied");
    }
  }

  /**
   * Checks that the output file can be written: it is a writable file, or it does not exist and
   * its directory exists and is writable. Nothing is created.
   *
   * @param name the file name, as given on the command line.
   * @throws IOException if the file cannot be written; the message names it and says why.
   */
  public static void checkOutput(String name) throws IOException {
    if (name.isEmpty()) {
      throw new IOException("cannot write output file: the name is empty");
    }
    Path path = Paths.get(name);
    String prefix = "cannot write output file " + name + ": ";
    if (Files.isDirectory(path)) {
      throw new IOException(prefix + "it is a directory");
    }
    if (Files.exists(path)) {
      if (!Files.isWritable(path)) {
        throw new IOException(prefix + "permission denied");
      }
      return;
    }
    Path dir = path.toAbsolutePath().getParent();
    if (null == dir || !Files.exists(dir)) {
      throw new IOException(prefix + "no such directory " + dir);
    }
    if (!Files.isDirectory(dir)) {
      throw new IOException(prefix + dir + " is not a directory");
    }
    if (!Files.isWritable(dir)) {
      throw new IOException(prefix + "permission denied");
    }
  }

  /**
   * Reads the series with {@link SeriesReader}: missing values are NaN, infinite values are
   * rejected, and each other row that is not a number is skipped. The first
   * {@value #MAX_LOGGED_SKIPPED_ROWS} skipped rows get one INFO line each, as jmotif-sax's
   * TSProcessor.readTS logged them, with the token passed through {@link #sanitizeToken(String)},
   * so a data file cannot send escape sequences to the terminal; one more line gives the count
   * when there are more.
   *
   * @param name the input file name.
   * @param logger the CLI's logger.
   * @return the series, NaN for each missing value.
   * @throws IOException if the file cannot be read.
   * @throws IllegalArgumentException if a value is infinite.
   */
  public static double[] readSeries(String name, Logger logger) throws IOException {
    SeriesReader.Result res = SeriesReader.read(Paths.get(name), 0);
    List<SeriesReader.SkippedRow> skipped = res.getSkipped();
    int logged = Math.min(skipped.size(), MAX_LOGGED_SKIPPED_ROWS);
    for (int i = 0; i < logged; i++) {
      SeriesReader.SkippedRow row = skipped.get(i);
      logger.info("Skipping the row " + row.getPosition() + " with value \""
          + sanitizeToken(row.getToken()) + "\"");
    }
    if (res.getSkippedCount() > logged) {
      logger.info("Skipped " + res.getSkippedCount() + " rows that are not numbers, the first "
          + logged + " listed above");
    }
    return res.getSeries();
  }

  /**
   * The token as it may be logged: each ISO control character (C0, DEL, C1) becomes {@code ?},
   * and a token longer than {@value #MAX_LOGGED_TOKEN_LENGTH} characters is cut there and ends
   * with {@code ...}.
   *
   * @param token a token from an input file.
   * @return the token to log.
   */
  static String sanitizeToken(String token) {
    int limit = Math.min(token.length(), MAX_LOGGED_TOKEN_LENGTH);
    StringBuilder sb = new StringBuilder(limit + 3);
    for (int i = 0; i < limit; i++) {
      char c = token.charAt(i);
      sb.append(Character.isISOControl(c) ? '?' : c);
    }
    if (token.length() > MAX_LOGGED_TOKEN_LENGTH) {
      sb.append("...");
    }
    return sb.toString();
  }

  /**
   * Rejects an empty series.
   *
   * @param series the series read.
   * @throws IllegalArgumentException if the series is empty.
   */
  public static void checkNotEmpty(double[] series) {
    if (series.length == 0) {
      throw new IllegalArgumentException("the series is empty");
    }
  }

}
