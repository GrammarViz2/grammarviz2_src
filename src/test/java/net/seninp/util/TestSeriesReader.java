package net.seninp.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * The reader the CLIs and the GUI share. Ruling 37 (2026-12-06): blank lines, nan, NaN and NA
 * are missing values that keep their position. Ruling 24 (2026-12-05): an infinite value is
 * rejected. jmotif-sax 2.0.3's TSProcessor.readTS, which the CLIs used, skipped the first and
 * kept the second.
 */
public class TestSeriesReader {

  private static final double NAN = Double.NaN;

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private Path file(String content) throws IOException {
    return Files.write(tmp.newFile().toPath(), content.getBytes(StandardCharsets.UTF_8));
  }

  private SeriesReader.Result read(String content, long limit) throws IOException {
    return SeriesReader.read(file(content), limit);
  }

  @Test
  public void missingValuesKeepTheirPositions() throws Exception {
    SeriesReader.Result r = read("1.5\nnan\nNaN\nNA\n\n   \n\t\n+NaN\n-NaN\n2.5\n", 0);
    assertArrayEquals(new double[] { 1.5, NAN, NAN, NAN, NAN, NAN, NAN, NAN, NAN, 2.5 },
        r.getSeries(), 0.0);
    assertEquals(0, r.getSkipped().size());
  }

  @Test
  public void numbersAreReadAsJavaReadsThem() throws Exception {
    SeriesReader.Result r = read("1\n-2.5e-3\n  3.25  extra columns\n.5\n1e-400\n", 0);
    assertArrayEquals(new double[] { 1, -2.5e-3, 3.25, 0.5, 0.0 }, r.getSeries(), 0.0);
  }

  @Test
  public void otherTextIsSkippedWithoutAPosition() throws Exception {
    SeriesReader.Result r = read("value\n1.0\nN/A\nna\nNAN\n2.0\n1.0,3.0\n", 0);
    assertArrayEquals(new double[] { 1, 2 }, r.getSeries(), 0.0);
    String[] tokens = { "value", "N/A", "na", "NAN", "1.0,3.0" };
    int[] positions = { 0, 1, 1, 1, 2 };
    assertEquals(tokens.length, r.getSkipped().size());
    for (int i = 0; i < tokens.length; i++) {
      assertEquals(tokens[i], r.getSkipped().get(i).getToken());
      assertEquals(tokens[i], positions[i], r.getSkipped().get(i).getPosition());
    }
  }

  @Test
  public void infiniteValuesAreRejectedWithTheirIndex() throws Exception {
    String[][] cases = { { "inf", "Inf" }, { "-inf", "-Inf" }, { "+inf", "Inf" },
        { "Inf", "Inf" }, { "-Inf", "-Inf" }, { "INF", "Inf" }, { "Infinity", "Inf" },
        { "-Infinity", "-Inf" }, { "+Infinity", "Inf" }, { "infinity", "Inf" },
        { "1e400", "Inf" }, { "-1e400", "-Inf" }, { "1.8e308", "Inf" } };
    for (String[] c : cases) {
      Path p = file("1.0\nNA\nheader\n" + c[0] + "\n2.0\n");
      IllegalArgumentException e = assertThrows(c[0], IllegalArgumentException.class,
          () -> SeriesReader.read(p, 0));
      // the header takes no position, the NA does
      assertEquals(c[0], "series must be finite, got " + c[1] + " at index 2", e.getMessage());
    }
  }

  @Test
  public void theLimitCountsValuesAndMissingValues() throws Exception {
    String content = "header\n1.0\n\n3.0\nInfinity\n";
    assertArrayEquals(new double[] { 1, NAN, 3 }, read(content, 3).getSeries(), 0.0);
    assertArrayEquals(new double[] { 1 }, read(content, 1).getSeries(), 0.0);
    assertThrows(IllegalArgumentException.class, () -> read(content, 0));
    assertThrows(IllegalArgumentException.class, () -> read(content, 4));
  }

  @Test
  public void emptyFileAndLineEndings() throws Exception {
    assertEquals(0, read("", 0).getSeries().length);
    // a final newline ends the last line; a CR LF file reads as an LF file
    assertArrayEquals(new double[] { 1, NAN, 3 }, read("1\r\n\r\n3\r\n", 0).getSeries(), 0.0);
    // a trailing blank line is a missing value at the end
    assertArrayEquals(new double[] { 1, 2, NAN }, read("1\n2\n\n", 0).getSeries(), 0.0);
  }

  @Test
  public void textThatIsNotUtf8IsAnError() throws Exception {
    Path p = Files.write(tmp.newFile().toPath(), new byte[] { '1', '\n', (byte) 0xE9, '\n' });
    IOException e = assertThrows(IOException.class, () -> SeriesReader.read(p, 0));
    assertEquals("cannot read input file " + p + ": it is not UTF-8 text", e.getMessage());
  }
}
