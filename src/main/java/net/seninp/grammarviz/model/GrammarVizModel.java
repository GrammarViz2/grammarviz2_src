package net.seninp.grammarviz.model;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.seninp.gi.GIAlgorithm;
import net.seninp.gi.logic.GrammarRuleRecord;
import net.seninp.gi.logic.GrammarRules;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.gi.repair.RePairFactory;
import net.seninp.gi.repair.RePairGrammar;
import net.seninp.gi.sequitur.SAXRule;
import net.seninp.gi.sequitur.SequiturFactory;
import net.seninp.grammarviz.logic.GrammarVizChartData;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.alphabet.NormalAlphabet;
import net.seninp.jmotif.sax.datastructure.SAXRecords;
import net.seninp.jmotif.sax.parallel.ParallelSAXImplementation;
import net.seninp.util.StackTrace;

/**
 * Implements the Sequitur Model component of MVC GUI pattern.
 * 
 * @author psenin
 * 
 */
public class GrammarVizModel {

  /** Broadcasts model messages to registered listeners (replaces the deprecated Observable). */
  private final GrammarVizMessageBoard messageBoard = new GrammarVizMessageBoard();

  final static Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;
  private static final String SPACE = " ";
  private static final String CR = "\n";

  /** The data filename. */
  private String dataFileName;

  /** If that data was read - it is stored here. */
  private double[] ts;

  /** Data structure that keeps the chart data. */
  private GrammarVizChartData chartData;

  // static block - we instantiate the logger
  //
  private static final Logger LOGGER = LoggerFactory.getLogger(GrammarVizModel.class);

  /**
   * Registers a listener for model messages.
   *
   * @param listener the listener to add.
   */
  public void addListener(GrammarVizListener listener) {
    this.messageBoard.addListener(listener);
  }

  /**
   * Unregisters a model message listener.
   *
   * @param listener the listener to remove.
   */
  public void removeListener(GrammarVizListener listener) {
    this.messageBoard.removeListener(listener);
  }

  /**
   * The file name getter.
   * 
   * @return current filename.
   */
  public synchronized String getDataFileName() {
    return this.dataFileName;
  }

  /**
   * Set data source filename.
   * 
   * @param filename the filename.
   */
  public synchronized void setDataSource(String filename) {

    LOGGER.info("setting " + filename + " as the data source");

    // action
    this.dataFileName = filename;

    // notify the View
    this.messageBoard.fire(new GrammarVizMessage(GrammarVizMessage.DATA_FNAME, this.getDataFileName()));

    // this notification tells GUI which file was selected as the data source
    this.log("set " + filename + " as the data source");

  }

  /**
   * Load the data which is supposedly in the file which is selected as the data source.
   * 
   * @param limitStr the limit of lines to read.
   */
  public synchronized void loadData(String limitStr) {

    // check if everything is ready
    if ((null == this.dataFileName) || this.dataFileName.isEmpty()) {
      this.log("unable to load data - no data source selected yet");
      return;
    }

    // make sure the path exists
    Path path = Paths.get(this.dataFileName);
    if (!(Files.exists(path))) {
      this.log("file " + this.dataFileName + " doesn't exist.");
      return;
    }

    // set the lines limit, before reading anything
    long loadLimit = 0L;
    if (!(null == limitStr) && !(limitStr.isEmpty())) {
      try {
        loadLimit = Long.parseLong(limitStr.trim());
      }
      catch (NumberFormatException e) {
        loadLimit = -1L;
      }
      if (loadLimit < 0) {
        this.clearData();
        this.log("unable to load data - the row limit \"" + limitStr
            + "\" is not a non-negative integer");
        return;
      }
    }

    // read the first column into a local list; skip rows whose first token is not a number (a
    // header, a blank line, a comma-separated row), as jmotif-sax TSProcessor.readTS does for the
    // CLI. The model's series changes only when the file yields at least one value.
    ArrayList<Double> data = new ArrayList<Double>();
    long skipped = 0;
    try (BufferedReader reader = Files.newBufferedReader(path, DEFAULT_CHARSET)) {
      String line = null;
      long lineCounter = 0;
      while ((line = reader.readLine()) != null) {
        String[] lineSplit = line.trim().split("\\s+");
        double value;
        try {
          value = new BigDecimal(lineSplit[0]).doubleValue();
        }
        catch (NumberFormatException e) {
          skipped++;
          continue;
        }
        data.add(value);
        lineCounter++;
        // break the load if needed
        if ((loadLimit > 0) && (lineCounter >= loadLimit)) {
          break;
        }
      }
    }
    catch (IOException e) {
      LOGGER.error("error while trying to read data from {}", this.dataFileName, e);
      this.clearData();
      this.log("error while trying to read data from " + this.dataFileName + ":\n"
          + StackTrace.toString(e));
      return;
    }

    if (skipped > 0) {
      LOGGER.info("skipped {} non-numeric rows in {}", skipped, this.dataFileName);
      this.log("skipped " + skipped + " rows of " + this.dataFileName
          + " whose first column is not a number");
    }

    if (data.isEmpty()) {
      this.clearData();
      this.log("unable to load data - " + this.dataFileName
          + " has no numeric values in its first whitespace-separated column");
      return;
    }

    // convert to simple doubles array
    this.ts = new double[data.size()];
    for (int i = 0; i < data.size(); i++) {
      this.ts[i] = data.get(i);
    }
    this.chartData = null;

    LOGGER.info("loaded " + this.ts.length + " points....");

    // notify that the process finished
    this.log("loaded " + this.ts.length + " points from " + this.dataFileName);

    // and send the timeseries
    this.messageBoard.fire(new GrammarVizMessage(GrammarVizMessage.TIME_SERIES_MESSAGE, this.ts));

  }

  /**
   * Forgets the loaded series and its chart data, so a failed load cannot leave the previous
   * file's series in place under the new file's name.
   */
  private void clearData() {
    this.ts = null;
    this.chartData = null;
  }

  /**
   * Process data with GI algorithm. Instantiate, populate, and broadcast the ChartData object.
   * 
   * @param algorithm the algorithm, 0 Sequitur, 1 RE-PAIR.
   * @param useSlidingWindow The use sliding window parameter.
   * @param numerosityReductionStrategy The numerosity reduction strategy.
   * @param windowSize The SAX sliding window size.
   * @param paaSize The SAX PAA size.
   * @param alphabetSize The SAX alphabet size.
   * @param normalizationThreshold The normalization threshold.
   * @param grammarOutputFileName The file name to where save the grammar.
   * @throws IOException if occurs.
   */
  public synchronized void processData(GIAlgorithm algorithm, boolean useSlidingWindow,
      NumerosityReductionStrategy numerosityReductionStrategy, int windowSize, int paaSize,
      int alphabetSize, double normalizationThreshold, String grammarOutputFileName)
      throws IOException {

    // check if the data is loaded
    //
    if (null == this.ts || this.ts.length == 0) {
      this.log("unable to \"Process data\" - no data were loaded ...");
    }
    else {

      // the logging block
      //
      StringBuffer sb = new StringBuffer("setting up GI with params: ");
      if (GIAlgorithm.SEQUITUR.equals(algorithm)) {
        sb.append("algorithm: Sequitur, ");
      }
      else {
        sb.append("algorithm: RePair, ");
      }
      sb.append("sliding window ").append(useSlidingWindow);
      sb.append(", numerosity reduction ").append(numerosityReductionStrategy.toString());
      sb.append(", SAX window ").append(windowSize);
      sb.append(", PAA ").append(paaSize);
      sb.append(", Alphabet ").append(alphabetSize);
      LOGGER.info(sb.toString());
      this.log(sb.toString());

      LOGGER.debug("creating ChartDataStructure");
      this.chartData = new GrammarVizChartData(this.dataFileName, this.ts, useSlidingWindow,
          numerosityReductionStrategy, windowSize, paaSize, alphabetSize, normalizationThreshold);

      NormalAlphabet na = new NormalAlphabet();

      try {

        if (GIAlgorithm.SEQUITUR.equals(algorithm)) {

          SAXProcessor sp = new SAXProcessor();

          SAXRecords saxFrequencyData = new SAXRecords();
          if (useSlidingWindow) {
            saxFrequencyData = sp.ts2saxViaWindow(ts, windowSize, paaSize, na.getCuts(alphabetSize),
                numerosityReductionStrategy, normalizationThreshold);
          }
          else {
            saxFrequencyData = sp.ts2saxByChunking(ts, paaSize, na.getCuts(alphabetSize),
                normalizationThreshold);
          }

          SAXRule sequiturGrammar = SequiturFactory
              .runSequitur(saxFrequencyData.getSAXString(SPACE));

          GrammarRules rules = sequiturGrammar.toGrammarRulesData();

          SequiturFactory.updateRuleIntervals(rules, saxFrequencyData, useSlidingWindow, this.ts,
              windowSize, paaSize);

          this.chartData.setGrammarRules(rules);

        }
        else {

          GrammarRules rules;
          if (useSlidingWindow) {
            ParallelSAXImplementation ps = new ParallelSAXImplementation();
            SAXRecords parallelRes;
            try {
              parallelRes = ps.process(ts, 2, windowSize, paaSize, alphabetSize,
                  numerosityReductionStrategy, normalizationThreshold);
            }
            finally {
              ps.shutdown(); // its pool threads are not daemons
            }

            RePairGrammar rePairGrammar = RePairFactory.buildGrammar(parallelRes);

            rePairGrammar.expandRules();
            rePairGrammar.buildIntervals(parallelRes, ts, windowSize);

            rules = rePairGrammar.toGrammarRulesData();
          }
          else {
            // chunking, as in the Sequitur branch: paaSize letters for the whole series, and rule
            // intervals from the chunk positions (RePair's buildIntervals assumes a window)
            SAXProcessor sp = new SAXProcessor();
            SAXRecords saxFrequencyData = sp.ts2saxByChunking(ts, paaSize,
                na.getCuts(alphabetSize), normalizationThreshold);

            RePairGrammar rePairGrammar = RePairFactory.buildGrammar(saxFrequencyData);
            rePairGrammar.expandRules();

            rules = rePairGrammar.toGrammarRulesData();
            SequiturFactory.updateRuleIntervals(rules, saxFrequencyData, false, this.ts,
                windowSize, paaSize);
          }

          this.chartData.setGrammarRules(rules);

        }

      }
      catch (Exception e) {
        this.log("error while processing data " + StackTrace.toString(e));
        LOGGER.error("error while processing data", e);
      }

      this.log("processed data, broadcasting charts");
      LOGGER.info("process finished");

      this.messageBoard.fire(new GrammarVizMessage(GrammarVizMessage.CHART_MESSAGE, this.chartData));
    }
  }

  /**
   * Performs logging messages distribution.
   * 
   * @param message the message to log.
   */
  private void log(String message) {
    this.messageBoard
        .fire(new GrammarVizMessage(GrammarVizMessage.STATUS_MESSAGE, "model: " + message));
  }

  /**
   * Saves the grammar stats.
   * 
   * @param data the data for collecting stats.
   */
  protected void saveGrammarStats(GrammarVizChartData data) {

    try {
      String currentPath = new File(".").getCanonicalPath();
      try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(
          new FileOutputStream(currentPath + File.separator + "grammar_stats.txt"), "UTF-8"))) {
        StringBuffer sb = new StringBuffer();
        sb.append("# filename: ").append(this.getDataFileName()).append(CR);
        sb.append("# sliding window: ").append(data.getSAXWindowSize()).append(CR);
        if (data.isSlidingWindowOn()) {
          sb.append("# window size: ").append(data.getSAXWindowSize()).append(CR);
        }
        sb.append("# paa size: ").append(data.getSAXPaaSize()).append(CR);
        sb.append("# alphabet size: ").append(data.getSAXAlphabetSize()).append(CR);
        bw.write(sb.toString());

        for (GrammarRuleRecord ruleRecord : data.getGrammarRules()) {

          sb = new StringBuffer();
          sb.append("/// ").append(ruleRecord.getRuleName()).append(CR);
          sb.append(ruleRecord.getRuleName()).append(" -> \'")
              .append(ruleRecord.getRuleString().trim())
              .append("\', expanded rule string: \'").append(ruleRecord.getExpandedRuleString())
              .append("\'").append(CR);

          if (ruleRecord.getRuleIntervals().size() > 0) {

            int[] starts = new int[ruleRecord.getRuleIntervals().size()];
            int[] lengths = new int[ruleRecord.getRuleIntervals().size()];
            int i = 0;
            for (RuleInterval sp : ruleRecord.getRuleIntervals()) {
              starts[i] = sp.getStart();
              lengths[i] = (sp.endPos - sp.startPos);
              i++;
            }
            sb.append("subsequences starts: ").append(Arrays.toString(starts)).append(CR)
                .append("subsequences lengths: ").append(Arrays.toString(lengths)).append(CR);
          }

          sb.append("rule occurrence frequency ").append(ruleRecord.getRuleIntervals().size())
              .append(CR);
          sb.append("rule use frequency ").append(ruleRecord.getRuleUseFrequency()).append(CR);
          sb.append("min length ").append(ruleRecord.minMaxLengthAsString().split(" - ")[0])
              .append(CR);
          sb.append("max length ").append(ruleRecord.minMaxLengthAsString().split(" - ")[1])
              .append(CR);
          sb.append("mean length ").append(ruleRecord.getMeanLength()).append(CR);

          bw.write(sb.toString());
        }
      }
    }
    catch (IOException e) {
      LOGGER.error("encountered an error while writing stats file", e);
    }

  }

}
