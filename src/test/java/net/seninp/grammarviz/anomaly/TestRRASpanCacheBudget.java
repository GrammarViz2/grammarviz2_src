package net.seninp.grammarviz.anomaly;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Random;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import org.junit.Test;

/**
 * The span-cache budget trades memory for speed only: every budget must give the same discords,
 * NN distances (bit for bit) and distance-call counts.
 */
public class TestRRASpanCacheBudget {

  private static String fingerprint(DiscordRecords discords) {
    StringBuilder sb = new StringBuilder();
    for (DiscordRecord d : discords) {
      sb.append(d.getPosition()).append(' ').append(d.getLength()).append(' ')
          .append(Double.doubleToLongBits(d.getNNDistance())).append(' ')
          // the info string carries the distance-call count and the (varying) elapsed time
          .append(d.getInfo().replaceAll("elapsed time: [^,]*, ", "")).append(';');
    }
    return sb.toString();
  }

  @Test
  public void budgetDoesNotChangeResults() throws Exception {
    double[] series = RRATestSupport.loadSeries("src/resources/test-data/ecg0606_1.csv", 0);
    GrammarRules rules = RRATestSupport.inferGrammar(GIAlgorithm.REPAIR, series, 100, 4, 4,
        NumerosityReductionStrategy.NONE, 0.01);
    ArrayList<RuleInterval> intervals = RRAIntervalBuilder.buildFromGrammarRules(rules,
        series.length, 100, 4).getIntervals();

    String ref = fingerprint(RRAImplementation.series2RRAAnomalies(series, 3, intervals, 0.01,
        new Random(0)));
    // off, a budget that fills mid-search, a small one, and no cap
    for (double mb : new double[] { 0, 0.05, 1, Double.POSITIVE_INFINITY }) {
      String got = fingerprint(RRAImplementation.series2RRAAnomalies(series, 3, intervals, 0.01,
          new Random(0), mb));
      assertEquals("span_cache_mb=" + mb, ref, got);
    }
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeBudget() throws Exception {
    double[] series = RRATestSupport.loadSeries("src/resources/test-data/ecg0606_1.csv", 0);
    GrammarRules rules = RRATestSupport.inferGrammar(GIAlgorithm.REPAIR, series, 100, 4, 4,
        NumerosityReductionStrategy.NONE, 0.01);
    ArrayList<RuleInterval> intervals = RRAIntervalBuilder.buildFromGrammarRules(rules,
        series.length, 100, 4).getIntervals();
    RRAImplementation.series2RRAAnomalies(series, 1, intervals, 0.01, new Random(0), -1);
  }

  @Test
  public void spanCacheRecordsHitsWhenBudgetIsPositiveAndNoneWhenDisabled() throws Exception {
    double[] series = RRATestSupport.loadSeries("src/resources/test-data/ecg0606_1.csv", 0);
    GrammarRules rules = RRATestSupport.inferGrammar(GIAlgorithm.REPAIR, series, 100, 4, 4,
        NumerosityReductionStrategy.NONE, 0.01);
    ArrayList<RuleInterval> intervals = RRAIntervalBuilder.buildFromGrammarRules(rules,
        series.length, 100, 4).getIntervals();

    RRAImplementation.SpanCache enabled = new RRAImplementation.SpanCache(series, 0.01,
        1.0 * 1024 * 1024);
    RRAImplementation.searchWithSpanCache(series, 3, intervals, new Random(0), enabled,
        System.currentTimeMillis());
    assertTrue("expected cached entries, got " + enabled.size(), enabled.size() > 0);
    assertTrue("expected cache hits, got " + enabled.getHits(), enabled.getHits() > 0);

    RRAImplementation.SpanCache disabled = new RRAImplementation.SpanCache(series, 0.01, 0.0);
    RRAImplementation.searchWithSpanCache(series, 3, intervals, new Random(0), disabled,
        System.currentTimeMillis());
    assertEquals(0, disabled.size());
    assertEquals(0L, disabled.getHits());
    assertTrue("expected cache misses, got " + disabled.getMisses(), disabled.getMisses() > 0);
    // same seed, same lookups: every lookup is a hit or a miss
    assertEquals(disabled.getMisses(), enabled.getHits() + enabled.getMisses());
  }
}
