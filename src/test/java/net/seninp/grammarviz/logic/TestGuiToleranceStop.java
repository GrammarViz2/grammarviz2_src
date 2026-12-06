package net.seninp.grammarviz.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import net.seninp.grammarviz.anomaly.ToleranceStopReport;
import net.seninp.grammarviz.model.GrammarVizMessage;
import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * The GUI log pane prints the sentence RRA logs when the discord tolerance stops the search
 * (GV2-P1-15, ruling 82). This test stands in a result that records the stop;
 * TestGuiFinderToleranceStop runs RRA's own result through run().
 */
public class TestGuiToleranceStop {

  private static final String SENTENCE = "stopping the discord search: the best remaining"
      + " candidate, at 12, has the NN distance 1.0E-12, below the tolerance 1.0E-9; 0 discords"
      + " found";

  /** An RRA result that records the stop. */
  private static final class StoppedResult extends DiscordRecords implements ToleranceStopReport {
    private final String message;

    StoppedResult(String message) {
      this.message = message;
    }

    @Override
    public String getToleranceStopMessage() {
      return message;
    }
  }

  private static List<String> logPane(GrammarVizAnomalyFinder finder, DiscordRecords result) {
    List<String> lines = new ArrayList<String>();
    finder.addListener(msg -> {
      if (GrammarVizMessage.STATUS_MESSAGE.equals(msg.getType())) {
        lines.add(String.valueOf(msg.getPayload()));
      }
    });
    finder.reportToleranceStop(result);
    return lines;
  }

  @Test
  public void stopSentenceReachesTheLogPane() {
    List<String> lines = logPane(new GrammarVizAnomalyFinder(null), new StoppedResult(SENTENCE));
    assertEquals(1, lines.size());
    assertEquals("Grammarviz3: " + SENTENCE, lines.get(0));
  }

  @Test
  public void nothingIsPrintedWithoutAStop() {
    assertEquals(0, logPane(new GrammarVizAnomalyFinder(null), new StoppedResult(null)).size());
    assertEquals(0, logPane(new GrammarVizAnomalyFinder(null), new DiscordRecords()).size());
    assertNull(GrammarVizAnomalyFinder.toleranceStopMessage(null));
  }
}
