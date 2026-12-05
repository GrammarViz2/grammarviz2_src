package net.seninp.grammarviz.cli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import net.seninp.grammarviz.GrammarVizAnomalyParameters;
import net.seninp.tinker.SamplerAnomalyParameters;

/**
 * The CLIs reject an argument they do not know while parsing. Before, JCommander put unknown
 * arguments into an unused list and the CLIs ran on their defaults.
 */
public class TestOptionParameters {

  private static void assertRejected(Object params, String message, String... args) {
    ParameterException e = assertThrows(ParameterException.class,
        () -> new JCommander(params).parse(args));
    assertEquals(message, e.getMessage());
  }

  @Test
  public void unknownArgumentsAreRejected() {
    for (Object params : new Object[] { new GrammarVizAnomalyParameters(),
        new TS2GrammarParameters(), new SamplerAnomalyParameters() }) {
      assertRejected(params, "unknown option: --bogus", "--bogus", "5");
      assertRejected(params, "unknown option: -x", "-x");
      assertRejected(params, "unexpected argument: stray", "stray");
      // JCommander reads "--threshold 0.5" only; before, this form was dropped silently
      assertRejected(params, "unknown option: --threshold=0.5", "--threshold=0.5");
    }
  }

  @Test
  public void samplerReadsHelp() {
    SamplerAnomalyParameters params = new SamplerAnomalyParameters();
    new JCommander(params).parse("-h");
    assertTrue(params.help);
  }

}
