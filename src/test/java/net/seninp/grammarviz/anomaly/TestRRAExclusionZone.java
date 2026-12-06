package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;

import org.junit.Test;

import net.seninp.gi.logic.RuleInterval;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * Rulings 28, 36 and 47 of 2026-12-06. A candidate's neighbours are the intervals that start
 * outside its exclusion zone [start - length, end), whatever their rule or length; up to 3.0.7 the
 * random phase also skipped every interval that shared a start with a compared same-rule
 * occurrence. A grammar-rule interval is reported only when an interval of its own length starts
 * outside that zone; an uncovered gap always can be. jmotif-R and saxpy apply the same rules.
 */
public class TestRRAExclusionZone {

  private static final int PERIOD = 50;

  private static RuleInterval interval(int rule, int start, int end, int coverage) {
    return new RuleInterval(rule, start, end, coverage);
  }

  /**
   * The candidate is rule 1 at [0, 50). Its other occurrence, [200, 250), holds the first half of
   * the candidate stretched to twice its length, so it is far. Rule 2 at [200, 300) shares that
   * start and holds every candidate value twice, plus a small wobble: resampled to 50 points it is
   * the candidate's near copy, and its true nearest neighbour.
   */
  @Test
  public void anIntervalThatSharesAStartWithAComparedOccurrenceIsANeighbour() throws Exception {
    double[] series = new double[400];
    Random rnd = new Random(0);
    for (int i = 0; i < series.length; i++) {
      series[i] = rnd.nextGaussian();
    }
    for (int k = 0; k < PERIOD; k++) {
      series[k] = Math.sin(2 * Math.PI * k / PERIOD) + 0.5 * Math.sin(6 * Math.PI * k / PERIOD);
    }
    for (int k = 0; k < PERIOD; k++) {
      double v = series[k] + 1e-3 * Math.cos(k);
      series[200 + 2 * k] = v;
      series[200 + 2 * k + 1] = v;
    }
    ArrayList<RuleInterval> intervals = new ArrayList<>();
    intervals.add(interval(1, 0, 50, 2));
    intervals.add(interval(1, 200, 250, 2));
    intervals.add(interval(2, 200, 300, 1));

    // only the candidate at 0 may be reported; the others stay neighbours
    HashSet<Integer> registry = new HashSet<>();
    registry.add(200);
    DiscordRecord d = RRAImplementation.findBestDiscordForIntervals(series, intervals, registry,
        0.01, new Random(0));
    assertEquals(0, d.getPosition());
    assertEquals(50, d.getLength());
    // 92f9ff0 gave the distance to [200, 250), 0.203
    assertTrue("NN distance " + d.getNNDistance(), d.getNNDistance() < 1e-3);
  }

  /** Twelve periods of sin(2 pi i / 50), one rule per period, and a long interval [100, 400). */
  private static ArrayList<RuleInterval> periodsAndALongInterval(int longId) {
    ArrayList<RuleInterval> res = new ArrayList<>();
    for (int start = 0; start < 12 * PERIOD; start += PERIOD) {
      res.add(interval(1, start, start + PERIOD, 12));
    }
    res.add(interval(longId, 100, 400, 1));
    return res;
  }

  private static double[] sine() {
    double[] x = new double[12 * PERIOD];
    for (int i = 0; i < x.length; i++) {
      x[i] = Math.sin(2 * Math.PI * i / PERIOD);
    }
    return x;
  }

  @Test
  public void aRuleIntervalWithoutATwinOfItsLengthIsNotReported() throws Exception {
    // 92f9ff0 reported [100, 400) at 0.2, the distance its resampling to 50 points made up
    DiscordRecords d = RRAImplementation.series2RRAAnomalies(sine(), 3,
        periodsAndALongInterval(2), 0.01, new Random(0));
    assertEquals(d.toString(), 0, d.getSize());
  }

  @Test
  public void anUncoveredGapWithoutATwinIsStillReported() throws Exception {
    DiscordRecords d = RRAImplementation.series2RRAAnomalies(sine(), 3,
        periodsAndALongInterval(-1), 0.01, new Random(0));
    assertEquals(d.toString(), 1, d.getSize());
    assertEquals(100, d.get(0).getPosition());
    assertEquals(300, d.get(0).getLength());
    assertEquals(-1, d.get(0).getRuleId());
  }
}
