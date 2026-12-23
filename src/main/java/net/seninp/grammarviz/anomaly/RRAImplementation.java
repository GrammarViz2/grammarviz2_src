package net.seninp.grammarviz.anomaly;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import net.seninp.util.NaNImputation;

/**
 * Implements RRA algorithm.
 * 
 * @author psenin
 *
 */
public class RRAImplementation {

  /** Default number of discords reported by the GUI anomaly finder. */
  public static final int DEFAULT_DISCORD_COUNT = 5;

  /**
   * Default memory budget, in MiB, for the span cache of one RRA search. The cache grows only to
   * what the search needs; see {@link #series2RRAAnomalies(double[], int, ArrayList, double,
   * Random, double)}.
   */
  public static final double DEFAULT_SPAN_CACHE_MB = 256;

  /**
   * The smallest nearest-neighbour distance a reported discord may have. A best discord whose
   * distance is below it (strictly) means that the pattern repeats and the distance is round-off:
   * RRA reports no discord then, and when several were asked for it stops and returns the ones
   * found so far, with one INFO log line. jmotif-sax (brute force and HOT-SAX), jmotif-R and saxpy
   * use the same value.
   */
  public static final double DISCORD_TOLERANCE = 1e-9;

  private static TSProcessor tp = new TSProcessor();

  // static block - we instantiate the logger
  //
  private static final Logger LOGGER = LoggerFactory.getLogger(RRAImplementation.class);

  /**
   * Implements RRA -- an anomaly discovery algorithm based on discretization and grammar inference.
   * RRA stands for rare rule anomaly.
   * 
   * @param series The series to find discord at.
   * @param discordCollectionSize How many discords to find.
   * @param intervals The intervals. In our implementation these come from the set of Sequitur
   * grammar rules.
   * @param zNormThreshold the z-normalization threshold, finite and {@code > 0}.
   * @return Discords.
   * @throws IllegalArgumentException as {@link #series2RRAAnomalies(double[], int, ArrayList,
   *     double, Random, double)}.
   * @throws Exception If error occurs.
   */
  public static DiscordRecords series2RRAAnomalies(double[] series, int discordCollectionSize,
      ArrayList<RuleInterval> intervals, double zNormThreshold) throws Exception {
    // Historical behavior: an unseeded RNG drives the phase-2 visit-order shuffle, so the
    // search trajectory (and its distance-call count) varies run-to-run. The reported discords
    // are order-independent, so this does not change results -- only the trajectory.
    return series2RRAAnomalies(series, discordCollectionSize, intervals, zNormThreshold,
        new Random());
  }

  /**
   * Reproducible overload of {@link #series2RRAAnomalies(double[], int, ArrayList, double)} that
   * takes an explicit {@link Random}. Pass a seeded {@code new Random(seed)} to make the phase-2
   * search-order shuffle -- and hence the distance-call count / search trajectory -- reproducible.
   * The reported discords are identical regardless of the RNG.
   *
   * @param series the input timeseries.
   * @param discordCollectionSize the number of discords to report.
   * @param intervals the candidate rule intervals.
   * @param zNormThreshold the z-normalization threshold, finite and {@code > 0}.
   * @param rnd the random source for the visit-order shuffle.
   * @return the discords collection.
   * @throws IllegalArgumentException as {@link #series2RRAAnomalies(double[], int, ArrayList,
   *     double, Random, double)}.
   * @throws Exception if error occurs.
   */
  public static DiscordRecords series2RRAAnomalies(double[] series, int discordCollectionSize,
      ArrayList<RuleInterval> intervals, double zNormThreshold, Random rnd) throws Exception {
    return series2RRAAnomalies(series, discordCollectionSize, intervals, zNormThreshold, rnd,
        DEFAULT_SPAN_CACHE_MB);
  }

  /**
   * RRA with an explicit memory budget for the span cache. RRA compares the same grammar spans
   * many times, so one search caches each span (PAA-reduced to the compared length and
   * z-normalized). The budget is a ceiling, not an allocation: the cache grows only to what the
   * search needs. When it is full, stored spans are still reused and new ones are computed on
   * every call. {@code 0} disables the cache and {@link Double#POSITIVE_INFINITY} removes the cap.
   * The results are identical for every setting; only time and memory change. The search stops
   * early when the best remaining candidate's nearest-neighbour distance is below
   * {@link #DISCORD_TOLERANCE}. NaN values in the series are replaced first, by
   * {@link NaNImputation#interpolateNaN(double[])}; the intervals must come from
   * the imputed series.
   *
   * <p>
   * A candidate's nearest neighbour is the closest interval, of any rule and length, that starts
   * outside its exclusion zone {@code [start - length, end)}. A grammar-rule interval is reported
   * only when an interval of its own length starts outside that zone; an uncovered gap always
   * can be. After a discord is reported, no candidate that starts in its zone is reported.
   *
   * @param series the input timeseries.
   * @param discordCollectionSize the number of discords to report.
   * @param intervals the candidate rule intervals.
   * @param zNormThreshold the z-normalization threshold, finite and {@code > 0}. At 0 or below
   *     (-Infinity included) a flat span would be divided by its zero deviation; at NaN or
   *     +Infinity every span would count as zeros and no discord would be found.
   * @param rnd the random source for the visit-order shuffle.
   * @param spanCacheMb the span-cache budget in MiB ({@code >= 0}).
   * @return the discords collection, an {@link RRADiscordRecords}, whose
   *     {@link RRADiscordRecords#getToleranceStopMessage()} gives the log sentence when the
   *     tolerance stopped the search.
   * @throws IllegalArgumentException if the discord count is below 1, the budget is negative or
   *     NaN, the threshold is not a finite number greater than 0, every value of the series is
   *     NaN, a value is infinite, or a value filled in for a NaN overflows to an infinity.
   * @throws Exception if error occurs.
   */
  public static DiscordRecords series2RRAAnomalies(double[] series, int discordCollectionSize,
      ArrayList<RuleInterval> intervals, double zNormThreshold, Random rnd, double spanCacheMb)
      throws Exception {

    if (discordCollectionSize < 1) {
      throw new IllegalArgumentException(
          "number of discords must be > 0, got " + discordCollectionSize);
    }
    if (!(spanCacheMb >= 0)) {
      throw new IllegalArgumentException(
          "spanCacheMb must be >= 0 (Double.POSITIVE_INFINITY for no cap): " + spanCacheMb);
    }
    TSProcessor.checkNormalizationThreshold(zNormThreshold);

    long gStart = System.currentTimeMillis();

    // the callers impute before building the intervals; this keeps a direct call from comparing
    // NaN spans: the span cache PAA-reduces and z-normalizes the series as it is
    series = NaNImputation.interpolateNaN(series);

    // z-normalized spans, shared by every discord of this search
    SpanCache spanCache = new SpanCache(series, zNormThreshold, spanCacheMb * 1024 * 1024);
    return searchWithSpanCache(series, discordCollectionSize, intervals, rnd, spanCache, gStart);
  }

  /**
   * The search loop of {@link #series2RRAAnomalies(double[], int, ArrayList, double, Random,
   * double)} on checked arguments and an imputed series, with the span cache given by the caller
   * so a test can read its counters.
   *
   * @param series the imputed series.
   * @param discordCollectionSize the number of discords to report, at least 1.
   * @param intervals the candidate rule intervals.
   * @param rnd the random source for the visit-order shuffle.
   * @param spanCache the span cache for this search.
   * @param gStart the start time of the search, for the log.
   * @return the discords collection.
   * @throws Exception if error occurs.
   */
  static RRADiscordRecords searchWithSpanCache(double[] series, int discordCollectionSize,
      ArrayList<RuleInterval> intervals, Random rnd, SpanCache spanCache, long gStart)
      throws Exception {

    // resulting discords collection
    RRADiscordRecords discords = new RRADiscordRecords();

    if (intervals.isEmpty()) {
      return discords;
    }

    // visit registry: it holds series positions, so it never needs more than the series length
    HashSet<Integer> registry = new HashSet<Integer>((int) Math.min(series.length,
        2L * discordCollectionSize * intervals.get(0).getLength()));

    // rulings 36 and 47: which intervals may be reported
    boolean[] eligible = eligibleCandidates(intervals);

    // we conduct the search until the number of discords is less than desired
    //
    while (discords.getSize() < discordCollectionSize) {

      LOGGER.trace(
          "currently known discords: " + discords.getSize() + " out of " + discordCollectionSize);

      long start = System.currentTimeMillis();
      DiscordRecord bestDiscord = findBestDiscordForIntervals(series, intervals, registry,
          spanCache.threshold, rnd, spanCache, eligible);
      long end = System.currentTimeMillis();

      // a repeating pattern: the distance is round-off, not a discord
      if (RRAValidation.isBelowTolerance(bestDiscord)) {
        String stop = "stopping the discord search: the best remaining candidate, at "
            + bestDiscord.getPosition() + ", has the NN distance " + bestDiscord.getNNDistance()
            + ", below the tolerance " + DISCORD_TOLERANCE + "; " + discords.getSize()
            + " discords found";
        LOGGER.info(stop);
        discords.setToleranceStopMessage(stop);
        break;
      }

      // if no candidate was found, or its distance is not a number, stop
      if (!RRAValidation.isValidDiscord(bestDiscord)) {
        LOGGER.trace("breaking the outer search loop, discords found: " + discords.getSize()
            + " last seen discord: " + bestDiscord.toString());
        break;
      }

      bestDiscord.setInfo("position " + bestDiscord.getPosition() + ", length "
          + bestDiscord.getLength() + ", NN distance " + bestDiscord.getNNDistance()
          + ", elapsed time: " + SAXProcessor.timeToString(start, end) + ", "
          + bestDiscord.getInfo());
      LOGGER.debug(bestDiscord.getInfo());

      // collect the result
      //
      discords.add(bestDiscord);

      // saxpy / jmotif-R mark symmetric exclusion band [start−length, end)
      int markStart = bestDiscord.getPosition() - bestDiscord.getLength();
      if (markStart < 0) {
        markStart = 0;
      }
      int markEnd = bestDiscord.getPosition() + bestDiscord.getLength();
      if (markEnd > series.length) {
        markEnd = series.length;
      }
      for (int i = markStart; i < markEnd; i++) {
        registry.add(i);
      }
    }

    LOGGER.info(discords.getSize() + " discords found in "
        + SAXProcessor.timeToString(gStart, System.currentTimeMillis()));

    // done deal
    //
    return discords;
  }

  /**
   * Finds a best discord for the specified interval.
   * 
   * @param series the data.
   * @param globalIntervals set of intervals.
   * @param registry the registry for track keeping.
   * @param zNormThreshold normalization threshold value, finite and {@code > 0}.
   * @return the best discord.
   * @throws IllegalArgumentException as {@link #findBestDiscordForIntervals(double[], ArrayList,
   *     HashSet, double, Random)}.
   * @throws Exception if error occurs.
   */
  public static DiscordRecord findBestDiscordForIntervals(double[] series,
      ArrayList<RuleInterval> globalIntervals, HashSet<Integer> registry, double zNormThreshold)
      throws Exception {
    return findBestDiscordForIntervals(series, globalIntervals, registry, zNormThreshold,
        new Random());
  }

  /**
   * Reproducible overload that takes an explicit {@link Random} for the phase-2 visit-order
   * shuffle. The reported discord is order-independent; the RNG only affects the search
   * trajectory and its distance-call count.
   *
   * @param series the data.
   * @param globalIntervals set of intervals.
   * @param registry the registry for track keeping.
   * @param zNormThreshold normalization threshold value, finite and {@code > 0}.
   * @param rnd the random source for the visit-order shuffle.
   * @return the best discord.
   * @throws IllegalArgumentException if the threshold is not a finite number greater than 0,
   *     every value of the series is NaN, a value is infinite, or a value filled in for a NaN
   *     overflows to an infinity.
   * @throws Exception if error occurs.
   */
  public static DiscordRecord findBestDiscordForIntervals(double[] series,
      ArrayList<RuleInterval> globalIntervals, HashSet<Integer> registry, double zNormThreshold,
      Random rnd) throws Exception {
    TSProcessor.checkNormalizationThreshold(zNormThreshold);
    // the spans are PAA-reduced and z-normalized by code that takes NaN as it is
    double[] imputed = NaNImputation.interpolateNaN(series);
    return findBestDiscordForIntervals(imputed, globalIntervals, registry, zNormThreshold, rnd,
        new SpanCache(imputed, zNormThreshold, DEFAULT_SPAN_CACHE_MB * 1024 * 1024),
        eligibleCandidates(globalIntervals));
  }

  /**
   * Marks the intervals RRA may report (rulings 36 and 47 of 2026-12-06). A grammar-rule interval
   * (id {@code >= 0}) is eligible only if some interval of its own length starts outside its
   * exclusion zone {@code [start - length, end)}; otherwise its nearest neighbour would be a
   * shorter or longer interval resampled to its length, at a distance the resampling made up.
   * An uncovered gap (negative id) is always eligible. Every interval stays a neighbour of the
   * others either way. jmotif-R 1.4.0 and saxpy 2.2.0 apply the same rule.
   *
   * @param intervals the candidate intervals.
   * @return one flag per interval, by index.
   */
  static boolean[] eligibleCandidates(ArrayList<RuleInterval> intervals) {
    // per length, the smallest and the largest start
    HashMap<Integer, int[]> startRange = new HashMap<Integer, int[]>();
    for (RuleInterval iv : intervals) {
      int len = iv.getEnd() - iv.getStart();
      int[] r = startRange.get(len);
      if (null == r) {
        startRange.put(len, new int[] { iv.getStart(), iv.getStart() });
      }
      else {
        r[0] = Math.min(r[0], iv.getStart());
        r[1] = Math.max(r[1], iv.getStart());
      }
    }
    boolean[] eligible = new boolean[intervals.size()];
    for (int i = 0; i < intervals.size(); i++) {
      RuleInterval iv = intervals.get(i);
      if (iv.getId() < 0) {
        eligible[i] = true;
        continue;
      }
      int len = iv.getEnd() - iv.getStart();
      int zoneStart = Math.max(0, iv.getStart() - len);
      int[] r = startRange.get(len);
      eligible[i] = r[0] < zoneStart || r[1] >= iv.getEnd();
    }
    return eligible;
  }

  /** A key for an interval's start and end. */
  private static long span(RuleInterval interval) {
    return ((long) interval.getStart() << 32) | (interval.getEnd() & 0xFFFFFFFFL);
  }

  private static DiscordRecord findBestDiscordForIntervals(double[] series,
      ArrayList<RuleInterval> globalIntervals, HashSet<Integer> registry, double zNormThreshold,
      Random rnd, SpanCache spanCache, boolean[] eligible) throws Exception {

    // prepare the visits array, note that there can't be more points to visit that in a SAX index
    int intervalCount = globalIntervals.size();
    int[] visitArray = new int[intervalCount];

    Integer[] sortOrder = new Integer[intervalCount];
    for (int i = 0; i < intervalCount; i++) {
      sortOrder[i] = i;
    }
    Arrays.sort(sortOrder, new Comparator<Integer>() {
      public int compare(Integer a, Integer b) {
        return Double.compare(globalIntervals.get(a).getCoverage(),
            globalIntervals.get(b).getCoverage());
      }
    });

    Map<Integer, int[]> ruleOccurrenceIndex = buildRuleOccurrenceIndex(globalIntervals);
    // the (start, end) spans of the same-rule occurrences compared, so the random phase does
    // not compare them again
    HashSet<Long> compared = new HashSet<Long>(256);

    // init variables
    int bestSoFarPosition = Integer.MIN_VALUE;
    int bestSoFarLength = Integer.MIN_VALUE;
    int bestSoFarRule = Integer.MIN_VALUE;

    double bestSoFarDistance = Double.NEGATIVE_INFINITY;

    // we will iterate over words from rarest to frequent ones - this is an OUTER LOOP of the best
    // discord search
    //
    int iterationCounter = 0;
    int distanceCalls = 0;

    LOGGER
        .trace("going to iterate over " + intervalCount + " intervals looking for the discord");

    for (int si = 0; si < intervalCount; si++) {

      iterationCounter++;

      RuleInterval currentEntry = globalIntervals.get(sortOrder[si]);

      // skip degenerate candidates (e.g. one-point boundary gaps)
      if (!GrammarVizAnomaly.isViableAnomalyCandidate(currentEntry)) {
        continue;
      }

      // skip if this candidate start was marked by a prior discord (saxpy / jmotif-R)
      if (registry.contains(currentEntry.getStart())) {
        continue;
      }

      // a rule interval with no interval of its length outside its exclusion zone
      if (!eligible[sortOrder[si]]) {
        continue;
      }

      int currentPos = currentEntry.getStart();
      String currentRule = String.valueOf(currentEntry.getId());

      LOGGER.trace("iteration " + si + ", out of " + intervalCount + ", rule " + currentRule
          + " at " + currentPos + ", length " + currentEntry.getLength());

      int[] currentOccurences = ruleOccurrenceIndex.get(currentEntry.getId());
      if (null == currentOccurences || 0 == currentOccurences.length) {
        continue;
      }
      LOGGER.trace(" there are " + currentOccurences.length + " occurrences for the rule "
          + currentEntry.getId() + ", iterating...");

      // organize visited so-far positions tracking
      //
      int markStart = currentPos - currentEntry.getLength();
      if (markStart < 0) {
        markStart = 0;
      }
      int markEnd = currentEntry.getEnd();
      if (markEnd > series.length) {
        markEnd = series.length;
      }

      // the exclusion zone [start - length, end): an interval that starts in it overlaps the
      // candidate or lies too close to it, and is not a neighbour. Any other interval is,
      // whatever its rule or length (ruling 28 of 2026-12-06). Up to 3.0.7 the random phase also
      // skipped every interval that shared a start with a compared same-rule occurrence.
      compared.clear();

      // so, lets the search begin...
      double nearestNeighborDist = Double.MAX_VALUE;
      boolean doRandomSearch = true;

      // this is the first INNER LOOP
      for (int nextOccurrenceIdx : currentOccurences) {

        RuleInterval nextOccurrence = globalIntervals.get(nextOccurrenceIdx);
        int occStart = nextOccurrence.getStart();
        if ((occStart >= markStart && occStart < markEnd) || !compared.add(span(nextOccurrence))) {
          continue;
        }

        // double[] occurrenceSubsequence = extractSubsequence(series, nextOccurrence);

        double dist = normalizedDistance(spanCache, currentEntry, nextOccurrence);
        distanceCalls++;

        // keep track of best so far distance
        if (dist < nearestNeighborDist) {
          nearestNeighborDist = dist;
          LOGGER.trace(" ** current NN at interval " + nextOccurrence.getStart() + "-"
              + nextOccurrence.getEnd() + ", distance: " + nearestNeighborDist);
        }
        if (dist < bestSoFarDistance) {
          LOGGER.trace(" ** abandoning the occurrences iterations");
          doRandomSearch = false;
          break;
        }
      }

      // check if we must continue with random neighbors
      if (doRandomSearch) {
        LOGGER.trace("starting random search");

        // init the visit array
        //
        int visitCounter = 0;
        int cIndex = 0;
        for (int j = 0; j < intervalCount; j++) {
          RuleInterval interval = globalIntervals.get(j);
          if (!GrammarVizAnomaly.isViableAnomalyCandidate(interval)) {
            continue;
          }
          int start = interval.getStart();
          if ((start < markStart || start >= markEnd) && !compared.contains(span(interval))) {
            visitArray[cIndex] = j;
            cIndex++;
          }
        }
        cIndex--;

        if (cIndex < 0) {
          // every remaining interval overlaps the exclusion band
        }
        else {

        // shuffle the visit array (rnd is supplied by the caller; an unseeded Random preserves
        // the historical non-reproducible order, a seeded one makes the trajectory reproducible)
        //
        for (int j = cIndex; j > 0; j--) {
          int index = rnd.nextInt(j + 1);
          int a = visitArray[index];
          visitArray[index] = visitArray[j];
          visitArray[j] = a;
        }

        // while there are unvisited locations
        while (cIndex >= 0) {

          RuleInterval randomInterval = globalIntervals.get(visitArray[cIndex]);
          cIndex--;

          // double[] randomSubsequence = extractSubsequence(series, randomInterval);

          double dist = normalizedDistance(spanCache, currentEntry, randomInterval);
          distanceCalls++;

          // early abandoning of the search:
          // the current word is not discord, we have seen better
          if (dist < bestSoFarDistance) {
            nearestNeighborDist = dist;
            LOGGER.trace(" ** abandoning random visits loop, seen distance " + nearestNeighborDist
                + " at iteration " + visitCounter);
            break;
          }

          // keep track
          if (dist < nearestNeighborDist) {
            LOGGER.trace(" ** current NN id rule " + randomInterval.getId() + " at "
                + randomInterval.startPos + ", distance: " + dist);
            nearestNeighborDist = dist;
          }

          visitCounter = visitCounter + 1;

        } // while inner loop

        } // cIndex >= 0

      } // end of random search branch

      if (nearestNeighborDist < Double.MAX_VALUE && nearestNeighborDist > bestSoFarDistance) {
        LOGGER.trace(" updating discord candidate: rule " + currentEntry.getId() + " at "
            + currentEntry.getStart() + " len " + currentEntry.getLength() + " NN dist: "
            + bestSoFarDistance);
        bestSoFarDistance = nearestNeighborDist;
        bestSoFarPosition = currentEntry.getStart();
        bestSoFarLength = currentEntry.getLength();
        bestSoFarRule = currentEntry.getId();
      }

      LOGGER.trace(" . . iterated " + iterationCounter + " times, best distance:  "
          + bestSoFarDistance + " for a rule " + bestSoFarRule + " at " + bestSoFarPosition
          + " len " + bestSoFarLength);

    } // outer loop

    DiscordRecord res = new DiscordRecord(bestSoFarPosition, bestSoFarDistance,
        "pos,calls,len,rule " + bestSoFarPosition + " " + distanceCalls + " " + bestSoFarLength
            + " " + bestSoFarRule);

    res.setLength(bestSoFarLength);
    res.setRuleId(bestSoFarRule);
    res.setInfo("distance calls: " + distanceCalls);

    return res;
  }

  /**
   * Computes the normalized distance between two rule intervals, which may differ in length: the
   * longer span is PAA-reduced to the shorter length, both are z-normalized, and the Euclidean
   * distance is divided by the compared length. A span whose standard deviation is below the
   * threshold, or not a number, counts as zeros (ruling 86 of 2026-12-06), as in saxpy, jmotif-R
   * and jmotif-sax.
   *
   * @param spans the span cache of this search (holds the series and the z-norm threshold).
   * @param reference the reference interval.
   * @param candidate the candidate interval.
   * @return the normalized distance.
   * @throws Exception if PAA fails.
   */
  private static double normalizedDistance(SpanCache spans, RuleInterval reference,
      RuleInterval candidate) throws Exception {

    if (reference.getLength() < GrammarVizAnomaly.MIN_ANOMALY_CANDIDATE_LENGTH
        || candidate.getLength() < GrammarVizAnomaly.MIN_ANOMALY_CANDIDATE_LENGTH) {
      return Double.MAX_VALUE;
    }

    int refLen = reference.getEnd() - reference.getStart();
    int candLen = candidate.getEnd() - candidate.getStart();
    // the longer span is PAA-reduced to the shorter length
    int len = Math.min(refLen, candLen);

    double[] ref = spans.get(reference.getStart(), reference.getEnd(), len);
    double[] cand = spans.get(candidate.getStart(), candidate.getEnd(), len);
    return euclideanDistance(ref, cand, len) / len;
  }

  /** Cache key: span start, span end, and the length it is compared at. */
  private record SpanKey(int start, int end, int len) {
  }

  /**
   * The spans of one RRA search, each computed once. RRA compares the same grammar spans many
   * times (each (span, length) pair recurs tens of times on the test series), and the PAA and
   * z-normalization dominated the distance cost. The arithmetic is the same as computing them on
   * every call, so the distances are bit-identical. Bounded by a memory budget: once the next span
   * would exceed it, new spans are computed on every call and only stored ones are reused.
   */
  static final class SpanCache {
    /** Bytes per entry beyond the arrays' data: key, record, map node, array headers. */
    private static final long ENTRY_OVERHEAD = 128;

    private final double[] series;
    private final double threshold;
    private final double budgetBytes;
    private double usedBytes;
    private long hits;
    private long misses;
    private final HashMap<SpanKey, double[]> spans = new HashMap<SpanKey, double[]>();

    SpanCache(double[] series, double threshold, double budgetBytes) {
      this.series = series;
      this.threshold = threshold;
      this.budgetBytes = budgetBytes;
    }

    /** Lookups served from the cache, for the tests. */
    long getHits() {
      return hits;
    }

    /** Lookups that computed the span, stored or not, for the tests. */
    long getMisses() {
      return misses;
    }

    /** Spans stored, for the tests. */
    int size() {
      return spans.size();
    }

    /**
     * The span z-normalized at the compared length (PAA-reduced first when shorter); zeros when
     * its deviation is below the threshold or not a number (a NaN or infinite value in the span).
     */
    double[] get(int start, int end, int len) throws Exception {
      SpanKey key = new SpanKey(start, end, len);
      double[] span = spans.get(key);
      if (null == span) {
        misses++;
        double[] values = Arrays.copyOfRange(series, start, end);
        if (len < values.length) {
          values = tp.paa(values, len);
        }
        span = new double[len];
        znormInto(values, len, threshold, span);
        double size = 8.0 * len + ENTRY_OVERHEAD;
        if (usedBytes + size <= budgetBytes) {
          spans.put(key, span);
          usedBytes += size;
        }
      }
      else {
        hits++;
      }
      return span;
    }
  }

  private static double mean(double[] series, int len) {
    double sum = 0D;
    for (int i = 0; i < len; i++) {
      sum += series[i];
    }
    return sum / len;
  }

  /**
   * The population standard deviation by the corrected two-pass formula, var = (sum(d^2) -
   * sum(d)^2 / n) / n with d the deviations from the mean, clamped at 0. The same arithmetic as
   * jmotif-sax 2.1.0's TSProcessor.stDev. The one-pass sqrt((n*sum(x^2) - sum(x)^2) /
   * n^2) used before went negative on constant spans such as 30.4, so sqrt returned NaN and every
   * distance to the span was NaN.
   */
  static double stDev(double[] series, int len) {
    double avg = mean(series, len);
    double ss = 0D;
    double sumD = 0D;
    for (int i = 0; i < len; i++) {
      double d = series[i] - avg;
      ss = ss + d * d;
      sumD = sumD + d;
    }
    double n = len;
    return Math.sqrt(Math.max(0D, (ss - sumD * sumD / n) / n));
  }

  static void znormInto(double[] src, int len, double threshold, double[] dest) {
    double sd = stDev(src, len);
    // !(sd >= t) rather than sd < t: a NaN deviation counts as below the threshold
    if (!(sd >= threshold)) {
      Arrays.fill(dest, 0, len, 0.0);
      return;
    }
    double avg = mean(src, len);
    for (int i = 0; i < len; i++) {
      dest[i] = (src[i] - avg) / sd;
    }
  }

  private static double euclideanDistance(double[] a, double[] b, int len) {
    double sum = 0D;
    for (int i = 0; i < len; i++) {
      double d = b[i] - a[i];
      sum += d * d;
    }
    return Math.sqrt(sum);
  }

  // /**
  // * Extracts a time series subsequence corresponding to the grammar rule adjusting for its
  // length.
  // *
  // * @param series
  // * @param randomInterval
  // * @return
  // */
  // private static double[] extractSubsequence(double[] series, RuleInterval randomInterval) {
  // return Arrays.copyOfRange(series, randomInterval.getStart(), randomInterval.getEnd());
  // }

  /**
   * Maps rule id to indices of its occurrences in {@code intervals} (includes negative gap ids).
   */
  private static Map<Integer, int[]> buildRuleOccurrenceIndex(ArrayList<RuleInterval> intervals) {
    HashMap<Integer, ArrayList<Integer>> buckets = new HashMap<Integer, ArrayList<Integer>>();
    for (int j = 0; j < intervals.size(); j++) {
      Integer id = intervals.get(j).getId();
      ArrayList<Integer> bucket = buckets.get(id);
      if (null == bucket) {
        bucket = new ArrayList<Integer>(4);
        buckets.put(id, bucket);
      }
      bucket.add(j);
    }
    HashMap<Integer, int[]> index = new HashMap<Integer, int[]>(buckets.size());
    for (Map.Entry<Integer, ArrayList<Integer>> entry : buckets.entrySet()) {
      ArrayList<Integer> bucket = entry.getValue();
      int[] arr = new int[bucket.size()];
      for (int i = 0; i < bucket.size(); i++) {
        arr[i] = bucket.get(i);
      }
      index.put(entry.getKey(), arr);
    }
    return index;
  }
}
