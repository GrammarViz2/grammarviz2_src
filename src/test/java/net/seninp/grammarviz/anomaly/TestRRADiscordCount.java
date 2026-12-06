package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.util.ArrayList;
import java.util.Random;

import org.junit.Test;

import net.seninp.gi.logic.RuleInterval;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * GV2-P1-04: RRA sized its exclusion registry as count * length * 2, so a count of -1 ended in
 * "Illegal initial capacity", a large count ran out of memory, and Integer.MAX_VALUE overflowed to
 * a negative capacity. The capacity is now capped at the series length, and a count below 1 is an
 * IllegalArgumentException, as in jmotif-sax 2.1.0.
 */
public class TestRRADiscordCount {

  private static final int PERIOD = 50;

  /** Ten periods of a sine; the one at 250 has a bump. One rule per period. */
  private static double[] bumpedSine() {
    double[] x = new double[10 * PERIOD];
    for (int i = 0; i < x.length; i++) {
      x[i] = Math.sin(2 * Math.PI * i / PERIOD);
    }
    for (int i = 260; i < 270; i++) {
      x[i] += 1.5;
    }
    return x;
  }

  private static ArrayList<RuleInterval> periods() {
    ArrayList<RuleInterval> res = new ArrayList<>();
    for (int start = 0; start < 10 * PERIOD; start += PERIOD) {
      res.add(new RuleInterval(1, start, start + PERIOD, 10));
    }
    return res;
  }

  @Test
  public void aCountBelowOneIsRejected() {
    for (int count : new int[] { 0, -1, Integer.MIN_VALUE }) {
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> RRAImplementation.series2RRAAnomalies(bumpedSine(), count, periods(), 0.01,
              new Random(0)));
      assertEquals("number of discords must be > 0, got " + count, e.getMessage());
    }
  }

  @Test
  public void aHugeCountFindsWhatThereIs() throws Exception {
    // 3.0.7: Integer.MAX_VALUE * 50 * 2 overflowed to -100, "Illegal initial capacity: -100"
    DiscordRecords d = RRAImplementation.series2RRAAnomalies(bumpedSine(), Integer.MAX_VALUE,
        periods(), 0.01, new Random(0));
    assertEquals(1, d.getSize());
    assertEquals(250, d.get(0).getPosition());
  }
}
