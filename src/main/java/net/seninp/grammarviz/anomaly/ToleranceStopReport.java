package net.seninp.grammarviz.anomaly;

/**
 * Implemented by an RRA result that records whether the discord tolerance ended the search
 * (ruling 2: a candidate whose nearest-neighbour distance is below
 * {@link RRAImplementation#DISCORD_TOLERANCE} ends it). The GUI shows the sentence in its log
 * pane, as the CLI logs it (ruling 82).
 */
public interface ToleranceStopReport {

  /**
   * Gets the sentence the search logged when the tolerance stopped it.
   *
   * @return the sentence, or null when the tolerance did not stop the search.
   */
  String getToleranceStopMessage();
}
