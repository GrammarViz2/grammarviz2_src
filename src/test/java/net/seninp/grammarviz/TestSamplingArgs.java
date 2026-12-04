package net.seninp.grammarviz;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import net.seninp.grammarviz.anomaly.AnomalyAlgorithm;

/**
 * The --subsample fraction of RRASAMPLED and EXPERIMENT (audit GV-2). Above 1 the parameters
 * were sampled on the series padded with zeros; now the CLI stops with an error before reading the
 * data.
 */
public class TestSamplingArgs {

  private String inFile;
  private AnomalyAlgorithm algorithm;
  private String bounds;
  private Double fraction;

  @Before
  public void saveParams() {
    inFile = GrammarVizAnomalyParameters.IN_FILE;
    algorithm = GrammarVizAnomalyParameters.ALGORITHM;
    bounds = GrammarVizAnomalyParameters.GRID_BOUNDARIES;
    fraction = GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION;
  }

  @After
  public void restoreParams() {
    GrammarVizAnomalyParameters.IN_FILE = inFile;
    GrammarVizAnomalyParameters.ALGORITHM = algorithm;
    GrammarVizAnomalyParameters.GRID_BOUNDARIES = bounds;
    GrammarVizAnomalyParameters.SUBSAMPLING_FRACTION = fraction;
  }

  private static void assertSubsampleRejected(String algorithm) throws Exception {
    try {
      GrammarVizAnomaly.main(new String[] { "-alg", algorithm, "-i",
          "src/resources/test-data/ecg0606_1.csv", "-b", "100 110 10 4 5 1 4 5 1", "-n", "1",
          "--subsample", "1.5" });
      fail(algorithm + " --subsample 1.5 must be rejected");
    }
    catch (IllegalArgumentException e) {
      assertTrue(e.getMessage(), e.getMessage().contains("--subsample"));
    }
  }

  @Test(timeout = 60000)
  public void rejectsSubsampleAboveOne() throws Exception {
    assertSubsampleRejected("RRASAMPLED");
  }

  @Test(timeout = 60000)
  public void rejectsExperimentSubsampleAboveOne() throws Exception {
    assertSubsampleRejected("EXPERIMENT");
  }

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
