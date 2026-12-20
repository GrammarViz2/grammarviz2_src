package net.seninp.tinker;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.gi.repair.RePairFactory;
import net.seninp.gi.repair.RePairGrammar;
import net.seninp.gi.sequitur.SequiturFactory;
import net.seninp.grammarviz.anomaly.RRAImplementation;
import net.seninp.grammarviz.anomaly.RRAIntervalBuilder;
import net.seninp.grammarviz.cli.CliChecks;
import net.seninp.grammarviz.cli.SaxSizeValidator;
import net.seninp.jmotif.sax.SAXException;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import net.seninp.jmotif.sax.parallel.ParallelSAXImplementation;
import net.seninp.util.NaNImputation;

/**
 * Finds RRA discords with one set of SAX parameters and writes, for each point of the series, the
 * number of the discord that covers it (from 1), or 0.
 */
public class SamplerAnomaly {

  // locale, charset, etc
  //
  final static Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;

  private static final String CR = "\n";

  // static block - we instantiate the logger
  //
  private static final Logger LOGGER = LoggerFactory.getLogger(SamplerAnomaly.class);

  public static void main(String[] args) {

    SamplerAnomalyParameters params = new SamplerAnomalyParameters();
    // an argument that starts with @ is taken literally, not as a file of arguments
    JCommander jct = JCommander.newBuilder().addObject(params).expandAtSign(false).build();

    try {
      jct.parse(args);
      if (!params.help) {
        SaxSizeValidator.checkPaaFitsWindow(SamplerAnomalyParameters.SAX_WINDOW_SIZE,
            SamplerAnomalyParameters.SAX_PAA_SIZE);
      }
    }
    catch (ParameterException e) {
      // a bad, unknown or missing argument such as --threshold 0: one Error: line, not a stack
      // trace; with no arguments at all (-d and -o missing) the usage follows (ruling 84)
      System.err.println("Error: " + e.getMessage());
      if (0 == args.length) {
        StringBuilder usage = new StringBuilder();
        jct.getUsageFormatter().usage(usage);
        System.err.println(usage);
      }
      System.exit(-1);
    }
    if (params.help) {
      jct.usage();
      return;
    }

    // get params printed
    //
    StringBuffer sb = new StringBuffer(1024);
    sb.append("Sampler anomaly").append(CR);
    sb.append("parameters:").append(CR);
    sb.append("  input file:                  ").append(SamplerAnomalyParameters.IN_FILE)
        .append(CR);
    sb.append("  output file:                 ").append(SamplerAnomalyParameters.OUT_FILE)
        .append(CR);
    sb.append("  GI algorithm:                ")
        .append(SamplerAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION).append(CR);
    sb.append("  Num. of discords to report:  ").append(SamplerAnomalyParameters.DISCORDS_NUM)
        .append(CR);
    sb.append("  SAX sliding window size:     ")
        .append(SamplerAnomalyParameters.SAX_WINDOW_SIZE).append(CR);
    sb.append("  SAX PAA size:                ").append(SamplerAnomalyParameters.SAX_PAA_SIZE)
        .append(CR);
    sb.append("  SAX alphabet size:           ")
        .append(SamplerAnomalyParameters.SAX_ALPHABET_SIZE).append(CR);
    sb.append("  SAX numerosity reduction:    ")
        .append(SamplerAnomalyParameters.SAX_NR_STRATEGY).append(CR);
    sb.append("  SAX normalization threshold: ")
        .append(SamplerAnomalyParameters.SAX_NORM_THRESHOLD).append(CR);
    System.out.println(sb.toString());

    try {
      run();
    }
    catch (IOException | SAXException | IllegalArgumentException e) {
      // a missing input, an unwritable output, a series that is empty, NaN only, infinite
      // somewhere or shorter than the window, or a library error: one Error: line, not a stack
      // trace
      System.err.println("Error: " + e.getMessage());
      System.exit(-1);
    }
    catch (Exception e) {
      // not expected; the class name says what failed
      System.err.println("Error: " + e);
      System.exit(-1);
    }
  }

  /**
   * Checks the files, reads the series, finds the discords and writes the output file.
   *
   * @throws Exception if an error occurs; the files and the series are checked first, with
   *     IOException or IllegalArgumentException.
   */
  private static void run() throws Exception {

    String dataFName = SamplerAnomalyParameters.IN_FILE;
    CliChecks.checkInput(dataFName);
    CliChecks.checkOutput(SamplerAnomalyParameters.OUT_FILE);

    // read the data
    //
    double[] ts = CliChecks.readSeries(dataFName, LOGGER);
    CliChecks.checkNotEmpty(ts);
    int nanCount = NaNImputation.countNaN(ts);
    if (nanCount > 0) {
      ts = NaNImputation.interpolateNaN(ts);
      LOGGER.info("replaced " + nanCount + " NaN values by linear interpolation");
    }
    if (SamplerAnomalyParameters.SAX_WINDOW_SIZE > ts.length) {
      throw new IllegalArgumentException("the window size "
          + SamplerAnomalyParameters.SAX_WINDOW_SIZE + " exceeds the series length " + ts.length);
    }

    // infer the grammar
    //
    GrammarRules rules;
    if (GIAlgorithm.SEQUITUR.equals(SamplerAnomalyParameters.GI_ALGORITHM_IMPLEMENTATION)) {
      rules = SequiturFactory.series2SequiturRules(ts, SamplerAnomalyParameters.SAX_WINDOW_SIZE,
          SamplerAnomalyParameters.SAX_PAA_SIZE, SamplerAnomalyParameters.SAX_ALPHABET_SIZE,
          SamplerAnomalyParameters.SAX_NR_STRATEGY, SamplerAnomalyParameters.SAX_NORM_THRESHOLD);
    }
    else {
      ParallelSAXImplementation ps = new ParallelSAXImplementation();
      SAXRecords parallelRes;
      try {
        parallelRes = ps.process(ts, 2, SamplerAnomalyParameters.SAX_WINDOW_SIZE,
            SamplerAnomalyParameters.SAX_PAA_SIZE, SamplerAnomalyParameters.SAX_ALPHABET_SIZE,
            SamplerAnomalyParameters.SAX_NR_STRATEGY, SamplerAnomalyParameters.SAX_NORM_THRESHOLD);
      }
      finally {
        ps.shutdown(); // its pool threads are not daemons
      }
      RePairGrammar rePairGrammar = RePairFactory.buildGrammar(parallelRes);
      rePairGrammar.expandRules();
      rePairGrammar.buildIntervals(parallelRes, ts, SamplerAnomalyParameters.SAX_WINDOW_SIZE);
      rules = rePairGrammar.toGrammarRulesData();
    }

    // populate all intervals with their frequency
    //
    ArrayList<RuleInterval> intervals = RRAIntervalBuilder.fromGrammarRules(rules, ts.length,
        SamplerAnomalyParameters.SAX_WINDOW_SIZE, SamplerAnomalyParameters.SAX_PAA_SIZE);

    // run RRA with this intervals set
    //
    DiscordRecords discords = RRAImplementation.series2RRAAnomalies(ts,
        SamplerAnomalyParameters.DISCORDS_NUM, intervals,
        SamplerAnomalyParameters.SAX_NORM_THRESHOLD);

    // now compose the output file with anomalies
    //
    int[] isAnomaly = new int[ts.length];
    for (int discordId = 0; discordId < discords.getSize(); discordId++) {
      DiscordRecord d = discords.get(discordId);
      for (int i = d.getPosition(); i < d.getPosition() + d.getLength(); i++) {
        isAnomaly[i] = discordId + 1;
      }
    }

    try (BufferedWriter bw = new BufferedWriter(
        new FileWriter(new File(SamplerAnomalyParameters.OUT_FILE)))) {
      for (int i : isAnomaly) {
        bw.write(i + "\n");
      }
    }
    catch (IOException e) {
      throw new IOException("cannot write output file " + SamplerAnomalyParameters.OUT_FILE + ": "
          + e.getMessage(), e);
    }
  }

}
