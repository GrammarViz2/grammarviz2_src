package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Random;

import org.junit.Test;

import net.seninp.gi.logic.RuleInterval;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * A span whose standard deviation equals the threshold is z-normalized, not compared raw, as in
 * jmotif-sax: only an SD below the threshold counts as flat. The spans at 0 and 100 alternate 1
 * and 3 (SD exactly 1) and 11 and 13; at threshold 1.0 they z-normalize to the same values, so
 * they are each other's copies and only the noise span at 200 is a discord. Compared raw, they
 * would be 1.41 apart and reported. The case is the fix validator's (VM05).
 */
public class TestRRAFlatThreshold {

  @Test
  public void anSdEqualToTheThresholdIsNotFlat() throws Exception {
    double[] x = new double[300];
    Random r = new Random(1);
    for (int i = 0; i < x.length; i++) {
      x[i] = 5 * r.nextGaussian();
    }
    for (int k = 0; k < 50; k++) {
      x[k] = (k % 2 == 0) ? 1 : 3;
      x[100 + k] = x[k] + 10;
    }
    ArrayList<RuleInterval> iv = new ArrayList<>();
    iv.add(new RuleInterval(1, 0, 50, 2));
    iv.add(new RuleInterval(1, 100, 150, 2));
    iv.add(new RuleInterval(2, 200, 250, 1));
    DiscordRecords d = RRAImplementation.series2RRAAnomalies(x, 2, iv, 1.0, new Random(0));
    assertEquals(d.toString(), 1, d.getSize());
    assertEquals(200, d.get(0).getPosition());
    assertEquals(0.17072523294685601, d.get(0).getNNDistance(), 0.0);
  }
}
