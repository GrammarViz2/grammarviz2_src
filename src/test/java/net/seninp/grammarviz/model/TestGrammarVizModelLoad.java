package net.seninp.grammarviz.model;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import net.seninp.gi.GIAlgorithm;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/**
 * GUI data loading, run on the model without a window (audit GV-1). A non-numeric row used to end
 * the load: on a first load the model threw NullPointerException, and after an earlier load it
 * broadcast the previous file's series under the new file's name.
 */
public class TestGrammarVizModelLoad {

  @Rule
  public TemporaryFolder tmp = new TemporaryFolder();

  private GrammarVizModel model;
  private final List<double[]> series = new ArrayList<double[]>();
  private final List<String> status = new ArrayList<String>();

  @Before
  public void setUp() {
    model = new GrammarVizModel();
    model.addListener(msg -> {
      if (GrammarVizMessage.TIME_SERIES_MESSAGE.equals(msg.getType())) {
        series.add((double[]) msg.getPayload());
      }
      else if (GrammarVizMessage.STATUS_MESSAGE.equals(msg.getType())) {
        status.add((String) msg.getPayload());
      }
    });
  }

  private String file(String name, String content) throws Exception {
    File f = tmp.newFile(name);
    Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
    return f.getAbsolutePath();
  }

  private void load(String path, String limit) {
    model.setDataSource(path);
    model.loadData(limit);
  }

  /** The last series broadcast since the last reset, or null if none was. */
  private double[] lastSeries() {
    return series.isEmpty() ? null : series.get(series.size() - 1);
  }

  private boolean statusContains(String text) {
    for (String s : status) {
      if (s.contains(text)) {
        return true;
      }
    }
    return false;
  }

  private void loadGoodFileThenReset() throws Exception {
    load(file("good.txt", "1.0\n2.0\n3.0\n4.0\n5.0\n"), "");
    assertArrayEquals(new double[] { 1, 2, 3, 4, 5 }, lastSeries(), 0.0);
    series.clear();
    status.clear();
  }

  /** True if the model holds no series: Process data refuses to run. */
  private boolean modelHasNoData() throws Exception {
    status.clear();
    model.processData(GIAlgorithm.SEQUITUR, true, NumerosityReductionStrategy.EXACT, 2, 2, 3,
        0.01, null);
    return statusContains("no data were loaded");
  }

  @Test
  public void headerRowIsSkippedOnFirstLoad() throws Exception {
    load(file("header.csv", "value\n10.0\n20.0\n30.0\n"), "");
    assertArrayEquals(new double[] { 10, 20, 30 }, lastSeries(), 0.0);
    assertTrue(status.toString(), statusContains("skipped 1 rows"));
  }

  @Test
  public void headerFileAfterGoodFileLoadsItsOwnSeries() throws Exception {
    loadGoodFileThenReset();
    load(file("header.csv", "value\n10.0\n20.0\n30.0\n"), "");
    assertArrayEquals(new double[] { 10, 20, 30 }, lastSeries(), 0.0);
  }

  @Test
  public void blankLineDoesNotTruncate() throws Exception {
    // ruling 37: the blank line is a missing value; before, it was skipped: 10, 20, 30, 40
    load(file("midbad.txt", "10.0\n20.0\n\n30.0\n40.0\n"), "");
    assertArrayEquals(new double[] { 10, 20, 25, 30, 40 }, lastSeries(), 0.0);
  }

  @Test
  public void fileWithoutNumbersLeavesNoStaleSeries() throws Exception {
    loadGoodFileThenReset();
    load(file("comma.csv", "10.0,1\n20.0,2\n30.0,3\n"), "");
    assertNull("no series may be broadcast", lastSeries());
    assertTrue(status.toString(), statusContains("unable to load data"));
    assertTrue("the previous series must be gone", modelHasNoData());
  }

  @Test
  public void emptyFileLeavesNoStaleSeries() throws Exception {
    loadGoodFileThenReset();
    load(file("empty.txt", ""), "");
    assertNull(lastSeries());
    assertTrue(modelHasNoData());
  }

  /** A row limit of N loads N numbers (audit GV-22: it loaded N + 1); 0 or blank loads all. */
  @Test
  public void rowLimitLoadsThatManyPoints() throws Exception {
    String five = file("five.txt", "1.0\n2.0\n3.0\n4.0\n5.0\n");
    String[] limits = { "1", "2", "4", "5", "6", "0", "" };
    int[] expected = { 1, 2, 4, 5, 5, 5, 5 };
    for (int i = 0; i < limits.length; i++) {
      series.clear();
      load(five, limits[i]);
      assertEquals("limit \"" + limits[i] + "\"", expected[i], lastSeries().length);
    }
    series.clear();
    load(five, "2");
    assertArrayEquals(new double[] { 1, 2 }, lastSeries(), 0.0);
  }

  /** Skipped rows do not count toward the row limit; missing values do (ruling 37). */
  @Test
  public void rowLimitCountsValuesAndMissingValues() throws Exception {
    load(file("hdr.txt", "value\n1.0\n2.0\n\n3.0\n4.0\n5.0\n"), "4");
    assertArrayEquals(new double[] { 1, 2, 2.5, 3 }, lastSeries(), 0.0);
  }

  @Test
  public void badRowLimitIsRejectedBeforeReading() throws Exception {
    loadGoodFileThenReset();
    load(file("good2.txt", "7.0\n8.0\n9.0\n"), "abc");
    assertNull("no series may be broadcast", lastSeries());
    assertTrue(status.toString(), statusContains("row limit \"abc\""));
    assertTrue(modelHasNoData());
  }

  // ruling 1 (2026-12-05): NaN rows are kept and their values imputed by linear interpolation;
  // before, the loader skipped them as non-numeric rows, so the series was shorter

  @Test
  public void nanRowsAreKeptAndImputed() throws Exception {
    load(file("nan.txt", "NaN\n1.0\nNaN\n3.0\nvalue\n5.0\nNaN\n"), "");
    assertArrayEquals(new double[] { 1, 1, 2, 3, 5, 5 }, lastSeries(), 0.0);
    assertTrue(status.toString(), statusContains("replaced 3 NaN values of "));
    assertTrue(status.toString(), statusContains("skipped 1 rows of "));
  }

  @Test
  public void nanRowsMatchTheSharedBits() throws Exception {
    load(file("nan-bits.txt", "1.36\nNaN\nNaN\nNaN\nNaN\n-3.7\n"), "");
    assertArrayEquals(new double[] { 1.36, 0.3480000000000001, -0.6639999999999999,
        -1.6760000000000004, -2.6879999999999997, -3.7 }, lastSeries(), 0.0);
  }

  @Test
  public void nanRowsCountTowardTheRowLimit() throws Exception {
    load(file("nan-limit.txt", "2.0\nNaN\n6.0\n8.0\n"), "2");
    assertArrayEquals(new double[] { 2, 2 }, lastSeries(), 0.0);
  }

  @Test
  public void aFileOfNaNOnlyLeavesNoSeries() throws Exception {
    loadGoodFileThenReset();
    String path = file("all-nan.txt", "NaN\nNaN\n");
    load(path, "");
    assertNull(lastSeries());
    assertTrue(status.toString(), statusContains("unable to load data - " + path
        + ": unable to impute NaN: all 2 values of the series are NaN"));
    assertTrue(modelHasNoData());
  }

  // ruling 37 (2026-12-06): blank lines, nan, NaN and NA are missing values that keep their
  // position; before, the loader skipped all but NaN, and later points moved up

  @Test
  public void missingValueTokensAreKeptAndImputed() throws Exception {
    load(file("tokens.txt", "1.0\nnan\nNA\n\n  \nNaN\n7.0\n"), "");
    assertArrayEquals(new double[] { 1, 2, 3, 4, 5, 6, 7 }, lastSeries(), 0.0);
    assertTrue(status.toString(), statusContains("replaced 5 NaN values of "));
  }

  @Test
  public void otherTextRowsAreStillSkipped() throws Exception {
    load(file("text.txt", "1.0\nN/A\nna\n3.0\n"), "");
    assertArrayEquals(new double[] { 1, 3 }, lastSeries(), 0.0);
    assertTrue(status.toString(), statusContains("skipped 2 rows of "));
  }

  // ruling 24 (2026-12-05): an infinite value fails the load; before, Infinity, inf and -inf
  // rows were skipped and 1e400 loaded as Infinity

  @Test
  public void infiniteValuesFailTheLoad() throws Exception {
    String[][] cases = { { "Infinity", "Inf" }, { "-Infinity", "-Inf" }, { "inf", "Inf" },
        { "-inf", "-Inf" }, { "Inf", "Inf" }, { "1e400", "Inf" }, { "-1e400", "-Inf" } };
    for (int k = 0; k < cases.length; k++) {
      String token = cases[k][0];
      // a good file first, so that a stale series would show
      load(file("good" + k + ".txt", "1.0\n2.0\n3.0\n"), "");
      assertArrayEquals(new double[] { 1, 2, 3 }, lastSeries(), 0.0);
      series.clear();
      status.clear();
      String path = file("inf" + k + ".txt", "1.0\nNA\n" + token + "\n2.0\n");
      load(path, "");
      assertNull(token, lastSeries());
      assertTrue(token + ": " + status, statusContains("unable to load data - " + path
          + ": series must be finite, got " + cases[k][1] + " at index 2"));
      assertTrue(token, modelHasNoData());
    }
  }

  @Test
  public void aFilledValueThatOverflowsFailsTheLoad() throws Exception {
    // ruling 49: before, the gap was filled with -Infinity and the series loaded
    loadGoodFileThenReset();
    String path = file("overflow.txt", "1.0\n1.7e308\nNaN\n-1.7e308\n2.0\n");
    load(path, "");
    assertNull(lastSeries());
    assertTrue(status.toString(), statusContains("unable to load data - " + path
        + ": series must be finite, got -Inf at index 2"));
    assertTrue(modelHasNoData());
  }

  @Test
  public void anInfiniteValueAfterTheRowLimitIsNotRead() throws Exception {
    load(file("inf-limit.txt", "1.0\n2.0\nInfinity\n"), "2");
    assertArrayEquals(new double[] { 1, 2 }, lastSeries(), 0.0);
  }

  @Test
  public void skippedRowsBeyondTheSampleAreCounted() throws Exception {
    load(file("many.csv", "bad\n".repeat(150) + "1.0\n2.0\n"), "");
    assertArrayEquals(new double[] { 1, 2 }, lastSeries(), 0.0);
    assertTrue(status.toString(), statusContains("skipped 150 rows of "));
  }
}
