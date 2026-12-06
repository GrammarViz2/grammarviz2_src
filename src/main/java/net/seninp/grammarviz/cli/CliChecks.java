package net.seninp.grammarviz.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.slf4j.Logger;
import net.seninp.util.SeriesReader;

/**
 * Checks that the CLIs make after parsing their options, and their reading of the input series.
 * A missing input or an output that cannot be written stops the run with one {@code Error:} line
 * before the data are read. The file checks and their messages are those of jMotif/GI's
 * CliChecks (rulings 39 and 75).
 */
public final class CliChecks {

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
   * rejected, and each other row that is not a number is skipped with one INFO line, as
   * jmotif-sax's TSProcessor.readTS logged it.
   *
   * @param name the input file name.
   * @param logger the CLI's logger.
   * @return the series, NaN for each missing value.
   * @throws IOException if the file cannot be read.
   * @throws IllegalArgumentException if a value is infinite.
   */
  public static double[] readSeries(String name, Logger logger) throws IOException {
    SeriesReader.Result res = SeriesReader.read(Paths.get(name), 0);
    for (SeriesReader.SkippedRow row : res.getSkipped()) {
      logger.info("Skipping the row " + row.getPosition() + " with value \"" + row.getToken()
          + "\"");
    }
    return res.getSeries();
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
