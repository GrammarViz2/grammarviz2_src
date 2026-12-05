package net.seninp.grammarviz;

import org.junit.Test;

/**
 * The --subsample fraction of RRASAMPLED and EXPERIMENT (audit GV-2). Above 1 the parameters
 * were sampled on the series padded with zeros; now the CLI stops with an error before reading the
 * data. cli.TestCliOptionsExit runs the CLI with --subsample 1.5 and 2 in a child JVM, since the
 * CLI now exits with a message instead of throwing.
 */
public class TestSamplingArgs {

  @Test(expected = IllegalArgumentException.class)
  public void rejectsZeroSubsample() {
    GrammarVizAnomaly.checkSubsamplingFraction(0.0);
  }

  @Test(expected = IllegalArgumentException.class)
  public void rejectsNegativeSubsample() {
    GrammarVizAnomaly.checkSubsamplingFraction(-0.5);
  }

  @Test
  public void acceptsUnsetAndFractionsUpToOne() {
    GrammarVizAnomaly.checkSubsamplingFraction(Double.NaN);
    GrammarVizAnomaly.checkSubsamplingFraction(0.25);
    GrammarVizAnomaly.checkSubsamplingFraction(1.0);
  }
}
