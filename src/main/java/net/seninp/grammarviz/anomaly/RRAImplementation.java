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

/**
 * Implements RRA algorithm.
 * 
 * @author psenin
 *
 */
public class RRAImplementation {

  /** Default number of discords reported by the GUI anomaly finder. */
  public static final int DEFAULT_DISCORD_COUNT = 5;

  private static TSProcessor tp = new TSProcessor();

  /** Reusable buffers for {@link #normalizedDistance} (one set per worker thread). */
  private static final ThreadLocal<DistanceScratch> DISTANCE_SCRATCH =
      ThreadLocal.withInitial(DistanceScratch::new);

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
   * @param zNormThreshold - the normalization threshold (dstance).
   * @return Discords.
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
   * @param zNormThreshold the z-normalization threshold.
   * @param rnd the random source for the visit-order shuffle.
   * @return the discords collection.
   * @throws Exception if error occurs.
   */
  public static DiscordRecords series2RRAAnomalies(double[] series, int discordCollectionSize,
      ArrayList<RuleInterval> intervals, double zNormThreshold, Random rnd) throws Exception {

    long gStart = System.currentTimeMillis();

    // resulting discords collection
    DiscordRecords discords = new DiscordRecords();

    if (intervals.isEmpty()) {
      return discords;
    }

    // visit registry
    HashSet<Integer> registry = new HashSet<Integer>(
        discordCollectionSize * intervals.get(0).getLength() * 2);

    // we conduct the search until the number of discords is less than desired
    //
    while (discords.getSize() < discordCollectionSize) {

      LOGGER.trace(
          "currently known discords: " + discords.getSize() + " out of " + discordCollectionSize);

      long start = System.currentTimeMillis();
      DiscordRecord bestDiscord = findBestDiscordForIntervals(series, intervals, registry,
          zNormThreshold, rnd);
      long end = System.currentTimeMillis();

      // if the discord is null, or has a duplicate elsewhere (zero NN distance), stop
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
   * @param zNormThreshold normalization threshold value.
   * @return the best discord.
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
   * @param zNormThreshold normalization threshold value.
   * @param rnd the random source for the visit-order shuffle.
   * @return the best discord.
   * @throws Exception if error occurs.
   */
  public static DiscordRecord findBestDiscordForIntervals(double[] series,
      ArrayList<RuleInterval> globalIntervals, HashSet<Integer> registry, double zNormThreshold,
      Random rnd) throws Exception {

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
    HashSet<Integer> alreadyVisited = new HashSet<Integer>(256);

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

      // exclusion band [start−length, end) — neighbor skip uses start-in-set membership
      alreadyVisited.clear();
      for (int j = markStart; j < markEnd; j++) {
        alreadyVisited.add(j);
      }

      // extract the subsequence & mark visited current substring
      // double[] currentSubsequence = tp.subseriesByCopy(series, currentEntry.getStart(),
      // currentEntry.getEnd());

      // so, lets the search begin...
      double nearestNeighborDist = Double.MAX_VALUE;
      boolean doRandomSearch = true;

      // this is the first INNER LOOP
      for (int nextOccurrenceIdx : currentOccurences) {

        RuleInterval nextOccurrence = globalIntervals.get(nextOccurrenceIdx);
        int occStart = nextOccurrence.getStart();
        if (alreadyVisited.contains(occStart)) {
          continue;
        }
        alreadyVisited.add(occStart);

        // double[] occurrenceSubsequence = extractSubsequence(series, nextOccurrence);

        double dist = normalizedDistance(series, currentEntry, nextOccurrence, zNormThreshold);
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
          if (!alreadyVisited.contains(interval.getStart())) {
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

          double dist = normalizedDistance(series, currentEntry, randomInterval, zNormThreshold);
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
   * Computes the normalized distance. The whole idea is that rules map to subsequences of different
   * length.
   * 
   * @param series
   * @param reference
   * @param candidate
   * @param zNormThreshold
   * @return
   * @throws Exception
   */
  private static double normalizedDistance(double[] series, RuleInterval reference,
      RuleInterval candidate, double zNormThreshold) throws Exception {

    if (reference.getLength() < GrammarVizAnomaly.MIN_ANOMALY_CANDIDATE_LENGTH
        || candidate.getLength() < GrammarVizAnomaly.MIN_ANOMALY_CANDIDATE_LENGTH) {
      return Double.MAX_VALUE;
    }

    DistanceScratch scratch = DISTANCE_SCRATCH.get();
    scratch.loadRef(series, reference.getStart(), reference.getEnd());
    scratch.loadCand(series, candidate.getStart(), candidate.getEnd());
    double divisor = scratch.refLen;

    // if the reference is the longest, we shrink it down with PAA
    //
    if (scratch.refLen > scratch.candLen) {
      scratch.shrinkRefTo(scratch.candLen);
      divisor = scratch.candLen;
    }
    // if the candidate is longest, we shrink it with PAA too
    //
    else if (scratch.candLen > scratch.refLen) {
      scratch.shrinkCandTo(scratch.refLen);
    }

    // z-norm below threshold returns all zeros and makes unrelated segments look identical
    if (stDev(scratch.ref, scratch.refLen) < zNormThreshold
        || stDev(scratch.cand, scratch.candLen) < zNormThreshold) {
      return euclideanDistance(scratch.ref, scratch.cand, scratch.refLen) / divisor;
    }

    scratch.znormRef(zNormThreshold);
    scratch.znormCand(zNormThreshold);
    return euclideanDistance(scratch.zRef, scratch.zCand, scratch.refLen) / divisor;

  }

  /**
   * Thread-local scratch for RRA distance: window extraction, PAA shrink, and z-norm.
   */
  private static final class DistanceScratch {
    double[] ref = new double[0];
    double[] cand = new double[0];
    double[] zRef = new double[0];
    double[] zCand = new double[0];
    int refLen;
    int candLen;

    void loadRef(double[] series, int start, int end) {
      refLen = end - start;
      if (ref.length != refLen) {
        ref = new double[refLen];
      }
      System.arraycopy(series, start, ref, 0, refLen);
    }

    void loadCand(double[] series, int start, int end) {
      candLen = end - start;
      if (cand.length != candLen) {
        cand = new double[candLen];
      }
      System.arraycopy(series, start, cand, 0, candLen);
    }

    void shrinkRefTo(int paaSize) throws Exception {
      double[] paa = tp.paa(ref, paaSize);
      if (ref.length != paaSize) {
        ref = new double[paaSize];
      }
      System.arraycopy(paa, 0, ref, 0, paaSize);
      refLen = paaSize;
    }

    void shrinkCandTo(int paaSize) throws Exception {
      double[] paa = tp.paa(cand, paaSize);
      if (cand.length != paaSize) {
        cand = new double[paaSize];
      }
      System.arraycopy(paa, 0, cand, 0, paaSize);
      candLen = paaSize;
    }

    void znormRef(double threshold) {
      if (zRef.length != refLen) {
        zRef = new double[refLen];
      }
      znormInto(ref, refLen, threshold, zRef);
    }

    void znormCand(double threshold) {
      if (zCand.length != candLen) {
        zCand = new double[candLen];
      }
      znormInto(cand, candLen, threshold, zCand);
    }
  }

  private static double mean(double[] series, int len) {
    double sum = 0D;
    for (int i = 0; i < len; i++) {
      sum += series[i];
    }
    return sum / len;
  }

  private static double stDev(double[] series, int len) {
    double num0 = 0D;
    double sum = 0D;
    for (int i = 0; i < len; i++) {
      double v = series[i];
      num0 += v * v;
      sum += v;
    }
    double n = len;
    return Math.sqrt((n * num0 - sum * sum) / (n * n));
  }

  private static void znormInto(double[] src, int len, double threshold, double[] dest) {
    double sd = stDev(src, len);
    if (sd < threshold) {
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
