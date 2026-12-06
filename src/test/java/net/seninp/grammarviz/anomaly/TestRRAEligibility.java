package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertArrayEquals;

import java.util.ArrayList;

import org.junit.Test;

import net.seninp.gi.logic.RuleInterval;

/**
 * Rulings 36 and 47 of 2026-12-06: a grammar-rule interval may be reported only when an interval
 * of its own length starts outside its exclusion zone [start - length, end); an uncovered gap
 * always may be. An interval that starts at the candidate's end is outside the zone.
 */
public class TestRRAEligibility {

  private static RuleInterval interval(int rule, int start, int end) {
    return new RuleInterval(rule, start, end, 1);
  }

  @Test
  public void eligibilityLooksForAnIntervalOfTheSameLengthOutsideTheZone() {
    ArrayList<RuleInterval> iv = new ArrayList<>();
    iv.add(interval(1, 200, 300)); // zone [100, 300); its twin starts at its end
    iv.add(interval(2, 300, 400)); // zone [200, 400); its twin starts at 200, inside
    iv.add(interval(3, 100, 150)); // zone [50, 150); its twin starts at 49, outside
    iv.add(interval(4, 49, 99)); // zone [0, 99); its twin starts at 100, outside
    iv.add(interval(5, 10, 70)); // zone [0, 70), clipped at 0; its twin starts at 0
    iv.add(interval(6, 0, 60)); // zone [0, 60); its twin starts at 10, inside
    iv.add(interval(-1, 500, 530)); // an uncovered gap without a twin
    iv.add(interval(7, 600, 640)); // no interval of its length at all
    assertArrayEquals(new boolean[] { true, false, true, true, false, false, true, false },
        RRAImplementation.eligibleCandidates(iv));
  }
}
