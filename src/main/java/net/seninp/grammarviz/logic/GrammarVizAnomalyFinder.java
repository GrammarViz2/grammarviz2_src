package net.seninp.grammarviz.logic;

import java.util.ArrayList;
import net.seninp.gi.logic.RuleInterval;
import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.grammarviz.anomaly.RRAImplementation;
import net.seninp.grammarviz.anomaly.RRAIntervalBuilder;
import net.seninp.grammarviz.anomaly.ToleranceStopReport;
import net.seninp.grammarviz.model.GrammarVizListener;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.grammarviz.model.GrammarVizMessageBoard;
import net.seninp.jmotif.sax.SAXProcessor;
import net.seninp.jmotif.sax.discord.DiscordRecord;
import net.seninp.jmotif.sax.discord.DiscordRecords;
import net.seninp.util.StackTrace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Implements a runnable for the proposed in EDBT15 anomaly discovery technique.
 * 
 * @author psenin
 * 
 */
public class GrammarVizAnomalyFinder implements Runnable {

  private static final Logger LOGGER = LoggerFactory.getLogger(GrammarVizAnomalyFinder.class);

  /** The chart data handler. */
  private GrammarVizChartData chartData;

  /** Broadcasts progress messages to listeners (replaces the deprecated Observable). */
  private final GrammarVizMessageBoard messageBoard = new GrammarVizMessageBoard();

  /**
   * Registers a listener for progress messages.
   *
   * @param listener the listener to add.
   */
  public void addListener(GrammarVizListener listener) {
    this.messageBoard.addListener(listener);
  }

  /**
   * Unregisters a progress message listener.
   *
   * @param listener the listener to remove.
   */
  public void removeListener(GrammarVizListener listener) {
    this.messageBoard.removeListener(listener);
  }

  /**
   * Constructor.
   * 
   * @param motifChartData The chartdata object -- i.e., info about the input and parameters.
   */
  public GrammarVizAnomalyFinder(GrammarVizChartData motifChartData) {
    super();
    this.chartData = motifChartData;
  }

  @Override
  public void run() {

    long start = System.currentTimeMillis();

    log("walking through the grammar rules...");
    // Chunking mode has no sliding window (the window field is hidden and its value unused), so
    // window 0 gives the series ends the interior minimum, as in 3.1.0.
    int windowSize = this.chartData.isSlidingWindowOn() ? this.chartData.getSAXWindowSize() : 0;
    RRAIntervalBuilder.BuildResult built;
    try {
      built = RRAIntervalBuilder.buildFromGrammarRules(this.chartData.getGrammarRules(),
          this.chartData.originalTimeSeries.length, windowSize, this.chartData.getSAXPaaSize());
    }
    catch (CloneNotSupportedException e) {
      LOGGER.error("error while cloning rule intervals", e);
      log("Exception thrown: " + e.toString());
      return;
    }
    ArrayList<RuleInterval> intervals = built.getIntervals();

    if (intervals.isEmpty()) {
      log("no viable RRA candidates (empty grammar or all gaps too short)");
      this.chartData.discords = new DiscordRecords();
      return;
    }

    int uncovered = built.getZeroIntervals().size();
    if (uncovered > 0) {
      log("included " + uncovered + " uncovered gap interval(s) long enough for RRA search");
    }
    else {
      log(GrammarVizAnomaly.noUncoveredCandidateMessage(built.getCoverageArray()));
    }

    log("computing discords (this may take a while)...");
    try {
      this.chartData.discords = RRAImplementation.series2RRAAnomalies(
          this.chartData.originalTimeSeries, RRAImplementation.DEFAULT_DISCORD_COUNT, intervals,
          this.chartData.getZNormThreshold());

      for (int i = 0; i < this.chartData.discords.getSize(); i++) {
        DiscordRecord discord = this.chartData.discords.get(i);
        log("found discord: position " + discord.getPosition() + ", length "
            + discord.getLength() + ", NN distance " + discord.getNNDistance() + ", rule "
            + GrammarVizAnomaly.formatRuleIdForDisplay(discord.getRuleId()));
      }
      reportToleranceStop(this.chartData.discords);
    }
    catch (Exception e) {
      log(StackTrace.toString(e));
      LOGGER.error("error while computing discords", e);
      this.chartData.discords = new DiscordRecords();
    }

    long end = System.currentTimeMillis();
    log("discords found in " + SAXProcessor.timeToString(start, end));
  }

  /**
   * Prints in the log pane the sentence RRA logs when the discord tolerance ended the search
   * (ruling 82), if the result records one.
   *
   * @param discords the search result.
   */
  void reportToleranceStop(DiscordRecords discords) {
    String stop = toleranceStopMessage(discords);
    if (null != stop) {
      log(stop);
    }
  }

  /**
   * Gets the tolerance-stop sentence from an RRA result.
   *
   * @param discords the search result; may be null.
   * @return the sentence, or null when the result records none.
   */
  static String toleranceStopMessage(DiscordRecords discords) {
    if (discords instanceof ToleranceStopReport) {
      return ((ToleranceStopReport) discords).getToleranceStopMessage();
    }
    return null;
  }

  private void log(String message) {
    this.messageBoard
        .fire(new GrammarVizMessage(GrammarVizMessage.STATUS_MESSAGE, "Grammarviz3: " + message));
  }
}
