package net.seninp.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Assume;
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

  @Test
  public void utf8BomDoesNotDropFirstValue() throws Exception {
    SeriesReader.Result r = read("\uFEFF1.0\n2.0\n3.0\n", 0);
    assertArrayEquals(new double[] { 1.0, 2.0, 3.0 }, r.getSeries(), 0.0);
    assertEquals(0, r.getSkipped().size());
    // the mark is dropped before the line is trimmed
    assertArrayEquals(new double[] { 1.0 }, read("\uFEFF  1.0\n", 0).getSeries(), 0.0);
    // only at the start of the file: a later one is part of the token
    r = read("1.0\n\uFEFF2.0\n", 0);
    assertArrayEquals(new double[] { 1.0 }, r.getSeries(), 0.0);
    assertEquals("\uFEFF2.0", r.getSkipped().get(0).getToken());
  }

  /** A file holding only a byte-order mark is empty, as an empty file is. */
  @Test
  public void aFileOfOnlyABomIsEmpty() throws Exception {
    SeriesReader.Result r = read("\uFEFF", 0);
    assertEquals(0, r.getSeries().length);
    assertEquals(0, r.getSkippedCount());
  }

  /** Columns split at \t, VT and FF; trailing control characters before blanks are trimmed. */
  @Test
  public void allSplitCharactersEndTheToken() throws Exception {
    SeriesReader.Result r = read("5.5\u000Bx\n6.5\fx\n7.5\tx\nz\u0001 \u0002\n", 0);
    assertArrayEquals(new double[] { 5.5, 6.5, 7.5 }, r.getSeries(), 0.0);
    assertEquals(1, r.getSkippedCount());
    assertEquals("z", r.getSkipped().get(0).getToken());
  }

  /** The first token is the one line.trim().split("\\s+")[0] gave, whatever the line ends. */
  @Test
  public void firstTokenIsTheTrimmedLinesFirstColumn() throws Exception {
    SeriesReader.Result r = read(
        "  1.5  extra\nx\u0001 y\ny\u0001\n\t\u000B2.5\r3.5\r\n\n4.5", 0);
    assertArrayEquals(new double[] { 1.5, 2.5, 3.5, NAN, 4.5 }, r.getSeries(), 0.0);
    assertEquals(2, r.getSkippedCount());
    assertEquals("x\u0001", r.getSkipped().get(0).getToken());
    assertEquals(1, r.getSkipped().get(0).getPosition());
    assertEquals("y", r.getSkipped().get(1).getToken());
  }

  @Test
  public void manySkippedRowsAreBoundedAndCounted() throws Exception {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 250; i++) {
      sb.append("bad").append(i).append('\n');
    }
    sb.append("1.0\n2.0\n");
    SeriesReader.Result r = read(sb.toString(), 0);
    assertArrayEquals(new double[] { 1.0, 2.0 }, r.getSeries(), 0.0);
    assertEquals(SeriesReader.MAX_SKIPPED_SAMPLE, r.getSkipped().size());
    assertEquals(250, r.getSkippedCount());
    assertEquals("bad0", r.getSkipped().get(0).getToken());
    assertEquals("bad99", r.getSkipped().get(99).getToken());
  }

  @Test
  public void aTokenLongerThanTheCapIsSkipped() throws Exception {
    String digits = "1".repeat(SeriesReader.MAX_TOKEN_LENGTH + 10);
    SeriesReader.Result r = read(digits + "\n2.0\n", 0);
    assertArrayEquals(new double[] { 2.0 }, r.getSeries(), 0.0);
    assertEquals(1, r.getSkippedCount());
    assertEquals(digits.substring(0, SeriesReader.MAX_TOKEN_LENGTH),
        r.getSkipped().get(0).getToken());
    // a token of exactly the cap is read
    String cap = "0." + "5".repeat(SeriesReader.MAX_TOKEN_LENGTH - 2);
    assertArrayEquals(new double[] { 0.5555555555555556 }, read(cap + "\n", 0).getSeries(), 0.0);
  }

  /** A finite number over the cap: skipped, not cut and read. */
  @Test
  public void aFiniteNumberOverTheCapIsSkipped() throws Exception {
    String longNumber = "0." + "1".repeat(SeriesReader.MAX_TOKEN_LENGTH);
    SeriesReader.Result r = read(longNumber + "\n2.0\n", 0);
    assertArrayEquals(new double[] { 2.0 }, r.getSeries(), 0.0);
    assertEquals(1, r.getSkippedCount());
  }

  /**
   * The cap applies to the token line.trim().split("\\s+")[0] gives: trailing control characters
   * do not count, however many there are.
   */
  @Test
  public void aNumberOfExactlyTheCapBeforeTrailingControlCharactersIsRead() throws Exception {
    String cap = "0." + "5".repeat(SeriesReader.MAX_TOKEN_LENGTH - 2);
    assertArrayEquals(new double[] { 0.5555555555555556 }, read(cap + "\u0001\n", 0).getSeries(),
        0.0);
    String shorter = "0." + "5".repeat(4000);
    assertArrayEquals(new double[] { 0.5555555555555556 },
        read(shorter + "\u0001".repeat(200) + "\n", 0).getSeries(), 0.0);
  }

  /**
   * A 4 MB line of 2 million columns: the reader kept the line and split it into 2 million
   * strings, about 150 MB; a 16 MB line exhausted a 128 MB heap. It now keeps the first token
   * only, and of a token at most MAX_TOKEN_LENGTH characters.
   */
  @Test
  public void aLongLineIsNotKeptInMemory() throws Exception {
    java.lang.management.ThreadMXBean mx = ManagementFactory.getThreadMXBean();
    Assume.assumeTrue(mx instanceof com.sun.management.ThreadMXBean);
    com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) mx;
    Assume.assumeTrue(bean.isThreadAllocatedMemorySupported()
        && bean.isThreadAllocatedMemoryEnabled());

    Path p = tmp.newFile("bigline.csv").toPath();
    try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(p))) {
      out.write("1.5".getBytes(StandardCharsets.UTF_8));
      byte[] pair = " a".getBytes(StandardCharsets.UTF_8);
      for (int i = 0; i < 2_000_000; i++) {
        out.write(pair);
      }
      out.write("\n2.5\n".getBytes(StandardCharsets.UTF_8));
    }
    long before = bean.getCurrentThreadAllocatedBytes();
    SeriesReader.Result r = SeriesReader.read(p, 0);
    long allocated = bean.getCurrentThreadAllocatedBytes() - before;
    assertArrayEquals(new double[] { 1.5, 2.5 }, r.getSeries(), 0.0);
    assertEquals(0, r.getSkippedCount());
    assertTrue("allocated " + allocated + " bytes", allocated < 1_000_000);

    // one 4 MB token: skipped, and only its first characters are kept
    Path q = tmp.newFile("bigtoken.csv").toPath();
    try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(q))) {
      for (int i = 0; i < 4_000_000; i++) {
        out.write('x');
      }
      out.write("\n2.5\n".getBytes(StandardCharsets.UTF_8));
    }
    before = bean.getCurrentThreadAllocatedBytes();
    r = SeriesReader.read(q, 0);
    allocated = bean.getCurrentThreadAllocatedBytes() - before;
    assertArrayEquals(new double[] { 2.5 }, r.getSeries(), 0.0);
    assertEquals(1, r.getSkippedCount());
    assertTrue("allocated " + allocated + " bytes", allocated < 1_000_000);
  }
}
