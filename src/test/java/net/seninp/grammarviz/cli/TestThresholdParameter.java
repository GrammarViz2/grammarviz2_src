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
 * The CLIs' --threshold must be a finite number greater than 0: 0, negative values, NaN and the
 * infinities are rejected while parsing, before jmotif-sax sees them, with one message (rulings
 * 10 and 19 of 2026-12-05; before, +Infinity was accepted).
 */
public class TestThresholdParameter {

  private double anomalyThreshold;
  private double ts2GrammarThreshold;
  private double samplerThreshold;
  private String anomalyIn;
  private String ts2GrammarIn;
  private String ts2GrammarOut;
  private String samplerIn;
  private String samplerOut;

  @Before
  public void saveParams() {
    anomalyThreshold = GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD;
    ts2GrammarThreshold = TS2GrammarParameters.SAX_NORM_THRESHOLD;
    samplerThreshold = SamplerAnomalyParameters.SAX_NORM_THRESHOLD;
    anomalyIn = GrammarVizAnomalyParameters.IN_FILE;
    ts2GrammarIn = TS2GrammarParameters.IN_FILE;
    ts2GrammarOut = TS2GrammarParameters.OUT_FILE;
    samplerIn = SamplerAnomalyParameters.IN_FILE;
    samplerOut = SamplerAnomalyParameters.OUT_FILE;
  }

  @After
  public void restoreParams() {
    // the parameter fields are static; later tests expect the defaults
    GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD = anomalyThreshold;
    TS2GrammarParameters.SAX_NORM_THRESHOLD = ts2GrammarThreshold;
    SamplerAnomalyParameters.SAX_NORM_THRESHOLD = samplerThreshold;
    GrammarVizAnomalyParameters.IN_FILE = anomalyIn;
    TS2GrammarParameters.IN_FILE = ts2GrammarIn;
    TS2GrammarParameters.OUT_FILE = ts2GrammarOut;
    SamplerAnomalyParameters.IN_FILE = samplerIn;
    SamplerAnomalyParameters.OUT_FILE = samplerOut;
  }

  private static void parse(Object params, String threshold) {
    // the input and output files are required options
    if (params instanceof GrammarVizAnomalyParameters) {
      new JCommander(params).parse("-i", "in.txt", "--threshold", threshold);
    }
    else {
      new JCommander(params).parse("-d", "in.txt", "-o", "out.txt", "--threshold", threshold);
    }
  }

  private static void assertRejected(Object params, String threshold, String got) {
    ParameterException e = assertThrows(ParameterException.class,
        () -> parse(params, threshold));
    assertEquals("normalization threshold must be finite and > 0, got " + got, e.getMessage());
  }

  private static void assertRejectsZeroNegativeAndNaN(Object params) {
    assertRejected(params, "0", "0.0");
    assertRejected(params, "-0.01", "-0.01");
    assertRejected(params, "NaN", "NaN");
    assertRejected(params, "-Infinity", "-Infinity");
  }

  @Test
  public void anomalyRejectsZeroNegativeAndNaN() {
    assertRejectsZeroNegativeAndNaN(new GrammarVizAnomalyParameters());
    assertEquals(anomalyThreshold, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void anomalyAcceptsPositive() {
    parse(new GrammarVizAnomalyParameters(), "0.05");
    assertEquals(0.05, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
    parse(new GrammarVizAnomalyParameters(), "1.0E308");
    assertEquals(1.0E308, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void anomalyRejectsInfinity() {
    assertRejected(new GrammarVizAnomalyParameters(), "Infinity", "Infinity");
    assertEquals(anomalyThreshold, GrammarVizAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void ts2GrammarRejectsZeroNegativeAndNaN() {
    assertRejectsZeroNegativeAndNaN(new TS2GrammarParameters());
    assertEquals(ts2GrammarThreshold, TS2GrammarParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void ts2GrammarAcceptsPositive() {
    parse(new TS2GrammarParameters(), "0.05");
    assertEquals(0.05, TS2GrammarParameters.SAX_NORM_THRESHOLD, 0.0);
    parse(new TS2GrammarParameters(), "1.0E308");
    assertEquals(1.0E308, TS2GrammarParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void ts2GrammarRejectsInfinity() {
    assertRejected(new TS2GrammarParameters(), "Infinity", "Infinity");
    assertEquals(ts2GrammarThreshold, TS2GrammarParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void samplerRejectsZeroNegativeAndNaN() {
    assertRejectsZeroNegativeAndNaN(new SamplerAnomalyParameters());
    assertEquals(samplerThreshold, SamplerAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void samplerAcceptsPositive() {
    parse(new SamplerAnomalyParameters(), "0.05");
    assertEquals(0.05, SamplerAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
    parse(new SamplerAnomalyParameters(), "1.0E308");
    assertEquals(1.0E308, SamplerAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

  @Test
  public void samplerRejectsInfinity() {
    assertRejected(new SamplerAnomalyParameters(), "Infinity", "Infinity");
    assertEquals(samplerThreshold, SamplerAnomalyParameters.SAX_NORM_THRESHOLD, 0.0);
  }

}
