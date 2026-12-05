package net.seninp.grammarviz.cli;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.rulepruner.RulePrunerFactory;
import net.seninp.gi.sequitur.SAXRule;
import net.seninp.gi.sequitur.SequiturFactory;
import net.seninp.jmotif.sax.SAXException;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.TSProcessor;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.jmotif.sax.parallel.ParallelSAXImplementation;
import net.seninp.util.NaNImputation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * CLI for SAX + Sequitur rules production and pruning.
 */
public class TS2SequiturGrammar {

  private static Logger consoleLogger = LoggerFactory.getLogger(TS2SequiturGrammar.class);
  private static final String NEWLINE = System.lineSeparator();

  private static TSProcessor tp = new TSProcessor();
  private static NormalAlphabet na = new NormalAlphabet();
  private static SAXProcessor sp = new SAXProcessor();
  private static ParallelSAXImplementation psax = new ParallelSAXImplementation();

  public static void main(String[] args) throws Exception {
    boolean run = false;
    try {
      run = parseArgs(args);
    }
    catch (ParameterException e) {
      // a bad argument such as --threshold 0: print the reason, not a stack trace
      System.err.println(e.getMessage());
      System.exit(1);
    }
    if (!run) {
      return;
    }
    try {
      double[] series;
      try {
        series = imputeNaN(readTimeSeries());
      }
      catch (IllegalArgumentException e) {
        // a series of NaN only: print the reason, not a stack trace
        System.err.println(e.getMessage());
        System.exit(1);
        return;
      }
      SAXRecords saxData = discretize(series);
      String str = saxData.getSAXString(" ");
      GrammarRules rules = inferGrammarRules(series, saxData, str);

      if (TS2GrammarParameters.PRUNE_RULES) {
        consoleLogger.info("Pruning rules ...");
        rules = RulePrunerFactory.performPruning(series, rules);
      }

      consoleLogger.info("Producing the output ...");
      new RulesWriter(TS2GrammarParameters.OUT_FILE).write(rules);
    }
    finally {
      // the parallel SAX pool threads are not daemons and would keep the JVM alive
      psax.shutdown();
    }
  }

  /**
   * Parses the command line.
   *
   * @param args the command-line arguments.
   * @return true to run the conversion; false when only the usage text was printed (no
   *     arguments, or --help).
   */
  static boolean parseArgs(String[] args) {
    TS2GrammarParameters params = new TS2GrammarParameters();
    // an argument that starts with @ is taken literally, not as a file of arguments
    JCommander jct = JCommander.newBuilder().addObject(params).expandAtSign(false).build();

    if (0 == args.length) {
      jct.usage();
      return false;
    }
    jct.parse(args);
    if (params.help) {
      jct.usage();
      return false;
    }
    checkOutputFile(TS2GrammarParameters.OUT_FILE);
    logParams();
    return true;
  }

  /**
   * Checks, before the data are read, that the output file can be created: RulesWriter logs a
   * failed write and returns, so the CLI would otherwise exit 0 without an output.
   *
   * @param outFile the -o file name.
   * @throws ParameterException if the file is a directory or its directory does not exist or is
   *     not writable.
   */
  static void checkOutputFile(String outFile) {
    File file = new File(outFile).getAbsoluteFile();
    File dir = file.getParentFile();
    String reason = null;
    if (file.isDirectory()) {
      reason = "it is a directory";
    }
    else if (dir == null || !dir.isDirectory()) {
      reason = "the directory " + dir + " does not exist";
    }
    else if (!Files.isWritable(dir.toPath())) {
      reason = "the directory " + dir + " is not writable";
    }
    if (reason != null) {
      throw new ParameterException("cannot write the output file " + outFile + ": " + reason);
    }
  }

  private static void logParams() {
    String output = "GrammarViz2 CLI converter v.1" + NEWLINE + "parameters:" + NEWLINE
        + "  input file:                  " + TS2GrammarParameters.IN_FILE + NEWLINE
        + "  output file:                 " + TS2GrammarParameters.OUT_FILE + NEWLINE
        + "  SAX sliding window size:     " + TS2GrammarParameters.SAX_WINDOW_SIZE + NEWLINE
        + "  SAX PAA size:                " + TS2GrammarParameters.SAX_PAA_SIZE + NEWLINE
        + "  SAX alphabet size:           " + TS2GrammarParameters.SAX_ALPHABET_SIZE + NEWLINE
        + "  SAX numerosity reduction:    " + TS2GrammarParameters.SAX_NR_STRATEGY + NEWLINE
        + "  SAX normalization threshold: " + TS2GrammarParameters.SAX_NORM_THRESHOLD + NEWLINE
        + "  Pruning rules:               " + TS2GrammarParameters.PRUNE_RULES + NEWLINE + NEWLINE;

    consoleLogger.info(output);
  }

  private static GrammarRules inferGrammarRules(double[] series, SAXRecords saxData, String str)
      throws Exception {
    consoleLogger.info("Inferring Sequitur grammar ...");
    SAXRule grammar = SequiturFactory.runSequitur(str);

    consoleLogger.info("Collecting stats ...");
    GrammarRules rules = grammar.toGrammarRulesData();

    SequiturFactory.updateRuleIntervals(rules, saxData, true, series,
        TS2GrammarParameters.SAX_WINDOW_SIZE, TS2GrammarParameters.SAX_PAA_SIZE);
    return rules;
  }

  private static SAXRecords discretize(double[] series) throws SAXException {
    consoleLogger.info("Performing SAX conversion ...");
    if (TS2GrammarParameters.NUM_WORKERS <= 1) {
      return sp.ts2saxViaWindow(series, TS2GrammarParameters.SAX_WINDOW_SIZE,
          TS2GrammarParameters.SAX_PAA_SIZE, na.getCuts(TS2GrammarParameters.SAX_ALPHABET_SIZE),
          TS2GrammarParameters.SAX_NR_STRATEGY, TS2GrammarParameters.SAX_NORM_THRESHOLD);
    }
    else {
      return psax.process(series, TS2GrammarParameters.NUM_WORKERS,
          TS2GrammarParameters.SAX_WINDOW_SIZE, TS2GrammarParameters.SAX_PAA_SIZE,
          TS2GrammarParameters.SAX_ALPHABET_SIZE, TS2GrammarParameters.SAX_NR_STRATEGY,
          TS2GrammarParameters.SAX_NORM_THRESHOLD);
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
    consoleLogger.info("replaced " + nanCount + " NaN values by linear interpolation");
    return res;
  }

  private static double[] readTimeSeries() throws SAXException, IOException {
    consoleLogger.info("Reading data ...");
    double[] series = tp.readTS(TS2GrammarParameters.IN_FILE, 0);
    consoleLogger.info("read " + series.length + " points from " + TS2GrammarParameters.IN_FILE);
    return series;
  }
}
