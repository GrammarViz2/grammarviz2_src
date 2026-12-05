package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import net.seninp.grammarviz.GrammarVizAnomalyParameters;
import net.seninp.tinker.SamplerAnomalyParameters;

/**
 * The CLIs' --threshold must be a number greater than 0: 0, negative values and NaN are rejected
 * while parsing, before jmotif-sax sees them.
 */
public class TestThresholdParameter {

  private double anomalyThreshold;
  private double ts2GrammarThreshold;
  private double samplerThreshold;

  @Before
  public void saveParams() {
    anomalyThreshold = GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD;
    ts2GrammarThreshold = TS2GrammarParameters.SAX_NORM_THRESHOLD;
    samplerThreshold = SamplerAnomalyParameters.SAX_NORM_THRESHOLD;
  }

  @After
  public void restoreParams() {
    // the parameter fields are static; later tests expect the defaults
    GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD = anomalyThreshold;
    TS2GrammarParameters.SAX_NORM_THRESHOLD = ts2GrammarThreshold;
    SamplerAnomalyParameters.SAX_NORM_THRESHOLD = samplerThreshold;
  }

  private static void parse(Object params, String threshold) {
    new JCommander(params).parse("--threshold", threshold);
  }

  private static void assertRejected(Object params, String threshold, String got) {
    ParameterException e = assertThrows(ParameterException.class,
        () -> parse(params, threshold));
    assertEquals("normalization threshold must be > 0, got " + got, e.getMessage());
  }

  private static void assertRejectsZeroNegativeAndNaN(Object params) {
    assertRejected(params, "0", "0.0");
    assertRejected(params, "-0.01", "-0.01");
    assertRejected(params, "NaN", "NaN");
  }

  @Test
  public void anomalyRejectsZeroNegativeAndNaN() {
    assertRejectsZeroNegativeAndNaN(new GrammarVizAnomalyParameters());
    assertEquals(anomalyThreshold, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void anomalyAcceptsPositiveAndInfinity() {
    parse(new GrammarVizAnomalyParameters(), "0.05");
    assertEquals(0.05, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
    parse(new GrammarVizAnomalyParameters(), "Infinity");
    assertEquals(Double.POSITIVE_INFINITY, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void ts2GrammarRejectsZeroNegativeAndNaN() {
    assertRejectsZeroNegativeAndNaN(new TS2GrammarParameters());
    assertEquals(ts2GrammarThreshold, TS2GrammarParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void ts2GrammarAcceptsPositiveAndInfinity() {
    parse(new TS2GrammarParameters(), "0.05");
    assertEquals(0.05, TS2GrammarParameters.SAX_NORM_THRESHOLD, 0.0);
    parse(new TS2GrammarParameters(), "Infinity");
    assertEquals(Double.POSITIVE_INFINITY, TS2GrammarParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void samplerRejectsZeroNegativeAndNaN() {
    assertRejectsZeroNegativeAndNaN(new SamplerAnomalyParameters());
    assertEquals(samplerThreshold, SamplerAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void samplerAcceptsPositiveAndInfinity() {
    parse(new SamplerAnomalyParameters(), "0.05");
    assertEquals(0.05, SamplerAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
    parse(new SamplerAnomalyParameters(), "Infinity");
    assertEquals(Double.POSITIVE_INFINITY, SamplerAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

}
