package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
 * Flat spans (audit GV-26). The one-pass standard deviation went negative under the square root on
 * a constant span whose value is not exactly representable, such as 30.4, so the span's z-norm and
 * every distance to it were NaN, and RRA could neither report the span nor use it as a neighbour.
 * Ruling 86 (2026-12-06): a span whose deviation is below the threshold counts as zeros and the
 * other span is z-normalized, as in saxpy, jmotif-R and jmotif-sax; up to #97 both were compared
 * raw.
 */
public class TestRRAFlatSpan {

  private static final double THRESHOLD = 0.01;

  @Test
  public void constantSpanHasZeroDeviation() {
    // the one-pass formula gave NaN at 93 of the lengths 2..168 for 30.4, including 100 and 128
    for (double v : new double[] { 30.4, 7.7, 3.3, 0.0, 555 }) {
      for (int len = 2; len <= 168; len++) {
        double[] span = new double[len];
        Arrays.fill(span, v);
        double sd = RRAImplementation.stDev(span, len);
        assertFalse("value " + v + " length " + len, Double.isNaN(sd));
        assertTrue("value " + v + " length " + len + ": " + sd, sd < 1e-12);
      }
    }
    // a large offset: without the (sum d)^2 / n correction the mean's rounding error leaves an
    // SD above the 0.01 threshold
    double[] span = new double[100];
    Arrays.fill(span, 1e13 + 0.3);
    double sd = RRAImplementation.stDev(span, span.length);
    assertTrue("value 1e13 + 0.3 length 100: " + sd, sd < 1e-12);
  }

  @Test
  public void nanDeviationZnormalizesToZeros() {
    // as jmotif-sax TSProcessor.znorm: a NaN deviation counts as below the threshold
    double[] span = { 1.0, 2.0, Double.NaN, 4.0 };
    assertTrue(Double.isNaN(RRAImplementation.stDev(span, span.length)));
    double[] z = new double[span.length];
    Arrays.fill(z, -1.0);
    RRAImplementation.znormInto(span, span.length, THRESHOLD, z);
    assertTrue(Arrays.toString(z), Arrays.equals(new double[span.length], z));
  }

  @Test
  public void plateauIsTheTopDiscord() throws Exception {
    // ten periods of a sine around 30.4, the sixth replaced by a plateau at 30.4; every period
    // is a copy of the first, so normal periods match each other at distance 0
    int period = 100;
    double[] base = new double[period];
    for (int i = 0; i < period; i++) {
      base[i] = 30.4 + Math.sin(2 * Math.PI * i / period);
    }
    double[] series = new double[10 * period];
    for (int i = 0; i < series.length; i++) {
      series[i] = (i >= 500 && i < 600) ? 30.4 : base[i % period];
    }
    ArrayList<RuleInterval> intervals = new ArrayList<RuleInterval>();
    for (int k = 0; k < 10; k++) {
      intervals.add(new RuleInterval(k == 5 ? 2 : 1, k * period, (k + 1) * period, 0));
    }

    DiscordRecords discords = RRAImplementation.series2RRAAnomalies(series, 1, intervals,
        THRESHOLD, new Random(42));

    assertEquals(1, discords.getSize());
    assertEquals(500, discords.get(0).getPosition());
    assertEquals(period, discords.get(0).getLength());
    // the plateau counts as zeros and a period z-normalizes to sum(z^2) = period:
    // sqrt(period) / period (compared raw, it was sqrt(period / 2) / period)
    assertEquals(Math.sqrt(period) / period, discords.get(0).getNNDistance(), 1e-12);
  }

  @Test
  public void aFlatSpanComparesAsZerosAgainstTheZnormalizedOther() throws Exception {
    // [0, 50) is a constant 7; [100, 150) alternates 1 and 3 (mean 2, SD exactly 1), so it
    // z-normalizes to -1 and +1 exactly and the distance is sqrt(50) / 50 to the bit
    double[] series = new double[200];
    Random r = new Random(3);
    for (int i = 0; i < series.length; i++) {
      series[i] = r.nextGaussian();
    }
    for (int k = 0; k < 50; k++) {
      series[k] = 7.0;
      series[100 + k] = (k % 2 == 0) ? 1 : 3;
    }
    ArrayList<RuleInterval> intervals = new ArrayList<RuleInterval>();
    intervals.add(new RuleInterval(1, 0, 50, 2));
    intervals.add(new RuleInterval(1, 100, 150, 2));
    // only the flat span is a candidate; the other one is its only neighbour
    HashSet<Integer> registry = new HashSet<Integer>();
    registry.add(100);
    DiscordRecord d = RRAImplementation.findBestDiscordForIntervals(series, intervals, registry,
        THRESHOLD, new Random(0));
    assertEquals(0, d.getPosition());
    // compared raw, as up to #97: sqrt(25 * 36 + 25 * 16) / 50 = 0.7211
    assertEquals(Math.sqrt(50.0) / 50, d.getNNDistance(), 0.0);
  }
}
