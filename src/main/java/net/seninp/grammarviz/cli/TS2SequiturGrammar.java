package net.seninp.grammarviz.cli;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.rulepruner.RulePrunerFactory;
import net.seninp.gi.sequitur.SAXRule;
import net.seninp.gi.sequitur.SequiturFactory;
import net.seninp.jmotif.sax.SAXException;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.jmotif.sax.parallel.ParallelSAXImplementation;
import net.seninp.util.NaNImputation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * CLI for SAX + Sequitur rules production and pruning.
 */
public class TS2SequiturGrammar {

  private static Logger consoleLogger = LoggerFactory.getLogger(TS2SequiturGrammar.class);
  private static final String NEWLINE = System.lineSeparator();

  private static NormalAlphabet na = new NormalAlphabet();
  private static SAXProcessor sp = new SAXProcessor();
  private static ParallelSAXImplementation psax = new ParallelSAXImplementation();

  public static void main(String[] args) throws Exception {
    boolean run = false;
    try {
      run = parseArgs(args);
    }
    catch (ParameterException e) {
      // a bad, unknown or missing argument such as --threshold 0: one Error: line, not a stack
      // trace
      System.err.println("Error: " + e.getMessage());
      System.exit(1);
    }
    if (!run) {
      return;
    }
    try {
      convert();
    }
    catch (IOException | SAXException | IllegalArgumentException e) {
      // a missing input, an unwritable output, a series that is empty, NaN only, infinite
      // somewhere or shorter than the window, or a library error: one Error: line, not a stack
      // trace
      System.err.println("Error: " + e.getMessage());
      System.exit(1);
    }
    finally {
      // the parallel SAX pool threads are not daemons and would keep the JVM alive
      psax.shutdown();
    }
  }

  /**
   * Checks the files, reads the series, infers the grammar and writes it.
   *
   * @throws Exception if an error occurs; the files and the series are checked first, with
   *     IOException or IllegalArgumentException.
   */
  private static void convert() throws Exception {
    CliChecks.checkInput(TS2GrammarParameters.IN_FILE);
    // the file is written after the grammar is built: check it before the data are read
    CliChecks.checkOutput(TS2GrammarParameters.OUT_FILE);
    logParams();
    double[] series = readTimeSeries();
    CliChecks.checkNotEmpty(series);
    series = imputeNaN(series);
    if (TS2GrammarParameters.SAX_WINDOW_SIZE > series.length) {
      throw new IllegalArgumentException("the window size " + TS2GrammarParameters.SAX_WINDOW_SIZE
          + " exceeds the series length " + series.length);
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

  /**
   * Parses the command line.
   *
   * @param args the command-line arguments.
   * @return true to run the conversion; false when only the usage text was printed (--help).
   * @throws ParameterException if an argument is bad, unknown or missing, or the PAA size
   *     exceeds the window size; with no arguments, the message ends with the usage text.
   */
  static boolean parseArgs(String[] args) {
    TS2GrammarParameters params = new TS2GrammarParameters();
    // an argument that starts with @ is taken literally, not as a file of arguments
    JCommander jct = JCommander.newBuilder().addObject(params).expandAtSign(false).build();

    try {
      jct.parse(args);
    }
    catch (ParameterException e) {
      if (0 == args.length) {
        // no arguments: -d and -o are missing, and the usage follows the Error: line (ruling 84)
        StringBuilder usage = new StringBuilder();
        jct.getUsageFormatter().usage(usage);
        throw new ParameterException(e.getMessage() + NEWLINE + usage);
      }
      throw e;
    }
    if (params.help) {
      jct.usage();
      return false;
    }
    SaxSizeValidator.checkPaaFitsWindow(TS2GrammarParameters.SAX_WINDOW_SIZE,
        TS2GrammarParameters.SAX_PAA_SIZE);
    return true;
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

  private static double[] readTimeSeries() throws IOException {
    consoleLogger.info("Reading data ...");
    double[] series = CliChecks.readSeries(TS2GrammarParameters.IN_FILE, consoleLogger);
    consoleLogger.info("read " + series.length + " points from " + TS2GrammarParameters.IN_FILE);
    return series;
  }
}
