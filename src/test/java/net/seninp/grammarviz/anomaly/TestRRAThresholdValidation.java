package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;

import org.junit.Test;

import net.seninp.gi.logic.RuleInterval;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * Issue #109: the public RRA entry points took a z-normalization threshold of 0, a negative value,
 * NaN or an infinity without a word. At 0 and -1 the discord below disappeared (and at -Infinity,
 * a negative value too); at NaN and +Infinity every span compared as zeros and no discord was
 * found. They now throw, with the message of the CLIs and the GUI, as jmotif-R 1.4.0 and saxpy
 * 2.5.0 do.
 */
public class TestRRAThresholdValidation {

  private static final double[] BAD = { 0.0, -0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY,
      Double.NEGATIVE_INFINITY };

  /** Two flat spans and a ramp, 50 points each. */
  private static double[] series() {
    return series(1.0);
  }

  /** Two flat spans and a ramp scaled by {@code scale}, 50 points each. */
  private static double[] series(double scale) {
    double[] s = new double[150];
    for (int i = 100; i < 150; i++) {
      s[i] = scale * (i - 100) / 10.0;
    }
    return s;
  }

  /** One interval per span. */
  private static ArrayList<RuleInterval> intervals() {
    ArrayList<RuleInterval> iv = new ArrayList<>();
    for (int k = 0; k < 3; k++) {
      iv.add(new RuleInterval(k + 1, 50 * k, 50 * k + 50, 1.0));
    }
    return iv;
  }

  private static String message(double t) {
    return "normalization threshold must be finite and > 0, got " + t;
  }

  @Test
  public void aValidThresholdFindsTheDiscord() throws Exception {
    DiscordRecords d = RRAImplementation.series2RRAAnomalies(series(), 1, intervals(), 0.01,
        new Random(7), 64);
    assertEquals(1, d.getSize());
    assertEquals(50, d.get(0).getPosition());
    DiscordRecord best = RRAImplementation.findBestDiscordForIntervals(series(), intervals(),
        new HashSet<Integer>(), 0.01, new Random(7));
    assertEquals(50, best.getPosition());
  }

  @Test
  public void theThresholdReachesTheSearch() throws Exception {
    // the ramp's deviation, about 1.44, is below 2: every span counts as zeros, no discord
    assertEquals(0, RRAImplementation.series2RRAAnomalies(series(), 1, intervals(), 2.0,
        new Random(7), 64).getSize());
    assertEquals(0.0, RRAImplementation.findBestDiscordForIntervals(series(), intervals(),
        new HashSet<Integer>(), 2.0, new Random(7)).getNNDistance(), 0.0);
  }

  @Test
  public void smallAndLargeFiniteThresholdsAreAccepted() throws Exception {
    // the ramp's deviation, about 1.4e7, is above every threshold here, and the flat spans count
    // as zeros at each: the results are those at 0.01
    double[] s = series(1e7);
    DiscordRecord ref = RRAImplementation.series2RRAAnomalies(s, 1, intervals(), 0.01,
        new Random(7), 64).get(0);
    assertEquals(50, ref.getPosition());
    for (double t : new double[] { Double.MIN_VALUE, 1e-4, 1e6 }) {
      DiscordRecords d = RRAImplementation.series2RRAAnomalies(s, 1, intervals(), t,
          new Random(7), 64);
      assertEquals("threshold " + t, 1, d.getSize());
      assertEquals("threshold " + t, ref.getPosition(), d.get(0).getPosition());
      assertEquals("threshold " + t, ref.getNNDistance(), d.get(0).getNNDistance(), 0.0);
      DiscordRecord best = RRAImplementation.findBestDiscordForIntervals(s, intervals(),
          new HashSet<Integer>(), t, new Random(7));
      assertEquals("threshold " + t, ref.getPosition(), best.getPosition());
      assertEquals("threshold " + t, ref.getNNDistance(), best.getNNDistance(), 0.0);
    }
    // every span counts as zeros, but the value is valid
    RRAImplementation.series2RRAAnomalies(s, 1, intervals(), Double.MAX_VALUE, new Random(7), 64);
    RRAImplementation.findBestDiscordForIntervals(s, intervals(), new HashSet<Integer>(),
        Double.MAX_VALUE, new Random(7));
  }

  @Test
  public void theThresholdIsCheckedAfterTheCountAndBudgetAndBeforeTheSeries() {
    double[] allNaN = new double[150];
    Arrays.fill(allNaN, Double.NaN);
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> RRAImplementation.series2RRAAnomalies(allNaN, 1, intervals(), 0.0, new Random(7),
            64));
    assertEquals(message(0.0), e.getMessage());
    e = assertThrows(IllegalArgumentException.class,
        () -> RRAImplementation.findBestDiscordForIntervals(allNaN, intervals(),
            new HashSet<Integer>(), 0.0, new Random(7)));
    assertEquals(message(0.0), e.getMessage());
    e = assertThrows(IllegalArgumentException.class,
        () -> RRAImplementation.series2RRAAnomalies(series(), 0, intervals(), 0.0, new Random(7),
            64));
    assertEquals("number of discords must be > 0, got 0", e.getMessage());
    e = assertThrows(IllegalArgumentException.class,
        () -> RRAImplementation.series2RRAAnomalies(series(), 1, intervals(), 0.0, new Random(7),
            -1));
    assertTrue(e.getMessage(), e.getMessage().startsWith("spanCacheMb must be >= 0"));
  }

  @Test
  public void series2RRAAnomaliesRejectsABadThreshold() {
    for (double t : BAD) {
      IllegalArgumentException e = assertThrows("threshold " + t,
          IllegalArgumentException.class, () -> RRAImplementation.series2RRAAnomalies(series(), 1,
              intervals(), t, new Random(7), 64));
      assertEquals(message(t), e.getMessage());
      e = assertThrows("threshold " + t, IllegalArgumentException.class,
          () -> RRAImplementation.series2RRAAnomalies(series(), 1, intervals(), t,
              new Random(7)));
      assertEquals(message(t), e.getMessage());
      e = assertThrows("threshold " + t, IllegalArgumentException.class,
          () -> RRAImplementation.series2RRAAnomalies(series(), 1, intervals(), t));
      assertEquals(message(t), e.getMessage());
    }
  }

  @Test
  public void findBestDiscordForIntervalsRejectsABadThreshold() {
    for (double t : BAD) {
      IllegalArgumentException e = assertThrows("threshold " + t,
          IllegalArgumentException.class, () -> RRAImplementation.findBestDiscordForIntervals(
              series(), intervals(), new HashSet<Integer>(), t, new Random(7)));
      assertEquals(message(t), e.getMessage());
      e = assertThrows("threshold " + t, IllegalArgumentException.class,
          () -> RRAImplementation.findBestDiscordForIntervals(series(), intervals(),
              new HashSet<Integer>(), t));
      assertEquals(message(t), e.getMessage());
    }
  }
}
