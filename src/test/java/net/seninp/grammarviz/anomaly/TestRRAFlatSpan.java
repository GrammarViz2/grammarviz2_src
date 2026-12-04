package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;

import org.junit.Test;

import net.seninp.gi.logic.RuleInterval;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * Flat spans (audit GV-26). The one-pass standard deviation went negative under the square root on
 * a constant span whose value is not exactly representable, such as 30.4, so the span's z-norm and
 * every distance to it were NaN, and RRA could neither report the span nor use it as a neighbour.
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
    // the flat span is compared raw: sqrt(sum of sin^2 over one period) / period
    assertEquals(Math.sqrt(period / 2.0) / period, discords.get(0).getNNDistance(), 1e-9);
  }
}
