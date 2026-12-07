package net.seninp.grammarviz.view;

import static org.junit.Assert.assertEquals;
import java.io.File;
import java.time.LocalDateTime;
import org.junit.Test;

/**
 * Ruling 13 (2026-12-05): Save Chart writes the PNG into the Options dialog's charts folder when
 * one is set. Before, it always wrote into the working directory. The PNG itself is written by
 * the chart panel, which needs a display; this tests the file it is written to.
 */
public class TestChartFile {

  @Test
  public void chartsGoToTheChartsFolder() {
    assertEquals(new File("charts", "20261205.png"),
        GrammarvizChartPanel.chartFile("charts", "20261205.png"));
    assertEquals(new File("/tmp/charts", "a.png"),
        GrammarvizChartPanel.chartFile("/tmp/charts", "a.png"));
  }

  @Test
  public void withoutAFolderChartsGoToTheWorkingDirectory() {
    assertEquals(new File("a.png"), GrammarvizChartPanel.chartFile(null, "a.png"));
    assertEquals(new File("a.png"), GrammarvizChartPanel.chartFile("", "a.png"));
    assertEquals(new File("a.png"), GrammarvizChartPanel.chartFile("  ", "a.png"));
  }

  @Test
  public void chartNamesUseA24HourClock() {
    // 01:00 and 13:00 gave the same name with the 12-hour "hh"
    assertEquals("20261207010000000.png",
        GrammarvizChartPanel.chartFileName(LocalDateTime.of(2026, 12, 7, 1, 0)));
    assertEquals("20261207130000000.png",
        GrammarvizChartPanel.chartFileName(LocalDateTime.of(2026, 12, 7, 13, 0)));
  }
}
