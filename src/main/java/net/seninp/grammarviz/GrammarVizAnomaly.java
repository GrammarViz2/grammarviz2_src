package net.seninp.grammarviz;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.gi.repair.RePairFactory;
import net.seninp.gi.repair.RePairGrammar;
import net.seninp.gi.rulepruner.ReducedGrammarSizeSorter;
import net.seninp.gi.rulepruner.ReductionSorter;
import net.seninp.gi.rulepruner.RulePruner;
import net.seninp.gi.rulepruner.RulePrunerFactory;
import net.seninp.gi.rulepruner.SampledPoint;
import net.seninp.gi.sequitur.SequiturFactory;
import net.seninp.grammarviz.anomaly.AnomalyAlgorithm;
import net.seninp.grammarviz.anomaly.RRAImplementation;
import net.seninp.grammarviz.anomaly.RRAIntervalBuilder;
import net.seninp.grammarviz.cli.CliChecks;
import net.seninp.grammarviz.cli.SaxSizeValidator;
import net.seninp.jmotif.distance.EuclideanDistance;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.SAXException;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.jmotif.sax.discord.BruteForceDiscordImplementation;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import net.seninp.jmotif.sax.discord.HOTSAXImplementation;
import net.seninp.jmotif.sax.parallel.ParallelSAXImplementation;
import net.seninp.jmotif.sax.registry.LargeWindowAlgorithm;
import net.seninp.util.NaNImputation;

/**
 * Main executable wrapping all the discord discovery methods.
 * 
 * @author psenin
 * 
 */
public class GrammarVizAnomaly {

  // locale, charset, etc
  //
  final static Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;
  private static final String CR = "\n";

  /** The -o prefix suffixes of EXPERIMENT's four RRAPRUNED runs, in run order. */
  private static final String[] EXPERIMENT_OUTPUT_SUFFIXES = { "min_grammar",
      "min_pruned_grammar", "covered_min_grammar", "covered_min_pruned_grammar" };

  // workers
  //
  private static TSProcessor tp = new TSProcessor();
  private static EuclideanDistance ed = new EuclideanDistance();

  // static block - we instantiate the logger
  //
  private static final Logger LOGGER = LoggerFactory.getLogger(GrammarVizAnomaly.class);

  /**
   * The main executable.
   * 
   * @param args The command-line params.
   * @throws Exception If error occurs.
   */
  public static void main(String[] args) throws Exception {

    GrammarVizAnomalyParameters params = new GrammarVizAnomalyParameters();
    // an argument that starts with @ is taken literally, not as a file of arguments
    JCommander jct = JCommander.newBuilder().addObject(params).expandAtSign(false).build();

    try {
      jct.parse(args);
      if (!params.help && usesPaa(GrammarVizAnomalyParameters.ALGORITHM)) {
        SaxSizeValidator.checkPaaFitsWindow(GrammarVizAnomalyParameters.SAX_WINDOW_SIZE,
            GrammarVizAnomalyParameters.SAX_PAA_SIZE);
      }
    }
    catch (ParameterException e) {
      // a bad, unknown or missing argument such as --threshold 0: one Error: line, not a stack
      // trace; with no arguments at all (-i missing) the usage follows (ruling 84)
      System.err.println("Error: " + e.getMessage());
      if (0 == args.length) {
        StringBuilder usage = new StringBuilder();
        jct.getUsageFormatter().usage(usage);
        System.err.println(usage);
      }
      System.exit(1);
    }
    if (params.help) {
      jct.usage();
      return;
    }
    // get params printed
    //
    StringBuffer sb = new StringBuffer(1024);
    sb.append(CR).append("GrammarViz2 CLI anomaly discovery").append(CR);
    sb.append("parameters:").append(CR);

    sb.append(" input file:                  ").append(GrammarVizAnomalyParameters.IN_FILE)
        .append(CR);
    sb.append(" output files prefix:         ").append(GrammarVizAnomalyParameters.OUT_FILE)
        .append(CR);

    sb.append(" Algorithm implementation:    ").append(GrammarVizAnomalyParameters.ALGORITHM)
        .append(CR);
    sb.append(" Num. of discords to report:  ").append(GrammarVizAnomalyParameters.DISCORDS_NUM)
        .append(CR);

    if (!(AnomalyAlgorithm.RRASAMPLED.equals(GrammarVizAnomalyParameters.ALGORITHM)
        || AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM))) {
      sb.append(" SAX sliding window size:     ")
          .append(GrammarVizAnomalyParameters.SAX_WINDOW_SIZE).append(CR);
    }

    if (!(AnomalyAlgorithm.BRUTEFORCE.equals(GrammarVizAnomalyParameters.ALGORITHM))) {
      if (!(AnomalyAlgorithm.RRASAMPLED.equals(GrammarVizAnomalyParameters.ALGORITHM)
          || AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM))) {
        sb.append(" SAX PAA size:                ")
            .append(GrammarVizAnomalyParameters.SAX_PAA_SIZE).append(CR);
        sb.append(" SAX alphabet size:           ")
            .append(GrammarVizAnomalyParameters.SAX_ALPHABET_SIZE).append(CR);
      }
      sb.append(" SAX numerosity reduction:    ")
          .append(GrammarVizAnomalyParameters.SAX_NR_STRATEGY).append(CR);
      sb.append(" SAX normalization threshold: ")
          .append(GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD).append(CR);
    }

    if (AnomalyAlgorithm.RRASAMPLED.equals(GrammarVizAnomalyParameters.ALGORITHM)
        || AnomalyAlgorithm.RRA.equals(GrammarVizAnomalyParameters.ALGORITHM)
        || AnomalyAlgorithm.RRAPRUNED.equals(GrammarVizAnomalyParameters.ALGORITHM)
        || AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      sb.append(" GI Algorithm:                ")
          .append(GrammarVizAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION).append(CR);
      sb.append(" RRA span cache budget, MiB:  ")
          .append(GrammarVizAnomalyParameters.SPAN_CACHE_MB).append(CR);
    }

    if (AnomalyAlgorithm.RRASAMPLED.equals(GrammarVizAnomalyParameters.ALGORITHM)
        || AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      sb.append(" Grid boundaries:             ")
          .append(GrammarVizAnomalyParameters.GRID_BOUNDARIES).append(CR);
    }

    if ((AnomalyAlgorithm.RRASAMPLED.equals(GrammarVizAnomalyParameters.ALGORITHM)
        || AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM))
        && !(Double.isNaN(GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION))) {
      sb.append(" Subsampling fraction:        ")
          .append(GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION).append(CR);
    }

    System.out.println(sb.toString());

    try {
      run();
    }
    catch (IOException | SAXException | IllegalArgumentException e) {
      // a missing input, an unwritable output, a series that is empty, NaN only, infinite
      // somewhere or shorter than the window or the grid, or a library error: one Error: line,
      // not a stack trace
      System.err.println("Error: " + e.getMessage());
      System.exit(1);
    }
  }

  /**
   * True for the algorithms that discretize with -w and -p: HOTSAX, RRA and RRAPRUNED.
   *
   * @param algorithm the -alg value.
   * @return true if the PAA size must not exceed the window size.
   */
  static boolean usesPaa(AnomalyAlgorithm algorithm) {
    return AnomalyAlgorithm.HOTSAX.equals(algorithm) || AnomalyAlgorithm.RRA.equals(algorithm)
        || AnomalyAlgorithm.RRAPRUNED.equals(algorithm);
  }

  /**
   * True for the algorithms that write the -o files: every RRA variant.
   *
   * @param algorithm the -alg value.
   * @return true if the algorithm writes the -o side files, _coverage.txt and _distances.txt.
   */
  static boolean writesOutputFiles(AnomalyAlgorithm algorithm) {
    return !(AnomalyAlgorithm.HOTSAX.equals(algorithm)
        || AnomalyAlgorithm.BRUTEFORCE.equals(algorithm));
  }

  /**
   * The -o prefix of one EXPERIMENT run.
   *
   * @param outputPrefix the -o value, empty for no side files.
   * @param suffix one of {@link #EXPERIMENT_OUTPUT_SUFFIXES}.
   * @return {@code <outputPrefix>_<suffix>}, or empty if outputPrefix is empty.
   */
  private static String experimentPrefix(String outputPrefix, String suffix) {
    return outputPrefix.isEmpty() ? "" : outputPrefix + "_" + suffix;
  }

  /**
   * Checks the files, reads the series and runs the selected algorithm.
   *
   * @throws Exception if an error occurs; the files, the series, and the window or the grid
   *     against the series are checked first, with IllegalArgumentException or IOException.
   */
  private static void run() throws Exception {

    // check the files before reading the data
    CliChecks.checkInput(GrammarVizAnomalyParameters.IN_FILE);
    String prefix = GrammarVizAnomalyParameters.OUT_FILE;
    if (!prefix.isEmpty() && writesOutputFiles(GrammarVizAnomalyParameters.ALGORITHM)) {
      if (AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
        for (String suffix : EXPERIMENT_OUTPUT_SUFFIXES) {
          String p = experimentPrefix(prefix, suffix);
          CliChecks.checkOutput(p + "_coverage.txt");
          CliChecks.checkOutput(p + "_distances.txt");
        }
      }
      else {
        CliChecks.checkOutput(prefix + "_coverage.txt");
        CliChecks.checkOutput(prefix + "_distances.txt");
      }
    }

    // read the file
    //
    LOGGER.info("Reading data ...");
    double[] series = CliChecks.readSeries(GrammarVizAnomalyParameters.IN_FILE, LOGGER);
    LOGGER.info("read " + series.length + " points from " + GrammarVizAnomalyParameters.IN_FILE);

    // check the window sizes against the series before any work
    CliChecks.checkNotEmpty(series);
    series = imputeNaN(series);
    if (AnomalyAlgorithm.RRASAMPLED.equals(GrammarVizAnomalyParameters.ALGORITHM)
        || AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      checkGridFitsSeries(toBoundaries(GrammarVizAnomalyParameters.GRID_BOUNDARIES),
          series.length, GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION);
    }
    else {
      checkWindowFitsSeries(GrammarVizAnomalyParameters.SAX_WINDOW_SIZE, series.length);
    }

    // switch logic according to the algorithm selection
    //
    if (AnomalyAlgorithm.BRUTEFORCE.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      findBruteForce(series, GrammarVizAnomalyParameters.SAX_WINDOW_SIZE,
          GrammarVizAnomalyParameters.DISCORDS_NUM,
          GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
    }
    else if (AnomalyAlgorithm.HOTSAX.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      findHotSax(series, GrammarVizAnomalyParameters.DISCORDS_NUM,
          GrammarVizAnomalyParameters.SAX_WINDOW_SIZE, GrammarVizAnomalyParameters.SAX_PAA_SIZE,
          GrammarVizAnomalyParameters.SAX_ALPHABET_SIZE,
          GrammarVizAnomalyParameters.SAX_NR_STRATEGY,
          GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
    }
    else if (AnomalyAlgorithm.RRA.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      findRRA(series, GrammarVizAnomalyParameters.SAX_WINDOW_SIZE,
          GrammarVizAnomalyParameters.SAX_PAA_SIZE, GrammarVizAnomalyParameters.SAX_ALPHABET_SIZE,
          GrammarVizAnomalyParameters.SAX_NR_STRATEGY, GrammarVizAnomalyParameters.DISCORDS_NUM,
          GrammarVizAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION,
          GrammarVizAnomalyParameters.OUT_FILE, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
    }
    else if (AnomalyAlgorithm.RRAPRUNED.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      findRRAPruned(series, GrammarVizAnomalyParameters.SAX_WINDOW_SIZE,
          GrammarVizAnomalyParameters.SAX_PAA_SIZE, GrammarVizAnomalyParameters.SAX_ALPHABET_SIZE,
          GrammarVizAnomalyParameters.SAX_NR_STRATEGY, GrammarVizAnomalyParameters.DISCORDS_NUM,
          GrammarVizAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION,
          GrammarVizAnomalyParameters.OUT_FILE, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
    }
    else if (AnomalyAlgorithm.RRASAMPLED.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      findRRASampled(series, GrammarVizAnomalyParameters.GRID_BOUNDARIES,
          GrammarVizAnomalyParameters.SAX_NR_STRATEGY, GrammarVizAnomalyParameters.DISCORDS_NUM,
          GrammarVizAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION,
          GrammarVizAnomalyParameters.OUT_FILE, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
    }
    else if (AnomalyAlgorithm.EXPERIMENT.equals(GrammarVizAnomalyParameters.ALGORITHM)) {
      findRRAExperiment(series, GrammarVizAnomalyParameters.GRID_BOUNDARIES,
          GrammarVizAnomalyParameters.SAX_NR_STRATEGY, GrammarVizAnomalyParameters.DISCORDS_NUM,
          GrammarVizAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION,
          GrammarVizAnomalyParameters.OUT_FILE, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
    }
  }

  private static void findRRAExperiment(double[] ts, String boundaries,
      NumerosityReductionStrategy saxNRStrategy, int discordsToReport, GIAlgorithm giImplementation,
      String outputPrefix, double normalizationThreshold) throws Exception {

    LOGGER.info("running RRA with experiment sampling algorithm...");
    // Date start = new Date();

    // parse the boundaries params
    int[] bounds = toBoundaries(GrammarVizAnomalyParameters.GRID_BOUNDARIES);

    ArrayList<SampledPoint> res = new ArrayList<SampledPoint>();

    // we need to use this in the loop
    RulePruner rp;
    if (GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION.isNaN()) {
      LOGGER.info("sampling on full time series length");
      rp = new RulePruner(ts);
    }
    else {
      int sampleIntervalStart = 0;
      int sampleIntervalEnd = (int) Math
          .round(ts.length * GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION);
      LOGGER.info("sampling parameters on interval [" + sampleIntervalStart + ", "
          + sampleIntervalEnd + "]");
      rp = new RulePruner(Arrays.copyOfRange(ts, sampleIntervalStart, sampleIntervalEnd));
    }

    // iterate over the grid evaluating the grammar; the maxima are inclusive, and the loop
    // variables are long so that a maximum near Integer.MAX_VALUE cannot overflow them
    //
    for (long WINDOW_SIZE = bounds[0]; WINDOW_SIZE <= bounds[1]; WINDOW_SIZE += bounds[2]) {
      for (long PAA_SIZE = bounds[3]; PAA_SIZE <= bounds[4]; PAA_SIZE += bounds[5]) {
        // check for invalid cases
        if (PAA_SIZE > WINDOW_SIZE) {
          continue;
        }
        for (long ALPHABET_SIZE = bounds[6]; ALPHABET_SIZE <= bounds[7];
            ALPHABET_SIZE += bounds[8]) {
          SampledPoint p = rp.sample((int) WINDOW_SIZE, (int) PAA_SIZE, (int) ALPHABET_SIZE,
              giImplementation, GrammarVizAnomalyParameters.SAX_NR_STRATEGY,
              GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
          res.add(p);
          ///
          ///
          ///
          ///
          // GrammarRules rules;
          // if (GIAlgorithm.SEQUITUR.equals(giImplementation)) {
          // rules = SequiturFactory.series2SequiturRules(ts, WINDOW_SIZE, PAA_SIZE, ALPHABET_SIZE,
          // GrammarVizAnomalyParameters.SAX_NR_STRATEGY,
          // GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
          // }
          // else {
          // ParallelSAXImplementation ps = new ParallelSAXImplementation();
          // SAXRecords parallelRes = ps.process(ts, 2, WINDOW_SIZE, PAA_SIZE, ALPHABET_SIZE,
          // GrammarVizAnomalyParameters.SAX_NR_STRATEGY,
          // GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
          // RePairGrammar rePairGrammar = RePairFactory.buildGrammar(parallelRes);
          // rePairGrammar.expandRules();
          // rePairGrammar.buildIntervals(parallelRes, ts, WINDOW_SIZE);
          // rules = rePairGrammar.toGrammarRulesData();
          // }
          //
          // // prune grammar' rules
          // GrammarRules prunedRulesSet = RulePrunerFactory.performPruning(ts, rules);
          //
          // // pruned intervals
          // ArrayList<RuleInterval> prunedIntervals = new ArrayList<RuleInterval>();
          //
          // // coverage intervals
          // int[] coverageArray = new int[ts.length];
          //
          // // populate all intervals with their frequency
          // for (GrammarRuleRecord rule : prunedRulesSet) {
          // if (0 == rule.ruleNumber()) {
          // continue;
          // }
          // for (RuleInterval ri : rule.getRuleIntervals()) {
          // ri.setCoverage(rule.getRuleIntervals().size());
          // ri.setId(rule.ruleNumber());
          // prunedIntervals.add(ri);
          // //
          // int startPos = ri.getStartPos();
          // int endPos = ri.getEndPos();
          // for (int j = startPos; j < endPos; j++) {
          // coverageArray[j] = coverageArray[j] + 1;
          // }
          // }
          // }
          //
          // // look for zero-covered intervals and add those to the list
          // List<RuleInterval> zeros = getZeroIntervals(coverageArray);
          // if (zeros.size() > 0) {
          // prunedIntervals.addAll(zeros);
          // }

          // // run HOTSAX with this intervals set
          // DiscordRecords discords = RRAImplementation.series2RRAAnomalies(ts, 1,
          // prunedIntervals);
          //
          // if (discords.getSize() > 0) {
          // // if the discord(s) found
          LOGGER.info("# " + WINDOW_SIZE + "," + PAA_SIZE + "," + ALPHABET_SIZE + ","
              + p.getApproxDist() + "," + p.getGrammarSize() + "," + p.getCompressedGrammarSize()
              + "," + p.getGrammarRules() + "," + p.getPrunedRules() + "," + p.getCoverage() + ","
              + p.getMaxFrequency());
          // }
          // else {
          // // no discords were discovered
          // // need to increase the granularity of discretization
          // LOGGER.info("# " + WINDOW_SIZE + "," + PAA_SIZE + "," + ALPHABET_SIZE + ","
          // + p.getApproxDist() + "," + p.getGrammarSize() + "," + p.getCompressedGrammarSize()
          // + "," + p.getCoverage() + ",-1,-1");
          // }
          ///
          ///
        }
      }
    }

    // Collections.sort(res, new ReductionSorter());
    Collections.sort(res, new GrammarSizeSorter());

    if (!hasSampledPoints(res)) {
      LOGGER.error("experiment grid produced no valid parameter samples; skipping RRA runs");
      return;
    }

    System.out.println(CR + "# GLOBALLY MIN GRAMMAR size is " + res.get(0).toString() + CR
        + "Running RRAPruned ..." + CR);

    int windowSize = res.get(0).getWindow();
    int paaSize = res.get(0).getPAA();
    int alphabetSize = res.get(0).getAlphabet();

    findRRAPruned(ts, windowSize, paaSize, alphabetSize, saxNRStrategy, discordsToReport,
        giImplementation, experimentPrefix(outputPrefix, EXPERIMENT_OUTPUT_SUFFIXES[0]),
        normalizationThreshold);

    Collections.sort(res, new ReducedGrammarSizeSorter());

    System.out.println(CR + "# GLOBALLY MIN PRUNED grammar size: " + res.get(0).toString() + CR
        + "Running RRAPruned ..." + CR);

    windowSize = res.get(0).getWindow();
    paaSize = res.get(0).getPAA();
    alphabetSize = res.get(0).getAlphabet();

    findRRAPruned(ts, windowSize, paaSize, alphabetSize, saxNRStrategy, discordsToReport,
        giImplementation, experimentPrefix(outputPrefix, EXPERIMENT_OUTPUT_SUFFIXES[1]),
        normalizationThreshold);

    double threshold = 0.99;
    ArrayList<SampledPoint> resCovered = poolAtCoverageThreshold(res, threshold);

    // Collections.sort(resCovered, new ReductionSorter());
    Collections.sort(resCovered, new GrammarSizeSorter());

    System.out.println(CR + "# COVERED ABOVE THRESHOLD MIN GRAMMAR parameters are "
        + resCovered.get(0).toString() + CR + "Running RRAPruned ..." + CR);

    windowSize = resCovered.get(0).getWindow();
    paaSize = resCovered.get(0).getPAA();
    alphabetSize = resCovered.get(0).getAlphabet();

    findRRAPruned(ts, windowSize, paaSize, alphabetSize, saxNRStrategy, discordsToReport,
        giImplementation, experimentPrefix(outputPrefix, EXPERIMENT_OUTPUT_SUFFIXES[2]),
        normalizationThreshold);

    Collections.sort(resCovered, new ReducedGrammarSizeSorter());

    System.out.println(CR + "# COVERED ABOVE THRESHOLD MIN PRUNED GRAMMAR : "
        + resCovered.get(0).toString() + CR + "Running RRAPruned ..." + CR);

    windowSize = resCovered.get(0).getWindow();
    paaSize = resCovered.get(0).getPAA();
    alphabetSize = resCovered.get(0).getAlphabet();

    findRRAPruned(ts, windowSize, paaSize, alphabetSize, saxNRStrategy, discordsToReport,
        giImplementation, experimentPrefix(outputPrefix, EXPERIMENT_OUTPUT_SUFFIXES[3]),
        normalizationThreshold);

  }

  /**
   * Finds discords in classic manner (i.e., using a trie).
   * 
   * @param ts the dataset.
   * @param boundaries the sampling boundaries.
   * @param saxNRStrategy the NR strategy to use.
   * @param discordsToReport SAX sliding window size.
   * @param giImplementation the GI algorithm to use.
   * @param outputPrefix the output prefix.
   * @param normalizationThreshold SAX normalization threshold.
   * @throws Exception if error occurs.
   */
  private static void findRRASampled(double[] ts, String boundaries,
      NumerosityReductionStrategy saxNRStrategy, int discordsToReport, GIAlgorithm giImplementation,
      String outputPrefix, double normalizationThreshold) throws Exception {

    LOGGER.info("running RRA with sampling algorithm...");
    // Date start = new Date();

    // parse the boundaries params
    int[] bounds = toBoundaries(GrammarVizAnomalyParameters.GRID_BOUNDARIES);

    // create the output file
    // BufferedWriter bw = new BufferedWriter(
    // new FileWriter(new File(GrammarVizAnomalyParameters.OUT_FILE)));
    // bw.write(OUTPUT_HEADER);

    ArrayList<SampledPoint> res = new ArrayList<SampledPoint>();

    // we need to use this in the loop
    RulePruner rp;
    if (GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION.isNaN()) {
      LOGGER.info("sampling on full time series length");
      rp = new RulePruner(ts);
    }
    else {
      int sampleIntervalStart = 0;
      int sampleIntervalEnd = (int) Math
          .round(ts.length * GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION);
      LOGGER.info("sampling parameters on interval [" + sampleIntervalStart + ", "
          + sampleIntervalEnd + "]");
      rp = new RulePruner(Arrays.copyOfRange(ts, sampleIntervalStart, sampleIntervalEnd));
    }

    // iterate over the grid evaluating the grammar; the maxima are inclusive, and the loop
    // variables are long so that a maximum near Integer.MAX_VALUE cannot overflow them
    //
    for (long WINDOW_SIZE = bounds[0]; WINDOW_SIZE <= bounds[1]; WINDOW_SIZE += bounds[2]) {
      for (long PAA_SIZE = bounds[3]; PAA_SIZE <= bounds[4]; PAA_SIZE += bounds[5]) {
        // check for invalid cases
        if (PAA_SIZE > WINDOW_SIZE) {
          continue;
        }
        for (long ALPHABET_SIZE = bounds[6]; ALPHABET_SIZE <= bounds[7];
            ALPHABET_SIZE += bounds[8]) {
          SampledPoint p = rp.sample((int) WINDOW_SIZE, (int) PAA_SIZE, (int) ALPHABET_SIZE,
              giImplementation, GrammarVizAnomalyParameters.SAX_NR_STRATEGY,
              GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD);
          res.add(p);
        }
      }
    }

    Collections.sort(res, new ReductionSorter());

    if (!hasSampledPoints(res)) {
      LOGGER.error("sampled grid produced no valid parameter samples; skipping RRA run");
      return;
    }

    System.out.println(CR + "Apparently, the best parameters are " + res.get(0).toString() + CR
        + "Running RRAPRUNED..." + CR);

    int windowSize = res.get(0).getWindow();
    int paaSize = res.get(0).getPAA();
    int alphabetSize = res.get(0).getAlphabet();

    findRRAPruned(ts, windowSize, paaSize, alphabetSize, saxNRStrategy, discordsToReport,
        giImplementation, outputPrefix, normalizationThreshold);

  }

  /**
   * Finds discords in classic manner (i.e., using a trie).
   * 
   * @param ts the dataset.
   * @param windowSize SAX int windowSize = res.get(0).getWindow(); int paaSize =
   * res.get(0).getPAA(); int alphabetSize = res.get(0).getAlphabet();
   * 
   * GrammarRules rules;
   * 
   * if (GIAlgorithm.SEQUITUR.equals(giImplementation)) { rules =
   * SequiturFactory.series2SequiturRules(ts, windowSize, paaSize, alphabetSize, saxNRStrategy,
   * normalizationThreshold); } else { ParallelSAXImplementation ps = new
   * ParallelSAXImplementation(); SAXRecords parallelRes = ps.process(ts, 2, windowSize, paaSize,
   * alphabetSize, NumerosityReductionStrategy.EXACT, normalizationThreshold); RePairGrammar
   * rePairGrammar = RePairFactory.buildGrammar(parallelRes); rePairGrammar.expandRules();
   * rePairGrammar.buildIntervals(parallelRes, ts, windowSize); rules =
   * rePairGrammar.toGrammarRulesData(); }
   * 
   * ArrayList<RuleInterval> intervals = new ArrayList<RuleInterval>();
   * 
   * // populate all intervals with their frequency // for (GrammarRuleRecord rule : rules) { // //
   * TODO: do we care about long rules? // if (0 == rule.ruleNumber() || rule.getRuleYield() > 2) {
   * if (0 == rule.ruleNumber()) { continue; } for (RuleInterval ri : rule.getRuleIntervals()) {
   * ri.setCoverage(rule.getRuleIntervals().size()); ri.setId(rule.ruleNumber()); intervals.add(ri);
   * } }
   * 
   * // get the coverage array // int[] coverageArray = new int[ts.length]; for (GrammarRuleRecord
   * rule : rules) { if (0 == rule.ruleNumber()) { continue; } ArrayList<RuleInterval> arrPos =
   * rule.getRuleIntervals(); for (RuleInterval saxPos : arrPos) { int startPos =
   * saxPos.getStartPos(); int endPos = saxPos.getEndPos(); for (int j = startPos; j < endPos; j++)
   * { coverageArray[j] = coverageArray[j] + 1; } } }
   * 
   * // look for zero-covered intervals and add those to the list // List<RuleInterval> zeros =
   * getZeroIntervals(coverageArray); if (zeros.size() > 0) { LOGGER.info( "found " + zeros.size() +
   * " intervals not covered by rules: " + intervalsToString(zeros)); intervals.addAll(zeros); }
   * else { LOGGER.info( "the whole timeseries is covered by rule intervals ..."); }
   * 
   * // run HOTSAX with this intervals set // DiscordRecords discords =
   * RRAImplementation.series2RRAAnomalies(ts, discordsToReport, intervals); Date end = new Date();
   * 
   * System.out.println(discords.toString() + CR + "Discords found in " +
   * SAXProcessor.timeToString(start.getTime(), end.getTime()) + CR);
   * 
   * // THE DISCORD SEARCH IS DONE RIGHT HERE // BELOW IS THE CODE WHICH WRITES THE CURVE AND THE
   * DISTANCE FILE ON FILESYSTEM // if (!(outputPrefix.isEmpty())) {
   * 
   * // write the coverage array // String currentPath = new File(".").getCanonicalPath();
   * BufferedWriter bw = new BufferedWriter( new FileWriter(new File(currentPath + File.separator +
   * outputPrefix + "_coverage.txt"))); for (int i : coverageArray) { bw.write(i + "\n"); }
   * bw.close();
   * 
   * Collections.sort(intervals, new Comparator<RuleInterval>() { public int compare(RuleInterval
   * c1, RuleInterval c2) { if (c1.getStartPos() > c2.getStartPos()) { return 1; } else if
   * (c1.getStartPos() < c2.getStartPos()) { return -1; } return 0; } });
   * 
   * // now lets find all the distances to non-self match // double[] distances = new
   * double[ts.length]; double[] widths = new double[ts.length];
   * 
   * for (RuleInterval ri : intervals) {
   * 
   * int ruleStart = ri.getStartPos(); int ruleEnd = ruleStart + ri.getLength(); int window =
   * ruleEnd - ruleStart;
   * 
   * double[] cw = tp.subseriesByCopy(ts, ruleStart, ruleStart + window);
   * 
   * double cwNNDist = Double.MAX_VALUE;
   * 
   * // this effectively finds the furthest hit // for (int j = 0; j < ts.length - window - 1; j++)
   * { if (Math.abs(ruleStart - j) > window) { double[] currentSubsequence = tp.subseriesByCopy(ts,
   * j, j + window); double dist = ed.distance(cw, currentSubsequence); if (dist < cwNNDist) {
   * cwNNDist = dist; } } }
   * 
   * distances[ruleStart] = cwNNDist; widths[ruleStart] = ri.getLength(); }
   * 
   * bw = new BufferedWriter( new FileWriter(new File(currentPath + File.separator + outputPrefix +
   * "_distances.txt"))); for (int i = 0; i < distances.length; i++) { bw.write(i + "," +
   * distances[i] + "," + widths[i] + "\n"); } bw.close(); } sliding window size.
   * @param paaSize SAX PAA size.
   * @param alphabetSize SAX alphabet size.
   * @param saxNRStrategy the NR strategy to use.
   * @param discordsToReport SAX sliding window size.
   * @param giImplementation the GI algorithm to use.
   * @param outputPrefix the output prefix.
   * @param normalizationThreshold SAX normalization threshold.
   * @throws Exception if error occurs.
   */
  private static void findRRAPruned(double[] ts, int windowSize, int paaSize, int alphabetSize,
      NumerosityReductionStrategy saxNRStrategy, int discordsToReport, GIAlgorithm giImplementation,
      String outputPrefix, double normalizationThreshold) throws Exception {

    LOGGER.info("running RRA with pruning algorithm, building the grammar ...");
    long start = System.currentTimeMillis();

    GrammarRules rules;

    if (GIAlgorithm.SEQUITUR.equals(giImplementation)) {
      rules = SequiturFactory.series2SequiturRules(ts, windowSize, paaSize, alphabetSize,
          saxNRStrategy, normalizationThreshold);
    }
    else {
      ParallelSAXImplementation ps = new ParallelSAXImplementation();
      SAXRecords parallelRes;
      try {
        parallelRes = ps.process(ts, 2, windowSize, paaSize, alphabetSize, saxNRStrategy,
            normalizationThreshold);
      }
      finally {
        // the pool threads are not daemons and would keep the JVM alive after main returns
        ps.shutdown();
      }
      RePairGrammar rePairGrammar = RePairFactory.buildGrammar(parallelRes);
      rePairGrammar.expandRules();
      rePairGrammar.buildIntervals(parallelRes, ts, windowSize);
      rules = rePairGrammar.toGrammarRulesData();
    }
    LOGGER.info(rules.size() + " rules inferred in "
        + SAXProcessor.timeToString(start, System.currentTimeMillis()) + ", pruning ...");

    // prune grammar' rules
    //
    GrammarRules prunedRulesSet = RulePrunerFactory.performPruning(ts, rules);
    LOGGER.info(
        "finished pruning in " + SAXProcessor.timeToString(start, System.currentTimeMillis())
            + ", keeping " + prunedRulesSet.size() + " rules for anomaly discovery ...");

    RRAIntervalBuilder.BuildResult built = RRAIntervalBuilder.buildFromGrammarRules(prunedRulesSet,
        ts.length, windowSize, paaSize);
    ArrayList<RuleInterval> intervals = built.getIntervals();
    int[] coverageArray = built.getCoverageArray();

    if (!built.getZeroIntervals().isEmpty()) {
      LOGGER.info("found " + built.getZeroIntervals().size()
          + " uncovered gap(s) long enough to be RRA candidates: "
          + intervalsToString(built.getZeroIntervals()));
    }
    else {
      LOGGER.info(noUncoveredCandidateMessage(coverageArray));
    }

    // run RRA with this intervals set
    DiscordRecords discords = RRAImplementation.series2RRAAnomalies(ts, discordsToReport, intervals,
        normalizationThreshold, new Random(0), GrammarVizAnomalyParameters.SPAN_CACHE_MB);
    long end = System.currentTimeMillis();

    System.out.println(discords.toString() + CR + "Discords found in "
        + SAXProcessor.timeToString(start, end) + CR);

    // THE DISCORD SEARCH IS DONE RIGHT HERE
    if (!(outputPrefix.isEmpty())) {
      writeSideFiles(outputPrefix, ts, coverageArray, intervals);
    }
  }

  /**
   * Writes {@code <outputPrefix>_coverage.txt}, the rule coverage of each point, and
   * {@code <outputPrefix>_distances.txt}, one line {@code position,distance,length} per point: the
   * Euclidean distance from the interval that starts there to its nearest neighbour more than a
   * window away, and the interval's length. A point where no interval starts, or whose intervals
   * have no such neighbour, gets {@code 0.0,0.0}; of several intervals that share a start, the
   * one with the largest distance is written, of equal distances the first in the list. Sorts
   * {@code intervals} by start, keeping the list order of equal starts.
   *
   * @param outputPrefix the file prefix.
   * @param ts the time series.
   * @param coverageArray per-point rule coverage counts.
   * @param intervals the candidate intervals.
   * @throws Exception if computing distances or writing fails.
   */
  static void writeSideFiles(String outputPrefix, double[] ts, int[] coverageArray,
      List<RuleInterval> intervals) throws Exception {

    try (BufferedWriter bw = new BufferedWriter(
        new FileWriter(new File(outputPrefix + "_coverage.txt"), StandardCharsets.UTF_8))) {
      for (int i : coverageArray) {
        bw.write(i + "\n");
      }
    }

    intervals.sort(Comparator.comparingInt(RuleInterval::getStart));

    double[] distances = new double[ts.length];
    double[] widths = new double[ts.length];

    for (RuleInterval ri : intervals) {

      int ruleStart = ri.getStart();
      int window = ri.getLength();

      double[] cw = tp.subseriesByCopy(ts, ruleStart, ruleStart + window);

      double cwNNDist = Double.MAX_VALUE;

      for (int j = 0; j <= ts.length - window; j++) {
        if (Math.abs(ruleStart - j) > window) {
          double[] currentSubsequence = tp.subseriesByCopy(ts, j, j + window);
          double dist = ed.distance(cw, currentSubsequence);
          if (dist < cwNNDist) {
            cwNNDist = dist;
          }
        }
      }

      // no neighbour more than a window away: nothing to write; of several intervals that
      // share a start, the one farthest from its neighbour is written
      if (cwNNDist < Double.MAX_VALUE
          && (0 == widths[ruleStart] || cwNNDist > distances[ruleStart])) {
        distances[ruleStart] = cwNNDist;
        widths[ruleStart] = ri.getLength();
      }
    }

    try (BufferedWriter bw = new BufferedWriter(
        new FileWriter(new File(outputPrefix + "_distances.txt"), StandardCharsets.UTF_8))) {
      for (int i = 0; i < distances.length; i++) {
        bw.write(i + "," + distances[i] + "," + widths[i] + "\n");
      }
    }
  }

  /**
   * Finds discords in classic manner (i.e., using a trie).
   * 
   * @param ts the dataset.
   * @param windowSize SAX sliding window size.
   * @param paaSize SAX PAA size.
   * @param alphabetSize SAX alphabet size.
   * @param saxNRStrategy the NR strategy to use.
   * @param discordsToReport SAX sliding window size.
   * @param giImplementation the GI algorithm to use.
   * @param outputPrefix the output prefix.
   * @param normalizationThreshold SAX normalization threshold.
   * @throws Exception if error occurs.
   */
  private static void findRRA(double[] ts, int windowSize, int paaSize, int alphabetSize,
      NumerosityReductionStrategy saxNRStrategy, int discordsToReport, GIAlgorithm giImplementation,
      String outputPrefix, double normalizationThreshold) throws Exception {

    LOGGER.info("running RRA algorithm...");
    long start = System.currentTimeMillis();

    // [1] get the grammar induced
    //
    GrammarRules rules;

    if (GIAlgorithm.SEQUITUR.equals(giImplementation)) {
      rules = SequiturFactory.series2SequiturRules(ts, windowSize, paaSize, alphabetSize,
          saxNRStrategy, normalizationThreshold);
      long end = System.currentTimeMillis();
      LOGGER.info(rules.size() + " Sequitur rules inferred in "
          + SAXProcessor.timeToString(start, end));
    }
    else {
      ParallelSAXImplementation ps = new ParallelSAXImplementation();
      SAXRecords parallelRes;
      try {
        parallelRes = ps.process(ts, 2, windowSize, paaSize, alphabetSize, saxNRStrategy,
            normalizationThreshold);
      }
      finally {
        // the pool threads are not daemons and would keep the JVM alive after main returns
        ps.shutdown();
      }
      RePairGrammar rePairGrammar = RePairFactory.buildGrammar(parallelRes);
      rePairGrammar.expandRules();
      rePairGrammar.buildIntervals(parallelRes, ts, windowSize);
      rules = rePairGrammar.toGrammarRulesData();
      long end = System.currentTimeMillis();
      LOGGER.info(rules.size() + " RePair rules inferred in "
          + SAXProcessor.timeToString(start, end));
    }

    RRAIntervalBuilder.BuildResult built = RRAIntervalBuilder.buildFromGrammarRules(rules,
        ts.length, windowSize, paaSize);
    ArrayList<RuleInterval> intervals = built.getIntervals();
    int[] coverageArray = built.getCoverageArray();

    if (!built.getZeroIntervals().isEmpty()) {
      LOGGER.info("found " + built.getZeroIntervals().size()
          + " uncovered gap(s) long enough to be RRA candidates: "
          + intervalsToString(built.getZeroIntervals()));
    }
    else {
      LOGGER.info(noUncoveredCandidateMessage(coverageArray));
    }

    // run RRA with this intervals set
    DiscordRecords discords = RRAImplementation.series2RRAAnomalies(ts, discordsToReport, intervals,
        normalizationThreshold, new Random(0), GrammarVizAnomalyParameters.SPAN_CACHE_MB);
    long end = System.currentTimeMillis();

    System.out.println(discords.toString() + CR + discords.getSize() + " discords found in "
        + SAXProcessor.timeToString(start, end) + CR);

    // THE DISCORD SEARCH IS DONE RIGHT HERE
    if (!(outputPrefix.isEmpty())) {
      writeSideFiles(outputPrefix, ts, coverageArray, intervals);
    }
  }

  /**
   * Procedure of finding brute-force discords.
   * 
   * @param ts timeseries to use
   * @param windowSize the sliding window size.
   * @param discordsToReport num of discords to report.
   * @param nThreshold the z-Normlization threshold value.
   * @throws Exception if error occurs.
   */
  private static void findBruteForce(double[] ts, int windowSize, int discordsToReport,
      double nThreshold) throws Exception {

    LOGGER.info("running brute force algorithm...");

    long start = System.currentTimeMillis();
    DiscordRecords discords = BruteForceDiscordImplementation.series2BruteForceDiscords(ts,
        windowSize, discordsToReport, new LargeWindowAlgorithm(), nThreshold);
    long end = System.currentTimeMillis();

    System.out.println(CR + discords.toString() + CR + discords.getSize() + " discords found in "
        + SAXProcessor.timeToString(start, end) + CR);
  }

  /**
   * Finds discords using a hash-backed magic array.
   * 
   * @param ts the dataset.
   * @param discordsToReport SAX sliding window size.
   * @param windowSize SAX sliding window size.
   * @param paaSize SAX PAA size.
   * @param alphabetSize SAX alphabet size. * @param saxNRStrategy the NR strategy to use.
   * @param normalizationThreshold SAX normalization threshold.
   * @throws Exception if error occurs.
   */
  private static void findHotSax(double[] ts, int discordsToReport, int windowSize, int paaSize,
      int alphabetSize, NumerosityReductionStrategy saxNRStrategy, double normalizationThreshold)
      throws Exception {

    LOGGER.info("running HOT SAX hashtable-based algorithm...");

    long start = System.currentTimeMillis();
    DiscordRecords discords = HOTSAXImplementation.series2Discords(ts, discordsToReport, windowSize,
        paaSize, alphabetSize, saxNRStrategy, normalizationThreshold);
    long end = System.currentTimeMillis();

    System.out.println(CR + discords.toString() + CR + discords.getSize() + " discords found in "
        + SAXProcessor.timeToString(start, end) + CR);

  }

  /**
   * Makes a zeroed interval to appear nicely in output.
   * 
   * @param zeros the list of zeros.
   * @return the intervals list as a string.
   */
  private static String intervalsToString(List<RuleInterval> zeros) {
    StringBuilder sb = new StringBuilder();
    for (RuleInterval i : zeros) {
      sb.append(i.toString()).append(",");
    }
    return sb.toString();
  }

  /** Minimum subsequence length for RRA anomaly candidates (shorter intervals cannot be z-normalized). */
  public static final int MIN_ANOMALY_CANDIDATE_LENGTH = 2;

  /**
   * Returns {@code true} when the sampled-parameter list contains at least one grid point.
   *
   * @param res sampled grid results.
   * @return whether RRA CLI paths can safely read {@code res.get(0)}.
   */
  static boolean hasSampledPoints(ArrayList<SampledPoint> res) {
    return res != null && !res.isEmpty();
  }

  /**
   * Returns sampled points whose pruned coverage meets {@code threshold}. When none qualify,
   * returns a copy of the full pool (same fallback as the GUI parameter guesser).
   *
   * @param res all sampled grid points.
   * @param threshold minimal pruned coverage (typically 0.99).
   * @return filtered pool, never {@code null}; may be empty only when {@code res} is empty.
   */
  static ArrayList<SampledPoint> poolAtCoverageThreshold(ArrayList<SampledPoint> res,
      double threshold) {
    if (!hasSampledPoints(res)) {
      return res;
    }
    ArrayList<SampledPoint> covered = new ArrayList<SampledPoint>();
    for (SampledPoint p : res) {
      if (p.getCoverage() >= threshold) {
        covered.add(p);
      }
    }
    if (covered.isEmpty()) {
      LOGGER.warn("no parameter set reached cover threshold " + threshold + " over " + res.size()
          + " samples; falling back to full sample pool");
      return new ArrayList<SampledPoint>(res);
    }
    return covered;
  }

  /**
   * Returns {@code true} when the interval id marks an uncovered gap (negative sentinel ids).
   *
   * @param interval the candidate interval.
   * @return whether this interval represents uncovered time series.
   */
  public static boolean isUncoveredInterval(RuleInterval interval) {
    return interval.getId() < 0;
  }

  /**
   * Returns {@code true} when the interval is long enough for meaningful distance computation.
   *
   * @param interval the candidate interval.
   * @return whether the interval should participate in RRA search.
   */
  public static boolean isViableAnomalyCandidate(RuleInterval interval) {
    return interval.getLength() >= MIN_ANOMALY_CANDIDATE_LENGTH;
  }

  /**
   * Minimum uncovered-gap length for RRA (matches saxpy / jmotif-R {@code max(2, paa_size)}).
   *
   * @param paaSize PAA size from the SAX discretization.
   * @return minimum run length for synthetic zero-coverage candidates.
   */
  public static int minUncoveredGapLength(int paaSize) {
    return Math.max(MIN_ANOMALY_CANDIDATE_LENGTH, paaSize);
  }

  /**
   * Formats a grammar rule id for GUI display; negative ids are uncovered-gap sentinels.
   *
   * @param ruleId the rule id stored in a discord record.
   * @return a human-readable label.
   */
  public static String formatRuleIdForDisplay(int ruleId) {
    if (ruleId < 0) {
      return "uncovered gap #" + (-ruleId);
    }
    return String.valueOf(ruleId);
  }

  /**
   * Drops uncovered gaps shorter than {@link #minUncoveredGapLength(int)}; a gap that starts at
   * point 0 or reaches the last point must also be at least {@code windowSize} long. A short gap
   * at a series end, compared with longer spans resampled to its length, looks far from
   * everything and would otherwise rank as the top discord.
   *
   * @param zeroIntervals intervals returned by {@link #getZeroIntervals(int[])}.
   * @param seriesLength length of the original time series.
   * @param windowSize SAX sliding window size; 0 (chunking) gives the series ends the interior
   *     minimum.
   * @param paaSize PAA size from the SAX discretization.
   * @return filtered list suitable for RRA.
   */
  public static List<RuleInterval> filterZeroIntervalsForAnomalySearch(
      List<RuleInterval> zeroIntervals, int seriesLength, int windowSize, int paaSize) {
    int minLen = minUncoveredGapLength(paaSize);
    int minLenAtEitherEnd = Math.max(minLen, windowSize);
    ArrayList<RuleInterval> res = new ArrayList<RuleInterval>(zeroIntervals.size());
    for (RuleInterval interval : zeroIntervals) {
      boolean touchesEnd = interval.getStart() == 0 || interval.getEnd() == seriesLength;
      if (interval.getLength() >= (touchesEnd ? minLenAtEitherEnd : minLen)) {
        res.add(interval);
      }
    }
    return res;
  }

  /**
   * The log line for a grammar walk that left no uncovered gap as an RRA candidate.
   *
   * @param coverageArray per-point rule coverage.
   * @return the sentence saying that every point is covered, or that no uncovered gap is long
   *     enough.
   */
  public static String noUncoveredCandidateMessage(int[] coverageArray) {
    if (getZeroIntervals(coverageArray).isEmpty()) {
      return "the whole timeseries is covered by rule intervals ...";
    }
    return "no uncovered gap is long enough to be an RRA candidate ...";
  }

  /**
   * Run a quick scan along the timeseries coverage to find a zeroed intervals.
   * 
   * @param coverageArray the coverage to analyze.
   * @return set of zeroed intervals (if found).
   */
  public static List<RuleInterval> getZeroIntervals(int[] coverageArray) {
    ArrayList<RuleInterval> res = new ArrayList<RuleInterval>();
    int start = -1;
    boolean inInterval = false;
    int intervalsCounter = -1;
    for (int i = 0; i < coverageArray.length; i++) {
      if (0 == coverageArray[i] && !inInterval) {
        start = i;
        inInterval = true;
      }
      if (coverageArray[i] > 0 && inInterval) {
        res.add(new RuleInterval(intervalsCounter, start, i, 0));
        inInterval = false;
        intervalsCounter--;
      }
    }
    if (inInterval) {
      res.add(new RuleInterval(intervalsCounter, start, coverageArray.length, 0));
    }
    return res;
  }

  /**
   * Converts a param string to boundaries array and checks that the grid it describes can be
   * sampled: every step is positive, the window minimum is at least 2 and the PAA minimum at least
   * 1, no minimum exceeds its maximum, every alphabet size the grid visits is in 2..20, the range
   * NormalAlphabet supports, and the PAA minimum does not exceed the largest window size, since
   * the grid skips a PAA size larger than the window. The maxima are inclusive, so a minimum
   * equal to its maximum gives one value.
   * 
   * @param str nine whitespace-separated integers, Wmin Wmax Wstep Pmin Pmax Pstep Amin Amax Astep.
   * @return the nine integers.
   * @throws IllegalArgumentException if the string is malformed or the grid is invalid.
   */
  static int[] toBoundaries(String str) {
    if (str == null) {
      throw new IllegalArgumentException(
          "the grid boundaries must be 9 whitespace-separated integers, got null");
    }
    String[] split = str.trim().split("\\s+");
    if (split.length != 9) {
      throw new IllegalArgumentException(
          "the grid boundaries must contain exactly 9 whitespace-separated integers, got "
              + split.length + ": \"" + str + "\"");
    }
    int[] res = new int[9];
    for (int i = 0; i < 9; i++) {
      try {
        res[i] = Integer.parseInt(split[i]);
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException(
            "grid boundary #" + (i + 1) + " is not an integer: \"" + split[i] + "\"", e);
      }
    }
    String[] names = { "window", "PAA", "alphabet" };
    // the same checks, in the same order, as jMotif/GI's GridBoundariesValidator
    int[] lowest = { 2, 1 };
    for (int k = 0; k < 3; k++) {
      int min = res[3 * k];
      int max = res[3 * k + 1];
      int step = res[3 * k + 2];
      if (step <= 0) {
        // a step of 0 or less never reaches the maximum: the grid loop would not end
        throw new IllegalArgumentException(
            "the " + names[k] + " step must be positive, got " + step + ": \"" + str + "\"");
      }
      // the alphabet's lower bound is checked below, with its upper bound
      if (k < 2 && min < lowest[k]) {
        throw new IllegalArgumentException("the " + names[k] + " minimum must be at least "
            + lowest[k] + ", got " + min + ": \"" + str + "\"");
      }
      if (min > max) {
        throw new IllegalArgumentException("the " + names[k] + " minimum " + min
            + " exceeds its maximum " + max + ": \"" + str + "\"");
      }
    }
    int aMin = res[6];
    int aLast = lastVisited(aMin, res[7], res[8]);
    if (aMin < 2 || aLast > 20) {
      throw new IllegalArgumentException("the grid visits alphabet sizes " + aMin + ".." + aLast
          + ", outside 2..20, the range NormalAlphabet supports: \"" + str + "\"");
    }
    int wLast = lastVisited(res[0], res[1], res[2]);
    if (res[3] > wLast) {
      // every PAA size exceeds every window size, and the grid skips each such pair
      throw new IllegalArgumentException("the PAA minimum " + res[3]
          + " exceeds the largest window size " + wLast + ", so the grid samples no point: \""
          + str + "\"");
    }
    return res;
  }

  /**
   * The last value a grid loop {@code for (v = min; v <= max; v += step)} visits.
   *
   * @param min the minimum, at most max.
   * @param max the inclusive maximum.
   * @param step the step, positive.
   * @return the largest value visited.
   */
  static int lastVisited(int min, int max, int step) {
    // long: max - min overflows an int when min is negative and max large
    return (int) (min + ((long) max - min) / step * step);
  }

  /**
   * The number of points the parameters are sampled on: the whole series, or the first
   * round(length * fraction) points with --subsample.
   *
   * @param seriesLength the length of the series.
   * @param fraction the --subsample fraction, NaN if not set.
   * @return the sample length.
   */
  static int sampleLength(int seriesLength, double fraction) {
    if (Double.isNaN(fraction)) {
      return seriesLength;
    }
    return (int) Math.round(seriesLength * fraction);
  }

  /**
   * Checks the sampling grid against the loaded series: the series must not be empty,
   * --subsample must keep at least one point, and no window the grid visits may be longer than
   * the sample. The checks, their order and their messages are jMotif/GI's
   * (GridBoundariesValidator.checkGridFitsSeries).
   *
   * @param bounds the grid, as {@link #toBoundaries(String)} returns it.
   * @param seriesLength the length of the series.
   * @param fraction the --subsample fraction, NaN if not set.
   * @throws IllegalArgumentException if the series or the sample is empty or a window does not
   *     fit the sample.
   */
  static void checkGridFitsSeries(int[] bounds, int seriesLength, double fraction) {
    if (seriesLength == 0) {
      // before --subsample's check, whose message would name a fraction that may not be set
      throw new IllegalArgumentException("the series is empty");
    }
    int sample = sampleLength(seriesLength, fraction);
    if (sample == 0) {
      throw new IllegalArgumentException(
          "--subsample " + fraction + " keeps 0 of the " + seriesLength + " points");
    }
    int wLast = lastVisited(bounds[0], bounds[1], bounds[2]);
    if (wLast > sample) {
      String of = Double.isNaN(fraction) ? "the series length " + seriesLength
          : "the " + sample + (sample == 1 ? " point" : " points") + " --subsample " + fraction
              + " keeps of " + seriesLength;
      throw new IllegalArgumentException(
          "the grid visits window sizes up to " + wLast + ", which exceeds " + of);
    }
  }

  /**
   * Replaces the NaN values of the series read by linear interpolation, before any other work,
   * and logs how many there were.
   *
   * @param series the series read.
   * @return the series with every NaN replaced.
   * @throws IllegalArgumentException if every value is NaN.
   */
  static double[] imputeNaN(double[] series) {
    int nanCount = NaNImputation.countNaN(series);
    if (nanCount == 0) {
      return series;
    }
    double[] res = NaNImputation.interpolateNaN(series);
    LOGGER.info("replaced " + nanCount + " NaN values by linear interpolation");
    return res;
  }

  /**
   * Checks the sliding window of BRUTEFORCE, HOTSAX, RRA and RRAPRUNED against the loaded series.
   *
   * @param window the -w window size.
   * @param seriesLength the length of the series.
   * @throws IllegalArgumentException if the window is longer than the series.
   */
  static void checkWindowFitsSeries(int window, int seriesLength) {
    if (window > seriesLength) {
      throw new IllegalArgumentException(
          "the window size " + window + " exceeds the series length " + seriesLength);
    }
  }

  /**
   * Checks the --subsample fraction: NaN (not set) or a value in (0, 1]. The command line
   * refuses a typed NaN too, see {@link GrammarVizAnomalyParameters.SubsampleFraction}.
   *
   * @param fraction the fraction of the series the parameters are sampled on.
   * @throws IllegalArgumentException if the fraction is outside (0, 1].
   */
  static void checkSubsamplingFraction(double fraction) {
    // above 1 Arrays.copyOfRange pads the sample with zeros; 0 or less leaves nothing to sample
    if (!Double.isNaN(fraction) && !(fraction > 0 && fraction <= 1)) {
      throw new IllegalArgumentException(
          "--subsample must be a fraction in (0, 1], got " + fraction);
    }
  }
}
