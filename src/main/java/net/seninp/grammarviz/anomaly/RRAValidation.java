package net.seninp.grammarviz.anomaly;

import net.seninp.grammarviz.GrammarVizAnomaly;
import net.seninp.jmotif.sax.discord.DiscordRecord;

/**
 * Shared validation helpers for RRA discord results.
 */
public final class RRAValidation {

  private RRAValidation() {
    // utility
  }

  /**
   * Returns {@code true} when the record represents a usable discord candidate.
   *
   * @param discord the discord record.
   * @return whether the discord has a valid position and length and a finite NN distance of at
   *     least {@link RRAImplementation#DISCORD_TOLERANCE}.
   */
  public static boolean isValidDiscord(DiscordRecord discord) {
    if (!hasPositionAndLength(discord)) {
      return false;
    }
    double distance = discord.getNNDistance();
    return Double.isFinite(distance) && distance >= RRAImplementation.DISCORD_TOLERANCE;
  }

  /**
   * Returns {@code true} when the record is a candidate with a valid position and length whose NN
   * distance is below {@link RRAImplementation#DISCORD_TOLERANCE}: the pattern repeats, and the
   * distance is round-off.
   *
   * @param discord the discord record.
   * @return whether the candidate's distance is below the tolerance.
   */
  public static boolean isBelowTolerance(DiscordRecord discord) {
    return hasPositionAndLength(discord)
        && discord.getNNDistance() < RRAImplementation.DISCORD_TOLERANCE;
  }

  private static boolean hasPositionAndLength(DiscordRecord discord) {
    if (discord == null) {
      return false;
    }
    if (discord.getPosition() == Integer.MIN_VALUE || discord.getPosition() < 0) {
      return false;
    }
    return discord.getLength() >= GrammarVizAnomaly.MIN_ANOMALY_CANDIDATE_LENGTH;
  }
}
