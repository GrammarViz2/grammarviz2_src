package net.seninp.grammarviz.anomaly;

import net.seninp.jmotif.sax.discord.DiscordRecords;

/**
 * The discords of one RRA search, with the reason the search stopped early, if it did.
 */
public class RRADiscordRecords extends DiscordRecords implements ToleranceStopReport {

  private String toleranceStopMessage;

  /**
   * The sentence RRA logs at INFO when it stops because the best remaining candidate's
   * nearest-neighbour distance is below {@link RRAImplementation#DISCORD_TOLERANCE}, for callers
   * that show it elsewhere, such as the GUI's log pane.
   *
   * @return the sentence, or {@code null} when the tolerance did not stop the search.
   */
  @Override
  public String getToleranceStopMessage() {
    return toleranceStopMessage;
  }

  /**
   * Whether the tolerance stopped the search.
   *
   * @return {@code true} if {@link #getToleranceStopMessage()} is not {@code null}.
   */
  public boolean isStoppedByTolerance() {
    return toleranceStopMessage != null;
  }

  void setToleranceStopMessage(String message) {
    this.toleranceStopMessage = message;
  }
}
