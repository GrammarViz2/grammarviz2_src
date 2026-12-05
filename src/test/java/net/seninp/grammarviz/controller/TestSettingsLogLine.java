package net.seninp.grammarviz.controller;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import net.seninp.gi.GIAlgorithm;
import net.seninp.grammarviz.session.UserSession;
import net.seninp.jmotif.sax.NumerosityReductionStrategy;

/** The inference log line prints each setting it names (it printed the sliding-window flag for six). */
public class TestSettingsLogLine {

  @Test
  public void namesEachSetting() {
    UserSession s = new UserSession();
    s.saxWindow = 170;
    s.saxPAA = 9;
    s.saxAlphabet = 5;
    s.useSlidingWindow = true;
    s.numerosityReductionStrategy = NumerosityReductionStrategy.MINDIST;
    s.normalizationThreshold = 0.05;
    s.giAlgorithm = GIAlgorithm.SEQUITUR;
    s.grammarOutputFileName = "grammar.txt";
    assertEquals("running inference with settings: SAX window: 170, SAX paa: 9, SAX alphabet: 5,"
        + " sliding window: true, num.reduction: MINDIST, norm.threshold: 0.05, GI alg: Sequitur,"
        + " grammar filename: grammar.txt", GrammarVizController.settingsLogLine(s));
  }

}
